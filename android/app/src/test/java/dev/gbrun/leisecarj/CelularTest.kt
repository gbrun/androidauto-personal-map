package dev.gbrun.leisecarj

import android.Manifest
import android.content.pm.PackageManager
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CelularTest {
    @Test fun `tela do celular: sem barra de título e espaço da barra de status fora do WebView`() {
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertNull("barra de título nativa cobria o mapa", act.actionBar)
        val raiz = act.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        assertTrue("o WebView precisa estar dentro de um contêiner", raiz is FrameLayout)
        val web = (raiz as FrameLayout).getChildAt(0)
        assertTrue(web is WebView)
        assertEquals("WebView ignora padding: o espaço tem de ficar no contêiner", 0, web.paddingTop)
        assertTrue("contêiner deve reservar a barra de status", raiz.paddingTop > 0)
    }

    @Test fun `manifesto declara localização precisa e aproximada (Android 12+ exige as duas)`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val perms = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!.toSet()
        assertTrue(Manifest.permission.ACCESS_FINE_LOCATION in perms)
        assertTrue(Manifest.permission.ACCESS_COARSE_LOCATION in perms)
        assertTrue("androidx.car.app.MAP_TEMPLATES" in perms)
    }
}
