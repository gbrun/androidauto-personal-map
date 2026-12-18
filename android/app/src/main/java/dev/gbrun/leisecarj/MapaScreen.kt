package dev.gbrun.leisecarj

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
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
        // No Android 12+ é obrigatório pedir FINE e COARSE juntas; só FINE é ignorado pelo sistema.
        val perms = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (perms.any { carContext.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            mapa.iniciarLocalizacao()
        } else {
            carContext.requestPermissions(perms) { concedidas, _ ->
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

    // O ícone vai como bitmap, não como ID de recurso: o Android Auto guarda ícones em cache pelo ID,
    // e quando os IDs mudam entre versões do APK ele mostrava o desenho antigo (o "+" no lugar da seta).
    private fun icone(res: Int): CarIcon {
        val d = androidx.core.content.ContextCompat.getDrawable(carContext, res)!!
        val px = 96
        val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, px, px)
        d.draw(android.graphics.Canvas(bmp))
        return CarIcon.Builder(IconCompat.createWithResource(carContext, res)).setTint(CarColor.DEFAULT).build()
    }

    override fun onGetTemplate(): Template {
        val hora = Repo.horaDoFeed(dados)
        val resumo = when {
            carregando && dados == null -> "Carregando…"
            ops.isEmpty() -> "Nenhuma operação agora"
            ops.size == 1 -> "1 operação"
            else -> "${ops.size} operações"
        } + when {
            falhou && hora != null -> " · sem rede ($hora)"
            falhou -> " · sem rede"
            hora != null -> " · $hora"
            else -> ""
        }

        // O Android Auto exige algum conteúdo sobre o mapa: uma linha só, que é o botão da lista.
        val lista = ItemList.Builder().addItem(
            Row.Builder().setTitle("Lista · $resumo")
                .setOnClickListener { screenManager.push(OperacoesScreen(carContext)) }
                .build()
        ).build()

        val controles = MapController.Builder()
            .setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(Action.Builder().setIcon(icone(R.drawable.ic_zoom_in)).setOnClickListener { mapa.zoomMais() }.build())
                    .addAction(Action.Builder().setIcon(icone(R.drawable.ic_zoom_out)).setOnClickListener { mapa.zoomMenos() }.build())
                    .addAction(Action.Builder().setIcon(icone(R.drawable.ic_my_location)).setOnClickListener {
                        pedirLocalizacao()
                        if (!mapa.irParaMim()) CarToast.makeText(carContext, "Aguardando sua localização…", CarToast.LENGTH_SHORT).show()
                    }.build())
                    .addAction(Action.PAN)
                    .addAction(Action.Builder().setIcon(icone(R.drawable.ic_zoom_in)).setOnClickListener { }.build())
                    .build()
            )
            .build()

        return MapWithContentTemplate.Builder()
            .setMapController(controles)
            .setContentTemplate(ListTemplate.Builder().setSingleList(lista).build())
            .build()
    }

    companion object {
        private const val INTERVALO_MS = 5 * 60 * 1000L
    }
}
