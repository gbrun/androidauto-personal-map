package dev.gbrun.leisecarj

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** No celular mostra a mesma página web (mapa + lista); no carro o app é o Android Auto. */
class MainActivity : Activity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raiz = BuildConfig.DATA_URL.substringBeforeLast("/") + "/"
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    // links do próprio site ficam aqui; Google Maps e outros abrem no navegador/app
                    if (r.url.toString().startsWith(raiz)) return false
                    startActivity(Intent(Intent.ACTION_VIEW, r.url))
                    return true
                }
            }
        }
        // Com targetSdk 35+ a tela vai de ponta a ponta: o conteúdo passaria por baixo da barra de status.
        // O listener de insets não chegou ao WebView em alguns aparelhos, então reservamos o espaço pelas
        // dimensões do sistema (e o listener só aumenta, se o sistema informar mais).
        fun dimen(nome: String): Int {
            val id = resources.getIdentifier(nome, "dimen", "android")
            return if (id > 0) resources.getDimensionPixelSize(id) else 0
        }
        val topo = dimen("status_bar_height")
        val base = dimen("navigation_bar_height")
        val caixa = android.widget.FrameLayout(this)
        caixa.addView(web, android.widget.FrameLayout.LayoutParams(-1, -1))
        caixa.setPadding(0, topo, 0, base)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(caixa) { v, insets ->
            val b = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                    androidx.core.view.WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(b.left, maxOf(b.top, topo), b.right, maxOf(b.bottom, base))
            androidx.core.view.WindowInsetsCompat.CONSUMED
        }
        // Mesma cor de fundo da página (claro/escuro) nas faixas das barras do sistema.
        val noite = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val fundo = if (noite) 0xFF12151A.toInt() else 0xFFF6F7F9.toInt()
        window.decorView.setBackgroundColor(fundo)
        caixa.setBackgroundColor(fundo)
        web.setBackgroundColor(fundo)
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !noite
            isAppearanceLightNavigationBars = !noite
        }
        caixa.removeView(web); web.setPadding(0, topo, 0, base); setContentView(web)
        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(raiz)
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onPause() {
        web.onPause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
