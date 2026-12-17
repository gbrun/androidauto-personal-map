package dev.gbrun.leisecarj

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Surface
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

/** Mapa próprio (tiles do OpenStreetMap) desenhado direto na tela do carro, com zoom, arrastar e marcadores. */
class MapaRenderer(
    private val ctx: CarContext,
    private val aoTocar: (Int) -> Unit,
) : SurfaceCallback {

    private val main = Handler(Looper.getMainLooper())
    private val rede = Executors.newFixedThreadPool(3)
    private val cache = object : LruCache<String, Bitmap>(80) {}
    private val pendentes = HashSet<String>()

    private var surface: Surface? = null
    private var w = 0
    private var h = 0
    private var dp = 1f
    private var visivel: Rect? = null

    private var zoom = 11.0
    private var nx = lonX(-43.25)
    private var ny = latY(-22.93)
    private var moveuMapa = false
    private var centrouNoUsuario = false
    private var centrarQuandoChegar = false

    private var usuario: Location? = null
    private var lm: LocationManager? = null
    private var ouvindo = false

    var ops: List<Op> = emptyList()
        set(v) {
            field = v
            if (!moveuMapa && usuario == null) ajustarAosPontos()
            redesenhar()
        }

    private val pFundo = Paint().apply { color = 0xFFE9E5DC.toInt() }
    private val pTile = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pPin = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pBorda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFFFFFFF.toInt() }
    private val pTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }
    private val pAtrib = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF333333.toInt() }

    // ---------- localização ----------
    private val ouvinte = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            usuario = l
            if (centrarQuandoChegar) {
                centrarQuandoChegar = false
                nx = lonX(l.longitude); ny = latY(l.latitude); zoom = max(zoom, 15.0)
            } else if (!moveuMapa && !centrouNoUsuario) {
                centrouNoUsuario = true
                nx = lonX(l.longitude); ny = latY(l.latitude); zoom = 14.0
            }
            redesenhar()
        }
        @Deprecated("API antiga")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    fun iniciarLocalizacao() {
        if (ouvindo) return
        try {
            val m = ctx.getSystemService(LocationManager::class.java) ?: return
            lm = m
            val provs = buildList {
                if (android.os.Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
                add(LocationManager.GPS_PROVIDER); add(LocationManager.NETWORK_PROVIDER)
            }
            for (p in provs) {
                try {
                    if (!m.allProviders.contains(p)) continue
                    m.requestLocationUpdates(p, 3000L, 5f, ouvinte, Looper.getMainLooper())
                    ouvindo = true
                    m.getLastKnownLocation(p)?.let { if (usuario == null) ouvinte.onLocationChanged(it) }
                } catch (e: IllegalArgumentException) {
                }
            }
        } catch (e: SecurityException) {
            // sem permissão: o mapa continua funcionando, só sem a bolinha azul
        } catch (e: Exception) {
        }
    }

    fun parar() {
        try { lm?.removeUpdates(ouvinte) } catch (e: Exception) {}
        ouvindo = false
    }

    // ---------- ações dos botões ----------
    fun zoomMais() = zoomPor(1.0)
    fun zoomMenos() = zoomPor(-1.0)
    private fun zoomPor(d: Double) {
        zoom = (zoom + d).coerceIn(3.0, 19.0); moveuMapa = true; redesenhar()
    }

    /** Devolve false se ainda não há posição (vai centralizar assim que ela chegar). */
    fun irParaMim(): Boolean {
        val l = usuario
        if (l == null) { centrarQuandoChegar = true; return false }
        nx = lonX(l.longitude); ny = latY(l.latitude); zoom = max(zoom, 15.0); moveuMapa = true; redesenhar()
        return true
    }

    private fun ajustarAosPontos() {
        val pts = ops.filter { it.lat != null && it.lon != null }
        if (pts.isEmpty() || w == 0) return
        val xs = pts.map { lonX(it.lon!!) }; val ys = pts.map { latY(it.lat!!) }
        val dx = xs.max() - xs.min(); val dy = ys.max() - ys.min()
        nx = (xs.max() + xs.min()) / 2; ny = (ys.max() + ys.min()) / 2
        val larg = (visivel?.width() ?: w).toDouble(); val alt = (visivel?.height() ?: h).toDouble()
        val zx = if (dx > 1e-9) log2(larg * 0.7 / (256.0 * dp * dx)) else 16.0
        val zy = if (dy > 1e-9) log2(alt * 0.7 / (256.0 * dp * dy)) else 16.0
        zoom = min(min(zx, zy), 15.0).coerceIn(3.0, 19.0)
    }

    // ---------- SurfaceCallback ----------
    override fun onSurfaceAvailable(c: SurfaceContainer) {
        surface = c.surface; w = c.width; h = c.height
        dp = if (c.dpi > 0) c.dpi / 160f else 1f
        if (!moveuMapa && usuario == null) ajustarAosPontos()
        redesenhar()
    }

    override fun onSurfaceDestroyed(c: SurfaceContainer) { surface = null }
    override fun onVisibleAreaChanged(visibleArea: Rect) { visivel = Rect(visibleArea); redesenhar() }
    override fun onStableAreaChanged(stableArea: Rect) {}

    override fun onScroll(distanceX: Float, distanceY: Float) {
        val ws = worldSize()
        nx += distanceX / ws; ny += distanceY / ws
        ny = ny.coerceIn(0.0, 1.0); moveuMapa = true; redesenhar()
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        if (scaleFactor <= 0f) return
        val ax = ancoraX(); val ay = ancoraY()
        val fx = if (focusX > 0f) focusX else ax; val fy = if (focusY > 0f) focusY else ay
        val ws0 = worldSize()
        val tx = nx + (fx - ax) / ws0; val ty = ny + (fy - ay) / ws0
        zoom = (zoom + ln(scaleFactor.toDouble()) / ln(2.0)).coerceIn(3.0, 19.0)
        val ws1 = worldSize()
        nx = tx - (fx - ax) / ws1; ny = (ty - (fy - ay) / ws1).coerceIn(0.0, 1.0)
        moveuMapa = true; redesenhar()
    }

    override fun onClick(x: Float, y: Float) {
        val i = achar(x, y)
        if (i >= 0) main.post { aoTocar(i) }
    }

    // ---------- desenho ----------
    private fun worldSize() = 256.0 * dp * 2.0.pow(zoom)
    private fun ancoraX() = (visivel?.exactCenterX() ?: (w / 2f))
    private fun ancoraY() = (visivel?.exactCenterY() ?: (h / 2f))

    fun redesenhar() {
        val s = surface ?: return
        if (!s.isValid || w == 0) return
        val c: Canvas = try { s.lockCanvas(null) } catch (e: Exception) { return } ?: return
        try { desenhar(c) } finally { try { s.unlockCanvasAndPost(c) } catch (e: Exception) {} }
    }

    private fun desenhar(c: Canvas) {
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), pFundo)
        val ax = ancoraX(); val ay = ancoraY()
        val zi = floor(zoom).toInt().coerceIn(2, 19)
        val n = 1 shl zi
        val ts = 256.0 * dp * 2.0.pow(zoom - zi)
        val t0x = floor(nx * n + (0 - ax) / ts).toInt(); val t1x = floor(nx * n + (w - ax) / ts).toInt()
        val t0y = floor(ny * n + (0 - ay) / ts).toInt(); val t1y = floor(ny * n + (h - ay) / ts).toInt()
        for (ty in max(t0y, 0)..min(t1y, n - 1)) {
            for (tx in t0x..t1x) {
                val xm = ((tx % n) + n) % n
                val bmp = tile(zi, xm, ty) ?: continue
                val l = (ax + (tx - nx * n) * ts).toFloat(); val t = (ay + (ty - ny * n) * ts).toFloat()
                c.drawBitmap(bmp, null, RectF(l, t, l + ts.toFloat() + 1f, t + ts.toFloat() + 1f), pTile)
            }
        }
        // marcadores
        val ws = worldSize()
        val r = 15f * dp
        pBorda.strokeWidth = 2.5f * dp
        pTexto.textSize = 15f * dp
        ops.forEachIndexed { i, o ->
            val la = o.lat ?: return@forEachIndexed; val lo = o.lon ?: return@forEachIndexed
            val sx = (ax + (lonX(lo) - nx) * ws).toFloat(); val sy = (ay + (latY(la) - ny) * ws).toFloat()
            if (sx < -r || sy < -r || sx > w + r || sy > h + r) return@forEachIndexed
            pPin.color = if (o.aproximada) 0xFFF0A030.toInt() else 0xFFFF4A2B.toInt()
            c.drawCircle(sx, sy, r, pPin); c.drawCircle(sx, sy, r, pBorda)
            c.drawText("${i + 1}", sx, sy + pTexto.textSize * 0.35f, pTexto)
        }
        // você
        usuario?.let { u ->
            val sx = (ax + (lonX(u.longitude) - nx) * ws).toFloat(); val sy = (ay + (latY(u.latitude) - ny) * ws).toFloat()
            pPin.color = 0xFF1A73E8.toInt()
            c.drawCircle(sx, sy, 9f * dp, pPin); c.drawCircle(sx, sy, 9f * dp, pBorda)
        }
        pAtrib.textSize = 11f * dp
        c.drawText("© OpenStreetMap", 8f * dp, h - 8f * dp, pAtrib)
    }

    private fun achar(x: Float, y: Float): Int {
        val ax = ancoraX(); val ay = ancoraY(); val ws = worldSize()
        var melhor = -1; var dmin = (28f * dp).toDouble()
        ops.forEachIndexed { i, o ->
            val la = o.lat ?: return@forEachIndexed; val lo = o.lon ?: return@forEachIndexed
            val sx = ax + (lonX(lo) - nx) * ws; val sy = ay + (latY(la) - ny) * ws
            val d = Math.hypot(sx - x, sy - y)
            if (d < dmin) { dmin = d; melhor = i }
        }
        return melhor
    }

    // ---------- tiles ----------
    private fun tile(z: Int, x: Int, y: Int): Bitmap? {
        val k = "$z/$x/$y"
        cache.get(k)?.let { return it }
        synchronized(pendentes) { if (!pendentes.add(k)) return null }
        rede.execute {
            try {
                val cn = URL("https://tile.openstreetmap.org/$k.png").openConnection() as HttpURLConnection
                cn.setRequestProperty("User-Agent", "LeiSecaRJ-pessoal/0.1 (uso pessoal; github.com/gbrun/androidauto-personal-map)")
                cn.connectTimeout = 8000; cn.readTimeout = 8000
                val b = cn.inputStream.use { BitmapFactory.decodeStream(it) }
                if (b != null) { cache.put(k, b); main.post { redesenhar() } }
            } catch (e: Exception) {
            } finally {
                synchronized(pendentes) { pendentes.remove(k) }
            }
        }
        return null
    }

    private companion object {
        fun lonX(lon: Double) = (lon + 180.0) / 360.0
        fun latY(lat: Double): Double {
            val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
            return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0
        }
        fun log2(v: Double) = ln(v) / ln(2.0)
    }
}
