package com.hyperkhit.vpn

import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.hyperkhit.vpn.model.ConnectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HyperKhitRobolectricTest {

  @Test
  fun `app name matches Hyper Khit VPN`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Hyper Khit VPN", appName)
  }

  @Test
  fun `MainActivity configures full screen WebView with JS DOM storage AndroidBridge and remote URL`() {
    assertEquals("https://hyperkhitvpn.hlainghtetaung.com/", MainActivity.REMOTE_UI_URL)
    assertEquals("file:///android_asset/index.html", MainActivity.LOCAL_FALLBACK_URL)
    val bustedUrl = MainActivity.buildCacheBustedRemoteUrl(1700000000000L)
    assertEquals("https://hyperkhitvpn.hlainghtetaung.com/?v=1700000000000", bustedUrl)

    assertEquals("DISCONNECTED", MainActivity.mapBridgeStatus(ConnectionState.DISCONNECTED))
    assertEquals("CONNECTING", MainActivity.mapBridgeStatus(ConnectionState.CONNECTING))
    assertEquals("CONNECTED", MainActivity.mapBridgeStatus(ConnectionState.CONNECTED))
    assertEquals("DISCONNECTED", MainActivity.mapBridgeStatus(ConnectionState.ERROR))

    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    val activity = controller.get()
    val root = activity.findViewById<ViewGroup>(android.R.id.content)
    val webView = findWebView(root)
    assertNotNull(webView)
    requireNotNull(webView)

    assertTrue(webView.settings.javaScriptEnabled)
    assertTrue(webView.settings.domStorageEnabled)

    val shadowWebView = shadowOf(webView)
    val bridge = shadowWebView.getJavascriptInterface("AndroidBridge")
    assertNotNull(bridge)
    assertTrue(shadowWebView.lastLoadedUrl?.startsWith(MainActivity.REMOTE_UI_URL) == true)

    controller.pause().stop().destroy()
  }

  @Test
  fun `bundled single-file offline fallback asset exists and uses encrypted api`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val assetFiles = context.assets.list("")?.toSet().orEmpty()
    assertTrue(assetFiles.contains("index.html"))
    assertTrue(!assetFiles.contains("styles.css"))
    assertTrue(!assetFiles.contains("app.js"))

    val html = context.assets.open("index.html").bufferedReader().use { it.readText() }
    assertTrue(html.contains("HYPER KHIT"))
    assertTrue(html.contains("https://hyperkhitvpn.hlainghtetaung.com/api.php"))
    assertTrue(html.contains("hsuhsumyat"))
    assertTrue(html.contains("AndroidBridge"))
    assertTrue(html.contains("onVpnStateChanged"))
    assertTrue(html.contains("onNativeApiSync"))
    assertTrue(html.contains("pingServers"))
    assertTrue(html.contains("onServerPingUpdated"))
    assertTrue(!html.contains("api.hlainghtetaung.com/vpn-key/api.php"))
    assertTrue(!html.contains("raw.githubusercontent.com/hlainghtetaungdev/mec"))
  }

  private fun findWebView(group: ViewGroup?): WebView? {
    if (group == null) return null
    for (i in 0 until group.childCount) {
      val child = group.getChildAt(i)
      if (child is WebView) return child
      if (child is ViewGroup) {
        val nested = findWebView(child)
        if (nested != null) return nested
      }
    }
    return null
  }
}
