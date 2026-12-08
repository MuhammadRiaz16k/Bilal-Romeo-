package com.example.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.IconStorageHelper
import com.example.model.WebAppProject
import kotlinx.coroutines.delay
import java.net.URI

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewSimulatorScreen(
    project: WebAppProject,
    customIconBitmap: Bitmap?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showSplash by remember(project.id, project.showSplashScreen) {
        mutableStateOf(project.showSplashScreen)
    }
    var hasOfflineError by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf(project.appName) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    LaunchedEffect(showSplash) {
        if (showSplash) {
            delay(1300)
            showSplash = false
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    val brandColor = Color(IconStorageHelper.parseAndroidColor(project.themeColorHex, 0xFF06B6D4.toInt()))
    val splashBgColor = Color(IconStorageHelper.parseAndroidColor(project.splashBgColorHex, 0xFF0F172A.toInt()))
    val splashBitmap = remember(customIconBitmap, project) {
        customIconBitmap ?: IconStorageHelper.generateDefaultBrandIcon(project, 256)
    }
    val targetHost = remember(project.websiteUrl) {
        try {
            URI(project.websiteUrl).host.orEmpty().lowercase()
        } catch (_: Exception) {
            ""
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!project.fullscreenMode) {
                Surface(
                    color = brandColor,
                    contentColor = Color.White,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .statusBarsPadding()
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("preview_close_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Exit preview")
                            }
                            Text(
                                text = pageTitle.ifBlank { project.appName },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                        }
                        IconButton(onClick = {
                            hasOfflineError = false
                            webViewRef?.reload()
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload page")
                        }
                    }
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = brandColor,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        if (project.enablePullToRefresh) {
                            isRefreshing = true
                            hasOfflineError = false
                            webViewRef?.reload()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.apply {
                                    javaScriptEnabled = project.enableJavaScript
                                    domStorageEnabled = project.enableDomStorage
                                    builtInZoomControls = project.enableZoomControls
                                    displayZoomControls = false
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                    if (project.customUserAgent.isNotBlank()) {
                                        userAgentString = project.customUserAgent
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val uri = request?.url ?: return false
                                        val scheme = uri.scheme?.lowercase().orEmpty()
                                        if (scheme !in listOf("http", "https")) {
                                            return try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                                true
                                            } catch (_: Exception) {
                                                true
                                            }
                                        }
                                        val host = uri.host?.lowercase().orEmpty()
                                        if (project.enableExternalLinksInBrowser &&
                                            targetHost.isNotBlank() &&
                                            !host.endsWith(targetHost)
                                        ) {
                                            return try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                                true
                                            } catch (_: Exception) {
                                                false
                                            }
                                        }
                                        return false
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        isRefreshing = false
                                        showSplash = false
                                        pageTitle = view?.title?.takeIf { it.isNotBlank() } ?: project.appName
                                        if (project.customCss.isNotBlank()) {
                                            val escapedCss = project.customCss
                                                .replace("\\", "\\\\")
                                                .replace("`", "\\`")
                                                .replace("$", "\\$")
                                            view?.evaluateJavascript(
                                                "(function(){var s=document.createElement('style');s.innerHTML=`$escapedCss`;document.head.appendChild(s);})();",
                                                null
                                            )
                                        }
                                        if (project.customJs.isNotBlank()) {
                                            view?.evaluateJavascript(project.customJs, null)
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            isRefreshing = false
                                            showSplash = false
                                            hasOfflineError = true
                                        }
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress
                                    }

                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        if (!project.enableFileUpload) return false
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = filePathCallback
                                        fileChooserLauncher.launch("*/*")
                                        return true
                                    }
                                }
                                loadUrl(project.websiteUrl)
                                webViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (hasOfflineError) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(splashBgColor)
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = brandColor,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = project.appName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = project.offlineMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(onClick = {
                                hasOfflineError = false
                                webViewRef?.loadUrl(project.websiteUrl)
                            }) {
                                Text("Retry Connection")
                            }
                        }
                    }
                }
            }

            if (project.showNavigationBar) {
                Surface(
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(onClick = {
                            if (webViewRef?.canGoBack() == true) webViewRef?.goBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        IconButton(onClick = {
                            if (webViewRef?.canGoForward() == true) webViewRef?.goForward()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                        }
                        IconButton(onClick = {
                            hasOfflineError = false
                            webViewRef?.loadUrl(project.websiteUrl)
                        }) {
                            Icon(Icons.Default.Home, contentDescription = "Home")
                        }
                        IconButton(onClick = {
                            hasOfflineError = false
                            webViewRef?.reload()
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(splashBgColor),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        bitmap = splashBitmap.asImageBitmap(),
                        contentDescription = "${project.appName} splash icon",
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = project.appName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}
