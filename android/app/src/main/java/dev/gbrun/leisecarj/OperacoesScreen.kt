package dev.gbrun.leisecarj

import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/** Lista + mapa das operações da noite em andamento; atualiza a cada 5 min enquanto visível. */
class OperacoesScreen(carContext: CarContext) : Screen(carContext) {

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var dados: Dados? = Repo.cache(carContext)
    private var carregando = dados == null
    private var falhou = false
    private var atualizadoEm: ZonedDateTime? = null

    private val tick = object : Runnable {
        override fun run() {
            atualizar()
            main.postDelayed(this, INTERVALO_MS)
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                main.removeCallbacks(tick)
                main.post(tick)
            }

            override fun onStop(owner: LifecycleOwner) {
                main.removeCallbacks(tick)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                main.removeCallbacks(tick)
                io.shutdown()
            }
        })
    }

    private fun atualizar() {
        if (io.isShutdown) return
        io.execute {
            val novo = Repo.baixar(carContext)
            main.post {
                if (novo != null) {
                    dados = novo
                    falhou = false
                    atualizadoEm = ZonedDateTime.now(ZoneId.of("America/Sao_Paulo"))
                } else {
                    falhou = true
                }
                carregando = false
                invalidate()
            }
        }
    }

    override fun onGetTemplate(): Template {
        val hora = atualizadoEm?.format(DateTimeFormatter.ofPattern("HH:mm"))
        val geradoEm = Repo.horaDoFeed(dados)
        val titulo = when {
            falhou -> "Sem rede" + (geradoEm?.let { " · dados de $it" } ?: "")
            geradoEm != null -> "Atualizado às $geradoEm"
            hora != null -> "Atualizado às $hora"
            else -> "Operações"
        }

        val b = ListTemplate.Builder()
            .setTitle(titulo)
            .setHeaderAction(Action.BACK)
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(Action.Builder().setTitle("Atualizar").setOnClickListener { atualizar() }.build())
                    .build()
            )

        val d = dados
        if (carregando && d == null) return b.setLoading(true).build()

        val limite = try {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        } catch (e: Exception) {
            6
        }
        val ops = if (d == null) emptyList() else Repo.ativas(d)
        val lista = ItemList.Builder()
        if (ops.isEmpty()) {
            lista.addItem(Row.Builder().setTitle(if (d == null) "Sem dados. Verifique a conexão." else "Nenhuma operação divulgada ainda").build())
        } else {
            ops.take(maxOf(limite - 2, 1)).forEachIndexed { i, o ->
                lista.addItem(
                    Row.Builder()
                        .setTitle("${i + 1} · ${o.titulo}" + if (o.aproximada) " (aprox.)" else "")
                        .addText(o.texto.ifBlank { o.via })
                        .setOnClickListener { screenManager.push(DetalheScreen(carContext, o, i + 1)) }
                        .build()
                )
            }
        }
        // O Car App Library não permite escolher tamanho de fonte; uma linha de texto secundário é o mais discreto.
        lista.addItem(Row.Builder().setTitle("Atualizado entre 18:00 e 04:00").build())
        if (d != null) {
            lista.addItem(
                Row.Builder().setTitle("Histórico (dias anteriores)")
                    .setBrowsable(true)
                    .setOnClickListener { screenManager.push(HistoricoScreen(carContext, d)) }
                    .build()
            )
        }
        return b.setSingleList(lista.build()).build()
    }

    companion object {
        private const val INTERVALO_MS = 5 * 60 * 1000L
    }
}

class DetalheScreen(carContext: CarContext, private val op: Op, private val n: Int) : Screen(carContext) {
    override fun onGetTemplate(): Template =
        MessageTemplate.Builder(
            op.texto.ifBlank { op.via } + if (op.aproximada) "\n(posição aproximada pelo bairro)" else ""
        )
            .setTitle("$n · ${op.titulo}")
            .setHeaderAction(Action.BACK)
            .build()
}
