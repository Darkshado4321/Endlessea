package dev.endlesssea.app.ui.tracking

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.MalService
import dev.endlesssea.app.tracking.ShikimoriService
import dev.endlesssea.app.tracking.TrackerOAuthCoordinator
import dev.endlesssea.app.tracking.TrackerTokenParser
import dev.endlesssea.app.tracking.TraktService
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import java.net.URLEncoder

@Composable
internal fun SimklConnectForm(
    savedClientId: String,
    code: String?,
    url: String?,
    busy: Boolean,
    onStart: (String) -> Unit,
) {
    var clientId by remember(savedClientId) { mutableStateOf(savedClientId) }
    val context = LocalContext.current
    LaunchedEffect(url) {
        val link = url ?: return@LaunchedEffect
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            label = { Text(t("Client ID Simkl (public)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("simkl_client_id_input"),
        )
        Text(
            t("Application AUTH V2 sur simkl.com/settings/developer. Aucun secret requis."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!code.isNullOrBlank()) {
            val copiedCodeMsg = t("Code Simkl copié")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${t("Code à confirmer")} : $code",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { copyText(context, code, copiedCodeMsg) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = t("Copier le code"))
                }
            }
        }
        Button(
            onClick = { onStart(clientId) },
            enabled = !busy && clientId.isNotBlank(),
            modifier = Modifier.testTag("simkl_pin_button"),
        ) {
            if (busy) {
                EsLoadingIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (busy) t("En attente d'autorisation…") else t("Connecter par code PIN"))
        }
    }
}

@Composable
internal fun KitsuPasswordConnect(
    busy: Boolean,
    onLogin: (username: String, password: String) -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            t("Connectez-vous directement avec votre e-mail ou pseudo Kitsu (aucune clé API à créer)."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text(t("E-mail ou pseudo Kitsu")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("kitsu_username_input"),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(t("Mot de passe")) },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = t("Afficher le mot de passe"),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("kitsu_password_input"),
        )
        Button(
            onClick = { onLogin(username.trim(), password) },
            enabled = !busy && username.isNotBlank() && password.isNotBlank(),
            modifier = Modifier.testTag("kitsu_login_button"),
        ) {
            if (busy) {
                EsLoadingIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (busy) t("Connexion…") else t("Se connecter à Kitsu"))
        }
    }
}

