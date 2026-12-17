package dev.gbrun.leisecarj

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/** Tela inicial: mapa em tela cheia com os pontos da noite e um cartão pequeno com resumo e botões. */
class MapaScreen(carContext: CarContext) : Screen(carContext) {

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var dados: Dados? = Repo.cache(carContext)
    private var carregando = dados == null
    private var falhou = false
    private var atualizadoEm: ZonedDateTime? = null
    private var ops: List<Op> = emptyList()

    private val mapa = MapaRenderer(carContext) { i ->
        ops.getOrNull(i)?.let { screenManager.push(DetalheScreen(carContext, it, i + 1)) }
    }

    private val tick = object : Runnable {
        override fun run() {
            atualizar()
            main.postDelayed(this, INTERVALO_MS)
        }
    }

    init {
        dados?.let { ops = Repo.ativas(it); mapa.ops = ops }
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(mapa)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                pedirLocalizacao()
                main.removeCallbacks(tick)
                main.post(tick)
            }

            override fun onStop(owner: LifecycleOwner) {
                main.removeCallbacks(tick)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                main.removeCallbacks(tick)
                mapa.parar()
                io.shutdown()
            }
        })
    }

    private fun pedirLocalizacao() {
        val perm = Manifest.permission.ACCESS_FINE_LOCATION
        if (carContext.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
            mapa.iniciarLocalizacao()
        } else {
            carContext.requestPermissions(listOf(perm)) { concedidas, _ ->
                if (concedidas.isNotEmpty()) mapa.iniciarLocalizacao()
            }
        }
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
                dados?.let { ops = Repo.ativas(it); mapa.ops = ops }
                invalidate()
            }
        }
    }

    private fun icone(res: Int) =
        CarIcon.Builder(IconCompat.createWithResource(carContext, res)).setTint(CarColor.DEFAULT).build()

    override fun onGetTemplate(): Template {
        val pane = Pane.Builder()
        if (carregando && dados == null) {
            pane.setLoading(true)
        } else {
            val hora = atualizadoEm?.format(DateTimeFormatter.ofPattern("HH:mm"))
            val resumo = when {
                ops.isEmpty() -> "Nenhuma operação agora"
                ops.size == 1 -> "1 operação agora"
                else -> "${ops.size} operações agora"
            }
            val detalhe = when {
                falhou && hora != null -> "Sem rede · última atualização $hora"
                falhou -> "Sem rede"
                hora != null -> "Atualizado $hora · toque num ponto"
                else -> "Toque num ponto para ver detalhes"
            }
            pane.addRow(Row.Builder().setTitle(resumo).addText(detalhe).build())
            pane.addAction(
                Action.Builder().setTitle("Lista")
                    .setOnClickListener { screenManager.push(OperacoesScreen(carContext)) }.build()
            )
            pane.addAction(Action.Builder().setTitle("Atualizar").setOnClickListener { atualizar() }.build())
        }

        val controles = MapController.Builder()
            .setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(Action.Builder().setIcon(icone(R.drawable.ic_zoom_in)).setOnClickListener { mapa.zoomMais() }.build())
                    .addAction(Action.Builder().setIcon(icone(R.drawable.ic_zoom_out)).setOnClickListener { mapa.zoomMenos() }.build())
                    .addAction(Action.Builder().setIcon(icone(R.drawable.ic_my_location)).setOnClickListener { mapa.irParaMim() }.build())
                    .addAction(Action.PAN)
                    .build()
            )
            .build()

        return MapWithContentTemplate.Builder()
            .setMapController(controles)
            .setContentTemplate(
                PaneTemplate.Builder(pane.build())
                    .setTitle("Lei Seca RJ")
                    .setHeaderAction(Action.APP_ICON)
                    .build()
            )
            .build()
    }

    companion object {
        private const val INTERVALO_MS = 5 * 60 * 1000L
    }
}
