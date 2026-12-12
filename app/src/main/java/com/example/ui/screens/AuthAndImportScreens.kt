package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.SpotifyImportState
import com.example.model.YouTubeAuthSessionPayload
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalSonoraAccent
import com.example.ui.theme.LocalSonoraPalette
import com.example.ui.theme.SonoraSuccess
import org.json.JSONObject
import org.json.JSONTokener

private const val YTM_SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F"
private const val CHROME_MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private const val YTCFG_PROBE = """
    (function() {
        try {
            var g = window.ytcfg && window.ytcfg.get ? window.ytcfg.get.bind(window.ytcfg) : function() { return null; };
            var d = window.ytcfg && window.ytcfg.data_ ? window.ytcfg.data_ : {};
            var sessionIdx = g('SESSION_INDEX');
            if (sessionIdx === null || sessionIdx === undefined) sessionIdx = d.SESSION_INDEX;
            return JSON.stringify({
                loggedIn: Boolean(g('LOGGED_IN') || d.LOGGED_IN),
                visitorData: String(g('VISITOR_DATA') || d.VISITOR_DATA || ''),
                dataSyncId: String(g('DATASYNC_ID') || d.DATASYNC_ID || ''),
                delegatedSessionId: String(g('DELEGATED_SESSION_ID') || d.DELEGATED_SESSION_ID || ''),
                authUser: String(sessionIdx !== null && sessionIdx !== undefined ? sessionIdx : '0'),
                clientVersion: String(g('INNERTUBE_CLIENT_VERSION') || d.INNERTUBE_CLIENT_VERSION || '')
            });
        } catch (e) {
            return JSON.stringify({ loggedIn: false, error: String(e) });
        }
    })();
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeSignInScreen(
    isSyncing: Boolean,
    authError: String?,
    onCookiesCaptured: (String) -> Unit = {},
    onSessionCaptured: ((YouTubeAuthSessionPayload) -> Unit)? = null,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    val accent = LocalSonoraAccent.current
    val palette = LocalSonoraPalette.current

    var pageProgress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(YTM_SIGN_IN_URL) }
    var capturedOnce by remember { mutableStateOf(false) }
    var rendererCrashed by remember {
        mutableStateOf(
            com.example.data.network.PoTokenWebViewManager.isProcessRendererInCooldown() ||
                com.example.data.network.PoTokenWebViewManager.isUnsupportedHeadlessWebView()
        )
    }
    var showManualMode by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var manualCookieInput by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                webViewClient = WebViewClient()
                webChromeClient = null
                destroy()
            }
            webViewRef = null
        }
    }

    fun emitCapturedSession(payload: YouTubeAuthSessionPayload) {
        if (capturedOnce) return
        capturedOnce = true
        if (onSessionCaptured != null) {
            onSessionCaptured(payload)
        } else {
            onCookiesCaptured(payload.cookies)
        }
    }

    fun collectMergedCookies(): Pair<String, Boolean> {
        val cookieManager = CookieManager.getInstance()
        cookieManager.flush()
        val ytRootCookies = cookieManager.getCookie("https://youtube.com").orEmpty()
        val ytWwwCookies = cookieManager.getCookie("https://www.youtube.com").orEmpty()
        val ytmCookies = cookieManager.getCookie("https://music.youtube.com").orEmpty()
        val mergedMap = linkedMapOf<String, String>()
        listOf(ytRootCookies, ytWwwCookies, ytmCookies).forEach { raw ->
            raw.split(";").forEach { part ->
                val trimmed = part.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx > 0) {
                    val key = trimmed.substring(0, eqIdx).trim()
                    val value = trimmed.substring(eqIdx + 1).trim()
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        mergedMap[key] = value
                    }
                }
            }
        }
        val combined = mergedMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val hasAuthCookie = mergedMap.containsKey("SAPISID") ||
            mergedMap.containsKey("__Secure-3PAPISID") ||
            mergedMap.containsKey("__Secure-1PAPISID")
        return combined to hasAuthCookie
    }

    fun checkCookiesAndComplete(webView: WebView? = webViewRef, requireYtCfg: Boolean = true) {
        runCatching {
            val (combined, hasAuthCookie) = collectMergedCookies()
            if (!hasAuthCookie || capturedOnce) return

            if (webView != null) {
                webView.evaluateJavascript(YTCFG_PROBE) { raw ->
                    val (latestCookies, stillAuthed) = runCatching { collectMergedCookies() }
                        .getOrDefault(combined to hasAuthCookie)
                    if (!stillAuthed || capturedOnce) return@evaluateJavascript

                    val parsedObj = runCatching {
                        val trimmed = raw.orEmpty().trim()
                        val unwrapped = if (trimmed.startsWith("\"")) {
                            JSONTokener(trimmed).nextValue()?.toString().orEmpty()
                        } else {
                            trimmed
                        }
                        JSONObject(unwrapped)
                    }.getOrNull()

                    val loggedIn = parsedObj?.optBoolean("loggedIn", false) == true
                    if (!requireYtCfg || loggedIn) {
                        val payload = YouTubeAuthSessionPayload(
                            cookies = latestCookies,
                            visitorData = parsedObj?.optString("visitorData").orEmpty(),
                            dataSyncId = parsedObj?.optString("dataSyncId").orEmpty(),
                            delegatedSessionId = parsedObj?.optString("delegatedSessionId").orEmpty(),
                            authUser = parsedObj?.optString("authUser").orEmpty().ifBlank { "0" },
                            clientVersion = parsedObj?.optString("clientVersion").orEmpty()
                        )
                        emitCapturedSession(payload)
                    }
                }
            } else if (!requireYtCfg) {
                emitCapturedSession(YouTubeAuthSessionPayload(cookies = combined))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("yt_signin_screen")
    ) {
        // Glass Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("yt_signin_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Cerrar inicio de sesión",
                    tint = palette.textPrimary
                )
            }
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Conectar YouTube Music",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary
                )
                Text(
                    text = "Inicia sesión con tu cuenta de Google",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
            if (isSyncing) {
                CircularProgressIndicator(
                    color = accent,
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.2.dp
                )
            } else if (!rendererCrashed && !showManualMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { showManualMode = true },
                        modifier = Modifier.testTag("yt_signin_manual_button")
                    ) {
                        Text("Cookie", color = palette.textSecondary)
                    }
                    TextButton(
                        onClick = {
                            capturedOnce = false
                            checkCookiesAndComplete(webView = webViewRef, requireYtCfg = false)
                        },
                        modifier = Modifier.testTag("yt_signin_verify_button")
                    ) {
                        Text("Sincronizar", color = accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (pageProgress in 1..99 && !rendererCrashed && !showManualMode) {
            LinearProgressIndicator(
                progress = { pageProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = accent,
                trackColor = palette.hairline
            )
        }

        if (!authError.isNullOrBlank()) {
            Surface(
                color = palette.elevated,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = authError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (rendererCrashed || showManualMode) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (rendererCrashed) {
                                "El navegador integrado no pudo iniciarse en este dispositivo"
                            } else {
                                "Iniciar sesión con YouTube Music"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (rendererCrashed) {
                                "Puedes reintentar el navegador en modo compatible o pegar tus cookies de sesión de music.youtube.com para conectar tu cuenta al instante."
                            } else {
                                "Pega tus cookies de sesión de music.youtube.com (deben incluir SAPISID) o vuelve al inicio de sesión web con Google."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        Button(
                            onClick = {
                                rendererCrashed = false
                                showManualMode = false
                                pageProgress = 0
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.buttonAccent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(
                                if (rendererCrashed) "Reintentar inicio de sesión web"
                                else "Volver al inicio de sesión web"
                            )
                        }
                    }
                }

                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Conexión rápida con Cookie de YouTube Music",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        OutlinedTextField(
                            value = manualCookieInput,
                            onValueChange = { manualCookieInput = it },
                            label = { Text("Cookie (incluye SAPISID=...)") },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent,
                                unfocusedBorderColor = palette.hairline,
                                focusedLabelColor = accent,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                capturedOnce = false
                                emitCapturedSession(YouTubeAuthSessionPayload(cookies = manualCookieInput.trim()))
                            },
                            enabled = manualCookieInput.contains("SAPISID"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.buttonAccent,
                                contentColor = palette.onAccent
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Conectar sesión", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                        runCatching {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        }
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.userAgentString = CHROME_MOBILE_UA
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            settings.safeBrowsingEnabled = false
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                url?.let { currentUrl = it }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                url?.let { currentUrl = it }
                                if (url != null && url.startsWith("https://music.youtube.com")) {
                                    checkCookiesAndComplete(webView = view, requireYtCfg = true)
                                }
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                if (url != null && url.startsWith("https://music.youtube.com")) {
                                    checkCookiesAndComplete(webView = view, requireYtCfg = true)
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                com.example.data.network.PoTokenWebViewManager.markProcessRendererCrash()
                                rendererCrashed = true
                                runCatching {
                                    view?.webViewClient = WebViewClient()
                                    view?.webChromeClient = null
                                    view?.stopLoading()
                                    view?.destroy()
                                }
                                webViewRef = null
                                return true
                            }
                        }
                        webViewRef = this
                        loadUrl(YTM_SIGN_IN_URL)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyImportSheet(
    importState: SpotifyImportState,
    onDismiss: () -> Unit,
    onImportUrl: (String) -> Unit,
    onImportText: (String, String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onReset: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var urlInput by remember { mutableStateOf("") }
    var textPlaylistTitle by remember { mutableStateOf("") }
    var textTracksInput by remember { mutableStateOf("") }

    val accent = LocalSonoraAccent.current
    val palette = LocalSonoraPalette.current
    val spotifyGreen = Color(0xFF1DB954)

    com.example.ui.components.SonoraLiquidModalSheet(
        onDismissRequest = {
            onReset()
            onDismiss()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("spotify_import_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(spotifyGreen.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryAdd,
                            contentDescription = null,
                            tint = spotifyGreen
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Importar desde Spotify",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Convierte playlists a YouTube Music sin anuncios",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
                IconButton(
                    onClick = {
                        onReset()
                        onDismiss()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = palette.textSecondary)
                }
            }

            Spacer(Modifier.height(16.dp))

            when (importState) {
                is SpotifyImportState.FetchingSpotify -> {
                    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = spotifyGreen)
                            Text(
                                text = importState.message,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                        }
                    }
                }

                is SpotifyImportState.MatchingTracks -> {
                    val progress = if (importState.totalCount > 0) {
                        importState.processedCount.toFloat() / importState.totalCount.toFloat()
                    } else 0f

                    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Sync, contentDescription = null, tint = accent)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = importState.playlistTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = palette.textPrimary
                                )
                            }
                            Text(
                                text = "Emparejando ${importState.processedCount} de ${importState.totalCount} canciones (${importState.matchedCount} encontradas)...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = spotifyGreen,
                                trackColor = palette.hairline
                            )
                            if (importState.currentTrackName.isNotBlank()) {
                                Text(
                                    text = "Buscando: ${importState.currentTrackName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textTertiary
                                )
                            }
                        }
                    }
                }

                is SpotifyImportState.Completed -> {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = SonoraSuccess,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "¡Playlist importada!",
                                style = MaterialTheme.typography.headlineMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "\"${importState.playlistTitle}\" • ${importState.matchedCount} de ${importState.totalCount} canciones listas sin anuncios.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onReset,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, palette.hairline),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text("Importar otra", color = palette.textPrimary)
                                }
                                Button(
                                    onClick = {
                                        val id = importState.playlistId
                                        onReset()
                                        onDismiss()
                                        onOpenPlaylist(id)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.buttonAccent,
                                        contentColor = palette.onAccent
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_imported_playlist_button")
                                ) {
                                    Text("Abrir playlist")
                                }
                            }
                        }
                    }
                }

                is SpotifyImportState.Failed -> {
                    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No se pudo importar",
                                style = MaterialTheme.typography.titleLarge,
                                color = accent
                            )
                            Text(
                                text = importState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                            Button(
                                onClick = onReset,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.buttonAccent,
                                    contentColor = palette.onAccent
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Intentar de nuevo")
                            }
                        }
                    }
                }

                SpotifyImportState.Idle -> {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color.Transparent,
                        contentColor = palette.textPrimary,
                        indicator = { tabPositions ->
                            SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = spotifyGreen
                            )
                        }
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Enlace de Spotify") }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Lista de texto") }
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    if (selectedTab == 0) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("URL de playlist o álbum de Spotify") },
                            placeholder = { Text("https://open.spotify.com/playlist/...") },
                            leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = spotifyGreen) },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        clipboard.getText()?.text?.let { urlInput = it }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = "Pegar del portapapeles",
                                        tint = palette.textSecondary
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = spotifyGreen,
                                unfocusedBorderColor = palette.hairline,
                                focusedLabelColor = spotifyGreen,
                                cursorColor = spotifyGreen,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("spotify_url_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Pega cualquier enlace público de playlist o álbum de Spotify (open.spotify.com o spotify.link). Sonora buscará cada canción en YouTube Music automáticamente.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { onImportUrl(urlInput) },
                            enabled = urlInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = spotifyGreen, contentColor = Color.Black),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_spotify_url_import")
                        ) {
                            Icon(Icons.Rounded.LibraryAdd, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Importar playlist de Spotify", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedTextField(
                            value = textPlaylistTitle,
                            onValueChange = { textPlaylistTitle = it },
                            label = { Text("Nombre de la playlist") },
                            placeholder = { Text("Mis favoritas de Spotify") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = spotifyGreen,
                                unfocusedBorderColor = palette.hairline,
                                focusedLabelColor = spotifyGreen,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = textTracksInput,
                            onValueChange = { textTracksInput = it },
                            label = { Text("Canciones (una por línea: Título - Artista)") },
                            placeholder = { Text("Blinding Lights - The Weeknd\nTití Me Preguntó - Bad Bunny") },
                            leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = spotifyGreen) },
                            minLines = 4,
                            maxLines = 7,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = spotifyGreen,
                                unfocusedBorderColor = palette.hairline,
                                focusedLabelColor = spotifyGreen,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("spotify_text_input")
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { onImportText(textPlaylistTitle, textTracksInput) },
                            enabled = textTracksInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = spotifyGreen, contentColor = Color.Black),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_spotify_text_import")
                        ) {
                            Text("Importar canciones", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