@Composable
internal fun AniListBrowserConnect(
    savedClientId: String,
    busy: Boolean,
    onPrepareExternal: (clientId: String, redirectUri: String) -> Unit = { _, _ -> },
    onToken: (String, String) -> Unit,
) {
    var clientId by remember(savedClientId) { mutableStateOf(savedClientId) }
    val appRedirect = TrackerOAuthCoordinator.redirectUriFor("ANILIST")
    var redirectUri by remember { mutableStateOf(appRedirect) }
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val effectiveRedirect = redirectUri.trim().ifBlank { "https://anilist.co/api/v2/oauth/pin" }
    val authUrl = remember(clientId, effectiveRedirect) {
        val redirect = URLEncoder.encode(effectiveRedirect, "UTF-8")
        "https://anilist.co/api/v2/oauth/authorize?client_id=" + URLEncoder.encode(clientId.trim(), "UTF-8") +
            "&response_type=token&redirect_uri=" + redirect
    }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CopyRedirectUriRow(appRedirect)
        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            label = { Text(t("Client ID AniList")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("anilist_client_id_input"),
        )
        OutlinedTextField(
            value = redirectUri,
            onValueChange = { redirectUri = it },
            label = { Text(t("Redirect URI (endlesssea://auth/anilist ou PIN)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { open = true },
                enabled = !busy && clientId.isNotBlank(),
                modifier = Modifier.weight(1f).testTag("anilist_oauth_button"),
            ) {
                Text(t("Connexion intégrée"))
            }
            OutlinedButton(
                onClick = {
                    onPrepareExternal(clientId.trim(), effectiveRedirect)
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                enabled = !busy && clientId.isNotBlank(),
                modifier = Modifier.weight(1f).testTag("anilist_external_browser_button"),
            ) {
                Text(t("Navigateur externe"))
            }
        }
    }
    if (open) {
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().height(540.dp)) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Connexion AniList"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        TextButton(onClick = {
                            onPrepareExternal(clientId.trim(), effectiveRedirect)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }) { Text(t("Navigateur")) }
                        TextButton(onClick = { open = false }) { Text(t("Fermer")) }
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = object : WebViewClient() {
                                    private fun tryExtract(rawUrl: String): Boolean {
                                        val token = TrackerTokenParser.extractAccessToken(rawUrl)
                                            ?.takeIf { rawUrl.contains("access_token=", true) && it.length >= 20 }
                                            ?: return false
                                        open = false
                                        onToken(clientId.trim(), token)
                                        return true
                                    }

                                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                        tryExtract(url)
                                    }

                                    override fun onPageFinished(view: WebView, url: String) {
                                        if (tryExtract(url)) return
                                        if (!url.contains("oauth/pin") && !url.contains("access_token=")) return
                                        view.evaluateJavascript(
                                            "(function(){var el=document.querySelector('input,code,pre,textarea');var value=el?(el.value||el.textContent||''):'';if(value.length>30)return value.trim();var text=document.body?document.body.innerText:'';var match=text.match(/[A-Za-z0-9_\\-\\.]{40,}/);return match?match[0]:'';})()",
                                        ) { raw ->
                                            val token = raw?.trim()?.trim('"').orEmpty()
                                            if (token.length >= 30 && !token.contains(' ')) {
                                                open = false
                                                onToken(clientId.trim(), token)
                                            }
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        return tryExtract(request.url?.toString().orEmpty())
                                    }
                                }
                                loadUrl(authUrl)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MalPkceBrowserConnect(
    savedClientId: String,
    busy: Boolean,
    onPrepareExternal: (clientId: String, verifier: String, redirectUri: String) -> Unit = { _, _, _ -> },
    onCode: (clientId: String, code: String, verifier: String, redirectUri: String?) -> Unit,
) {
    var clientId by remember(savedClientId) { mutableStateOf(savedClientId) }
    val defaultRedirect = TrackerOAuthCoordinator.redirectUriFor("MAL")
    var redirectUri by remember { mutableStateOf(defaultRedirect) }
    var verifier by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CopyRedirectUriRow(defaultRedirect)
        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            label = { Text(t("Client ID MyAnimeList")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("mal_client_id_input"),
        )
        OutlinedTextField(
            value = redirectUri,
            onValueChange = { redirectUri = it },
            label = { Text(t("Redirect URI (endlesssea://auth/mal)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    verifier = MalService.generatePkceVerifier()
                    open = true
                },
                enabled = !busy && clientId.isNotBlank(),
                modifier = Modifier.weight(1f).testTag("mal_pkce_oauth_button"),
            ) {
                Text(t("Connexion intégrée"))
            }
            OutlinedButton(
                onClick = {
                    val v = MalService.generatePkceVerifier()
                    verifier = v
                    val chosen = redirectUri.trim().ifBlank { defaultRedirect }
                    onPrepareExternal(clientId.trim(), v, chosen)
                    val url = MalService.pkceAuthorizeUrl(clientId, v, chosen)
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                enabled = !busy && clientId.isNotBlank(),
                modifier = Modifier.weight(1f).testTag("mal_external_browser_button"),
            ) {
                Text(t("Navigateur externe"))
            }
        }
    }

    if (open && verifier.isNotBlank()) {
        val chosenRedirect = redirectUri.trim().takeIf { it.isNotBlank() }
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().height(540.dp)) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Connexion MyAnimeList"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        TextButton(onClick = {
                            onPrepareExternal(clientId.trim(), verifier, chosenRedirect ?: defaultRedirect)
                            val url = MalService.pkceAuthorizeUrl(clientId, verifier, chosenRedirect)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }) { Text(t("Navigateur")) }
                        TextButton(onClick = { open = false }) { Text(t("Fermer")) }
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = object : WebViewClient() {
                                    private fun tryCode(url: String): Boolean {
                                        val code = TrackerTokenParser.extractAuthCode(url) ?: return false
                                        open = false
                                        onCode(clientId.trim(), code, verifier, chosenRedirect)
                                        return true
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        return tryCode(request.url?.toString().orEmpty())
                                    }

                                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                        tryCode(url)
                                    }
                                }
                                loadUrl(MalService.pkceAuthorizeUrl(clientId, verifier, chosenRedirect))
                            }
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CodeFlowOAuthConnect(
    serviceId: String,
    title: String,
    savedClientId: String,
    busy: Boolean,
    authorizeUrlBuilder: (clientId: String, redirectUri: String) -> String,
    onPrepareExternal: (clientId: String, clientSecret: String, redirectUri: String) -> Unit,
    onCode: (clientId: String, clientSecret: String, code: String, redirectUri: String) -> Unit,
) {
    var clientId by remember(serviceId, savedClientId) { mutableStateOf(savedClientId) }
    var clientSecret by remember(serviceId) { mutableStateOf("") }
    val defaultRedirect = TrackerOAuthCoordinator.redirectUriFor(serviceId)
    var redirectUri by remember(serviceId) { mutableStateOf(defaultRedirect) }
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val effectiveRedirect = redirectUri.trim().ifBlank { defaultRedirect }

    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CopyRedirectUriRow(defaultRedirect)
        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            label = { Text("Client ID $title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("${serviceId.lowercase()}_client_id_input"),
        )
        OutlinedTextField(
            value = clientSecret,
            onValueChange = { clientSecret = it },
            label = { Text("Client Secret $title") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().testTag("${serviceId.lowercase()}_client_secret_input"),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { open = true },
                enabled = !busy && clientId.isNotBlank() && clientSecret.isNotBlank(),
                modifier = Modifier.weight(1f).testTag("${serviceId.lowercase()}_oauth_button"),
            ) {
                Text(t("Connexion intégrée"))
            }
            OutlinedButton(
                onClick = {
                    onPrepareExternal(clientId.trim(), clientSecret.trim(), effectiveRedirect)
                    val url = authorizeUrlBuilder(clientId, effectiveRedirect)
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                enabled = !busy && clientId.isNotBlank() && clientSecret.isNotBlank(),
                modifier = Modifier.weight(1f).testTag("${serviceId.lowercase()}_external_browser_button"),
            ) {
                Text(t("Navigateur externe"))
            }
        }
    }

    if (open) {
        val url = authorizeUrlBuilder(clientId, effectiveRedirect)
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().height(540.dp)) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${t("Connexion")} $title", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        TextButton(onClick = {
                            onPrepareExternal(clientId.trim(), clientSecret.trim(), effectiveRedirect)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }) { Text(t("Navigateur")) }
                        TextButton(onClick = { open = false }) { Text(t("Fermer")) }
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = object : WebViewClient() {
                                    private fun tryCode(targetUrl: String): Boolean {
                                        val code = TrackerTokenParser.extractAuthCode(targetUrl) ?: return false
                                        open = false
                                        onCode(clientId.trim(), clientSecret.trim(), code, effectiveRedirect)
                                        return true
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                        tryCode(request.url?.toString().orEmpty())

                                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                        tryCode(url)
                                    }
                                }
                                loadUrl(url)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CopyRedirectUriRow(redirectUri: String) {
    val context = LocalContext.current
    val copiedUriMsg = t("URI copiée")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${t("URI de redirection")} : $redirectUri",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { copyText(context, redirectUri, copiedUriMsg) }) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(t("Copier"))
        }
    }
}

