package lol.bestai.rjnish.ui
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import lol.bestai.rjnish.data.ConnectionConfig
import lol.bestai.rjnish.data.EngineStatus

private const val AGY_CLOUD_URL = "https://antigravity.google.com"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AgyCloudScreen(
    engine: EngineStatus,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var opened by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (!opened) {
        Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(18.dp)) {
            IconButton(onClick=onClose,modifier=Modifier.background(DuetSurfaceMuted,CircleShape)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Back",tint=DuetInk)
            }
            Text("Antigravity Cloud",fontFamily=RjnishEditorialDisplay,color=DuetInk,fontSize=35.sp)
            SkyArt(Modifier.fillMaxWidth().height(186.dp).clip(RoundedCornerShape(26.dp)))
            Text("When Linux is away",fontFamily=RjnishEditorialDisplay,color=DuetInk,fontSize=26.sp)
            Text("Open a cloud chat when your laptop is asleep. Your Linux files stay on the laptop.",
                color=DuetInkSecondary,fontFamily=AnthropicSans,fontSize=15.sp)
            Button(onClick={ opened=true },modifier=Modifier.fillMaxWidth().height(52.dp)) { Text("Open cloud chat") }
        }
        return
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(100) }
    var currentUrl by remember { mutableStateOf(AGY_CLOUD_URL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DuetCanvas)
    ) {
        Surface(color = DuetCard, border = BorderStroke(0.5.dp, DuetBorder)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (webViewRef?.canGoBack() == true) webViewRef?.goBack() else onClose()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = DuetInk)
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text("Antigravity Cloud", fontFamily = AnthropicSerif, color = DuetInk, fontSize = 18.sp)
                    Text(
                        if (engine.online) "Linux online" else "Cloud fallback active",
                        fontFamily = AnthropicSans,
                        color = if (engine.online) DuetSage else DuetAmber,
                        fontSize = 11.5.sp
                    )
                }
                IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = DuetInk)
                }
                IconButton(
                    onClick = {
                        val scheme = runCatching { Uri.parse(currentUrl).scheme?.lowercase() }.getOrNull()
                        if (scheme == "https" || scheme == "http") {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                            }
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open in Chrome", tint = DuetTerracotta)
                }
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = DuetTerracotta,
                trackColor = DuetSurfaceMuted
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.setSupportMultipleWindows(false)
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val scheme = request?.url?.scheme?.lowercase() ?: return true
                            if (scheme != "https" && scheme != "http") return true
                            currentUrl = request.url.toString()
                            return false
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    loadUrl(AGY_CLOUD_URL)
                    webViewRef = this
                }
            },
            onRelease = { wv ->
                if (webViewRef === wv) webViewRef = null
                wv.stopLoading()
                wv.destroy()
            }
        )
    }
}

@Composable
fun SettingsScreen(
    config: ConnectionConfig,
    engine: EngineStatus,
    onBack: () -> Unit,
    onSaveConfig: (ConnectionConfig) -> Unit,
    onReconnect: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(DuetCanvas).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement=Arrangement.spacedBy(18.dp)) {
        Text("Back", Modifier.clickable(onClick=onBack).padding(8.dp),color=GlassAction)
        Text("Your computer",fontFamily=RjnishEditorialDisplay,fontWeight=FontWeight.Bold,fontSize=32.sp,color=DuetInk)
        Text(if(engine.online) "Connected to " + engine.hostname else "Offline", color=DuetInk)
        Text(config.lanUrl,color=DuetInkSecondary)
        Button(onClick=onReconnect) { Text("Reconnect") }
        Text("Run ./setup.sh on your computer to start the bridge. To change computers, clear SkyBridge storage in Android settings and pair again. This removes this phone’s local cache.",color=DuetInkSecondary)
    }
}
