package dev.endlesssea.app.ui.details

import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.blurIfSupported

/**
 * Lecteur intégré esthétique (bandes-annonces, openings, endings) qui garde
 * l'utilisateur dans l'application sans quitter la fiche.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun InAppTrailerDialog(
    url: String,
    onDismiss: () -> Unit,
    title: String = t("Bande-annonce"),
    subtitle: String? = null,
    badge: String? = null,
    backdropUrl: String? = null,
) {
    val embed = remember(url) { TrailerUrls.embed(url) }
    val direct = remember(url) { TrailerUrls.isDirect(url) }
    val artUrl = remember(url, backdropUrl) { backdropUrl ?: TrailerUrls.thumbnail(url) }
    val isThemeAudioOrClip = remember(title, badge) {
        val tag = (badge ?: title).lowercase()
        tag.contains("opening") || tag.contains("ending") || tag.startsWith("op") || tag.startsWith("ed")
    }
    var expanded by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var retryToken by remember { mutableIntStateOf(0) }
    var altEmbedMode by remember { mutableStateOf(false) }

    val resolvedEmbed = remember(embed, altEmbedMode) {
        if (embed == null) null
        else if (altEmbedMode && embed.contains("youtube-nocookie.com")) {
            embed.replace("https://www.youtube-nocookie.com/embed/", "https://www.youtube.com/embed/")
        } else embed
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // ÉCRAN NOIR AVEC LE SON : un Dialog Compose n'ouvre pas dans la
        // fenêtre de l'Activity, il en crée une SECONDE, avec son propre
        // jeton de fenêtre. L'accélération matérielle déclarée au niveau de
        // l'application ne la suit pas toujours, et la vidéo HTML5 d'un
        // WebView (comme la surface d'ExoPlayer) exige ce chemin matériel :
        // sans lui, le décodage continue — donc on entend la bande-annonce —
        // mais l'image n'est jamais composée, d'où le rectangle noir.
        // On repose donc le drapeau explicitement sur la fenêtre du dialogue.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            dialogWindow?.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            )
            onDispose { }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.86f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .systemBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            if (!artUrl.isNullOrBlank()) {
                SafeAsyncImage(
                    url = artUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .blurIfSupported(28.dp),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF060911).copy(alpha = 0.82f),
                                    Color(0xFF0A101B).copy(alpha = 0.72f),
                                    Color(0xFF05070D).copy(alpha = 0.90f),
                                ),
                            ),
                        ),
                )
            }

            Surface(
                modifier = Modifier
                    .then(
                        if (expanded) Modifier.fillMaxSize().padding(8.dp)
                        else Modifier.fillMaxWidth().widthIn(max = 680.dp).padding(horizontal = 14.dp, vertical = 16.dp),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(if (expanded) 20.dp else 26.dp),
                color = Color(0xFF0E131D).copy(alpha = 0.96f),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                tonalElevation = 8.dp,
                shadowElevation = 20.dp,
            ) {
                Column(modifier = if (expanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isThemeAudioOrClip) Icons.Filled.MusicNote else Icons.Filled.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                ) {
                                    Text(
                                        text = t(badge ?: title),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                if (!subtitle.isNullOrBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (subtitle.isNullOrBlank()) {
                                Text(
                                    text = t(title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                Text(
                                    text = t("Lecteur intégré Endless Sea"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.62f),
                                    maxLines = 1,
                                )
                            }
                        }

                        if (direct) {
                            IconButton(
                                onClick = { muted = !muted },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("inapp_trailer_mute"),
                            ) {
                                Icon(
                                    imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = t(if (muted) "Réactiver le son" else "Couper le son"),
                                    tint = Color.White.copy(alpha = 0.88f),
                                )
                            }
                        }

                        IconButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("inapp_trailer_fullscreen"),
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = t(if (expanded) "Réduire" else "Plein écran"),
                                tint = Color.White.copy(alpha = 0.88f),
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .testTag("inapp_trailer_close"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = t("Fermer"),
                                tint = Color.White,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (expanded) Modifier.weight(1f)
                                else Modifier.aspectRatio(16f / 9f),
                            )
                            .padding(horizontal = if (expanded) 8.dp else 12.dp)
                            // Pas de .clip() ici : découper en coins arrondis
                            // force Compose à composer ce sous-arbre dans un
                            // tampon hors écran, ce qu'une surface vidéo
                            // (WebView HTML5 ou SurfaceView d'ExoPlayer) ne
                            // traverse pas — elle ressort noire alors que le
                            // son continue. L'arrondi reste porté par la carte
                            // Surface qui entoure le lecteur.
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (direct) {
                            DirectTrailerPlayer(
                                url = url,
                                muted = muted,
                                retryToken = retryToken,
                                backdropUrl = artUrl,
                                onRetry = { retryToken++ },
                            )
                        } else {
                            EmbedTrailerView(
                                url = resolvedEmbed ?: url,
                                embedded = resolvedEmbed != null,
                                retryToken = retryToken,
                                backdropUrl = artUrl,
                                onRetry = { retryToken++ },
                                onToggleAltMode = if (embed?.contains("youtube") == true) {
                                    {
                                        altEmbedMode = !altEmbedMode
                                        retryToken++
                                    }
                                } else null,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val hostLabel = remember(url) {
                            runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull().orEmpty()
                        }
                        Text(
                            text = if (hostLabel.isNotBlank()) hostLabel else t("Flux intégré"),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.56f),
                            maxLines = 1,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!direct && embed?.contains("youtube") == true) {
                                TextButton(
                                    onClick = {
                                        altEmbedMode = !altEmbedMode
                                        retryToken++
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        t(if (altEmbedMode) "Lecteur privé" else "Mode alternatif"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            TextButton(
                                onClick = { retryToken++ },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White.copy(alpha = 0.8f),
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(t("Recharger"), color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun DirectTrailerPlayer(
    url: String,
    muted: Boolean,
    retryToken: Int,
    backdropUrl: String?,
    onRetry: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var buffering by remember(url, retryToken) { mutableStateOf(true) }
    var errorMessage by remember(url, retryToken) { mutableStateOf<String?>(null) }

    val player = remember(url, retryToken) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }

    androidx.compose.runtime.LaunchedEffect(player, muted) {
        player.volume = if (muted) 0f else 1f
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                errorMessage = error.errorCodeName
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!backdropUrl.isNullOrBlank()) {
            SafeAsyncImage(
                url = backdropUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        }
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    controllerShowTimeoutMs = 2500
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
            },
            modifier = Modifier.fillMaxSize(),
        )
        AnimatedVisibility(visible = buffering && errorMessage == null, enter = fadeIn(), exit = fadeOut()) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
        }
        errorMessage?.let { err ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "${t("Lecture indisponible")} ($err)",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onRetry,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Text(t("Réessayer"))
                }
            }
        }
    }
}

@Composable
private fun EmbedTrailerView(
    url: String,
    embedded: Boolean,
    retryToken: Int,
    backdropUrl: String?,
    onRetry: () -> Unit,
    onToggleAltMode: (() -> Unit)?,
) {
    val web = remember { arrayOfNulls<WebView>(1) }
    var loading by remember(url, retryToken) { mutableStateOf(true) }
    var failed by remember(url, retryToken) { mutableStateOf<String?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    DisposableEffect(url, retryToken) {
        onDispose {
            customCallback?.onCustomViewHidden()
            customFullscreenView = null
            web[0]?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            web[0] = null
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!backdropUrl.isNullOrBlank()) {
            SafeAsyncImage(
                url = backdropUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.40f)))
        }
        androidx.compose.runtime.key(url, retryToken) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        web[0] = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val target = request.url?.toString().orEmpty()
                                return target.startsWith("intent:") || target.startsWith("market:") || target.startsWith("vnd.")
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                loading = false
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) {
                                    loading = false
                                    failed = error.description?.toString()?.ifBlank { "Erreur réseau" }
                                }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                customFullscreenView = view
                                customCallback = callback
                            }

                            override fun onHideCustomView() {
                                customFullscreenView = null
                                customCallback = null
                            }
                        }
                        if (embedded) {
                            loadDataWithBaseURL(
                                TrailerUrls.embedBase(url),
                                TrailerUrls.embedDocument(url),
                                "text/html",
                                "utf-8",
                                null,
                            )
                        } else {
                            loadUrl(url)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        customFullscreenView?.let { customView ->
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (customView.parent as? ViewGroup)?.removeView(customView)
                        addView(
                            customView,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        AnimatedVisibility(visible = loading && failed == null, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        failed?.let { msg ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "${t("Lecture impossible")} : $msg",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = onRetry) {
                        Text(t("Réessayer"))
                    }
                    onToggleAltMode?.let { toggle ->
                        TextButton(onClick = toggle) {
                            Text(t("Mode alternatif"), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