private fun copyText(context: Context, text: String, toastMessage: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("endless_sea_oauth", text))
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}

/** Formulaire manuel / secours : accepte un jeton brut OU une URL complète contenant access_token=. */
@Composable
internal fun ConnectForm(
    serviceId: String,
    isTmdb: Boolean,
    savedClientId: String,
    busy: Boolean,
    onSubmit: (token: String, apiKey: String, clientId: String, refresh: String) -> Unit,
) {
    var token by remember(serviceId) { mutableStateOf("") }
    var apiKey by remember(serviceId) { mutableStateOf("") }
    var clientId by remember(serviceId, savedClientId) { mutableStateOf(savedClientId) }
    var refresh by remember(serviceId) { mutableStateOf("") }

    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (isTmdb) {
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text(t("Clé d'API TMDB (v3)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tmdb_api_key_input"),
                trailingIcon = {
                    PasteIconButton { pasted -> apiKey = pasted }
                },
            )
        } else {
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text(t("Jeton d'accès ou URL de redirection collée")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tracker_token_input"),
                trailingIcon = {
                    PasteIconButton { pasted -> token = pasted }
                },
            )
            if (serviceId in setOf("MAL", "SIMKL", "TRAKT")) {
                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text(t("Client ID")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = refresh,
                onValueChange = { refresh = it },
                label = { Text(t("Refresh token (facultatif)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(
            onClick = { onSubmit(token.trim(), apiKey.trim(), clientId.trim(), refresh.trim()) },
            enabled = !busy && (if (isTmdb) apiKey.isNotBlank() else token.isNotBlank()),
            modifier = Modifier.testTag("tracker_submit_button"),
        ) {
            if (busy) {
                EsLoadingIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (busy) t("Vérification…") else t("Enregistrer et vérifier"))
        }
    }
}

@Composable
private fun PasteIconButton(onPaste: (String) -> Unit) {
    val context = LocalContext.current
    IconButton(
        onClick = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
            if (!pasted.isNullOrBlank()) onPaste(pasted)
        },
    ) {
        Icon(Icons.Filled.ContentPaste, contentDescription = t("Coller"))
    }
}

internal fun shikimoriAuthorizeUrl(clientId: String, redirectUri: String): String =
    ShikimoriService.authorizeUrl(clientId, redirectUri)

internal fun traktAuthorizeUrl(clientId: String, redirectUri: String): String =
    TraktService.authorizeUrl(clientId, redirectUri)
