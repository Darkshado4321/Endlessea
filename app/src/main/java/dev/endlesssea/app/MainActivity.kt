package dev.endlesssea.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale as androidxScale
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.navigation.EsBottomBar
import dev.endlesssea.app.navigation.EsNavGraph
import dev.endlesssea.app.navigation.Screen
import dev.endlesssea.app.ui.theme.EndlessSeaTheme
import dev.endlesssea.app.update.AppUpdateInfo
import dev.endlesssea.app.update.AppUpdateInstaller
import dev.endlesssea.app.update.UpdateChecker
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val captchaLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        CaptchaCoordinator.onResult(
            result.resultCode == dev.endlesssea.extensions.api.captcha.CaptchaContract.RESULT_SOLVED,
        )
    }

    private val pendingExternalIntent = MutableStateFlow<Intent?>(null)

    @Inject lateinit var prefs: AppPrefs
    @Inject lateinit var themeDataStore: dev.endlesssea.app.ui.theme.ThemeDataStore
    @Inject lateinit var themeManager: dev.endlesssea.app.ui.theme.ThemeManager
    @Inject lateinit var trackerRepository: dev.endlesssea.app.tracking.TrackerRepository
    @Inject lateinit var updateChecker: UpdateChecker
    @Inject lateinit var backupCoordinator: dev.endlesssea.app.data.AppBackupCoordinator
    private val lockOpen = MutableStateFlow(false)
    private var firstRunApplying = false

    override fun onStop() {
        if (!isChangingConfigurations) lockOpen.value = false
        super.onStop()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // §captcha : tant que cette activite est ouverte, l'utilisateur
        // attend un resultat a l'ecran ; les taches de fond, elles, ne
        // doivent jamais voler le premier plan.
        CaptchaCoordinator.userInitiatedProvider = { true }
        CaptchaCoordinator.attach { challengeIntent ->
            challengeIntent.setClass(
                this,
                dev.endlesssea.extensions.loader.captcha.CaptchaActivity::class.java,
            )
            captchaLauncher.launch(challengeIntent)
        }
        pendingExternalIntent.value = intent
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            backupCoordinator.backupIfDue()
        }
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val themeConfig by themeManager.themeConfig.collectAsState()
            val themeMode = themeConfig.themeMode
            androidx.compose.runtime.LaunchedEffect(themeMode) {
                themeManager.applySystemNightMode(themeMode)
            }
            val effectiveAccentArgb = themeConfig.effectiveAccentArgb()
            val barTabs by prefs.barTabs.collectAsState()
            val tabOrder by prefs.tabOrder.collectAsState()
            val barMargin by prefs.barMargin.collectAsState()
            val autoCheckUpdate by prefs.updateAutoCheck.collectAsState()
            val glassOverlay by prefs.glassOverlay.collectAsState()
            val glassScrim by prefs.glassScrim.collectAsState()
            val cardStyle by prefs.cardStyle.collectAsState()

            // Réglages « verre »/cartes → composants globaux (sans ré-injection)
            val preferredAudioLang by prefs.preferredAudioLang.collectAsState()
            val glassVariant by prefs.glassVariant.collectAsState()
            val liquidGlass by prefs.liquidGlass.collectAsState()
            val bloom by prefs.bloom.collectAsState()
            val grain by prefs.grain.collectAsState()
            val immersiveMode by prefs.immersiveMode.collectAsState()
            androidx.compose.runtime.DisposableEffect(immersiveMode) {
                applyImmersiveChrome(immersiveMode)
                onDispose { }
            }
            // §interface : réglages de la page « Interface »
            val glowMult by prefs.glowMultiplier.collectAsState()
            val radiusMult by prefs.radiusMultiplier.collectAsState()
            val blurMult by prefs.blurMultiplier.collectAsState()
            val cardRoundness by prefs.cardRoundness.collectAsState()
            val cardAnim by prefs.cardAnimation.collectAsState()
            val carouselStyle by prefs.carouselStyle.collectAsState()
            val historyCardStyle by prefs.historyCardStyle.collectAsState()
            val animationsOn by prefs.enableAnimation.collectAsState()
            val translucentNav by prefs.translucentNav.collectAsState()
            val borderStrength by prefs.borderStrength.collectAsState()
            val glassEnabled by prefs.glassEnabled.collectAsState()
            val cardScale by prefs.cardScale.collectAsState()
            val posterShape by prefs.posterShape.collectAsState()
            val seasonPosterShape by prefs.seasonPosterShape.collectAsState()
            val localPosterShape by prefs.localPosterShape.collectAsState()
            val showNsfw by prefs.showNsfw.collectAsState()
            val hiddenSources by prefs.hiddenSources.collectAsState()
            val hideNsfwCatalog by prefs.hideNsfwCatalog.collectAsState()
            val captchaAutoOpen by prefs.captchaAutoOpen.collectAsState()
            val captchaMutedHosts by prefs.captchaMutedHosts.collectAsState()
            val playConfirm by prefs.playConfirm.collectAsState()
            val cardGap by prefs.cardGap.collectAsState()
            val logoScale by prefs.logoScale.collectAsState()
            val accentGlassLink by prefs.accentLinkedToGlass.collectAsState()
            val interfaceStyle by prefs.interfaceStyle.collectAsState()
            val showRowSourceIcons by prefs.showRowSourceIcons.collectAsState()
            val autoTranslate by prefs.autoTranslate.collectAsState()
            val cardSpecJson by prefs.cardSpecJson.collectAsState()
            androidx.compose.runtime.LaunchedEffect(
                glassOverlay, glassScrim, cardStyle, preferredAudioLang, posterShape, seasonPosterShape, localPosterShape, playConfirm, showNsfw, hiddenSources, hideNsfwCatalog,
                captchaAutoOpen, captchaMutedHosts,
                glassVariant, liquidGlass, accentGlassLink, effectiveAccentArgb, bloom,
                glowMult, radiusMult, blurMult, cardRoundness, cardAnim,
                carouselStyle, historyCardStyle, animationsOn, borderStrength,
                glassEnabled, cardScale, cardGap, logoScale, interfaceStyle,
                showRowSourceIcons, autoTranslate, cardSpecJson,
            ) {
                val tint: Long? = if (accentGlassLink) effectiveAccentArgb else null
                dev.endlesssea.app.ui.components.UiTuning.update(
                    glassOverlay, glassScrim, cardStyle,
                    tintArgb = tint, liquid = liquidGlass,
                )
                dev.endlesssea.app.ui.components.UiTuning.updateInterfaceStyle(interfaceStyle)
                dev.endlesssea.app.ui.components.UiTuning.updateBloom(bloom)
                dev.endlesssea.app.ui.components.UiTuning.updateStyles(
                    glow = glowMult, radius = radiusMult, blur = blurMult,
                    roundness = cardRoundness, cardAnimation = cardAnim,
                    carouselStyle = carouselStyle, historyCardStyle = historyCardStyle,
                )
                dev.endlesssea.app.ui.components.UiTuning.updateAnimations(animationsOn)
                dev.endlesssea.app.ui.components.UiTuning.updateBorders(borderStrength)
                dev.endlesssea.app.ui.components.UiTuning.updateLayout(glassEnabled, cardScale, cardGap, logoScale)
                dev.endlesssea.app.ui.components.UiTuning.updatePosterShape(posterShape, seasonPosterShape, localPosterShape)
                dev.endlesssea.app.ui.components.UiTuning.updateShowRowSourceIcons(showRowSourceIcons)
                dev.endlesssea.app.ui.components.UiTuning.updateAutoTranslate(autoTranslate)
                dev.endlesssea.app.ui.components.UiTuning.updateCardSpecJson(cardSpecJson)
                dev.endlesssea.extensions.loader.AppEnv.showNsfw = showNsfw
                dev.endlesssea.extensions.loader.AppEnv.hiddenCatalogSources = hiddenSources
                dev.endlesssea.extensions.loader.AppEnv.hideNsfwCatalog = hideNsfwCatalog
                CaptchaCoordinator.autoOpenEnabled = captchaAutoOpen
                CaptchaCoordinator.mutedSources = captchaMutedHosts
                dev.endlesssea.app.ui.player.PlayConfirm.enabled = playConfirm
                dev.endlesssea.extensions.loader.AppEnv.preferredAudioLang =
                    dev.endlesssea.app.ui.details.AudioLanguageChoices.forExtensions(preferredAudioLang)
            }
            val pendingUpdate = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<AppUpdateInfo?>(null)
            }
            /** Dernière MAJ tentée — survit à la fermeture de la boîte §5 (bouton Réessayer). */
            val lastUpdateAttempt = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<AppUpdateInfo?>(null)
            }
            val context = androidx.compose.ui.platform.LocalContext.current

            // Vérification automatique à l'ouverture (« mise à jour auto »)
            androidx.compose.runtime.LaunchedEffect(autoCheckUpdate) {
                if (autoCheckUpdate && pendingUpdate.value == null) {
                    updateChecker.latest()?.let { latest ->
                        if (updateChecker.isNewer(latest.tag)) pendingUpdate.value = latest
                    }
                }
            }

            EndlessSeaTheme(
                themeConfig = themeConfig,
                animationsEnabled = animationsOn,
            ) {
                val appLogo by prefs.appLogo.collectAsState()
                val logoTint by prefs.logoTint.collectAsState()
                val storageRoot by prefs.storageRoot.collectAsState()
                val storagePromptDismissed by prefs.storagePromptDismissed.collectAsState()
                val storagePicker = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
                ) { uri ->
                    uri?.let { picked ->
                        context.contentResolver.takePersistableUriPermission(
                            picked,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                        )
                        prefs.setStorageRoot(picked.toString())
                    }
                    prefs.setStoragePromptDismissed(true)
                }
                val uiLanguage by prefs.uiLanguage.collectAsState()
                val firstRunDone by prefs.firstRunDone.collectAsState()
                androidx.compose.runtime.LaunchedEffect(uiLanguage) {
                    dev.endlesssea.app.i18n.AppText.setLanguage(
                        uiLanguage.ifBlank { dev.endlesssea.app.i18n.AppLanguage.suggested() },
                    )
                }
                if (!firstRunDone) {
                    dev.endlesssea.app.i18n.FirstRunScreen(
                        language = uiLanguage.ifBlank { dev.endlesssea.app.i18n.AppLanguage.suggested() },
                        storageChosen = !storageRoot.isNullOrBlank(),
                        onLanguage = { prefs.setUiLanguage(it) },
                        onPickFolder = { storagePicker.launch(null) },
                        onEnter = { answers ->
                            if (firstRunApplying) return@FirstRunScreen
                            firstRunApplying = true
                            lifecycleScope.launch {
                                try {
                                prefs.setUiLanguage(answers.language.ifBlank { dev.endlesssea.app.i18n.AppLanguage.suggested() })
                                themeManager.setThemeMode(answers.themeMode)
                                prefs.setPreferredAudioLang(answers.audio)
                                prefs.setWifiOnly(answers.wifiOnly)
                                prefs.setRecordHistory(answers.recordHistory)
                                prefs.setBatteryOptimization(answers.batteryOptimization)
                                if (answers.code.length >= 4) prefs.setAppLockCode(answers.code)
                                lockOpen.value = true
                                prefs.setFirstRunDone(true)
                                } finally {
                                    if (!prefs.firstRunDone.value) firstRunApplying = false
                                }
                            }
                        },
                    )
                    return@EndlessSeaTheme
                }
                val lockHash by prefs.appLockHash.collectAsState()
                val unlocked by lockOpen.collectAsState()
                if (lockHash.isNotEmpty() && !unlocked) {
                    dev.endlesssea.app.ui.lock.AppLockScreen { code ->
                        val ok = prefs.matchesAppLock(code)
                        if (ok) lockOpen.value = true
                        ok
                    }
                    return@EndlessSeaTheme
                }
                if (storageRoot.isNullOrBlank() && !storagePromptDismissed) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { prefs.setStoragePromptDismissed(true) },
                        title = { Text(dev.endlesssea.app.i18n.t("Où enregistrer les vidéos ?")) },
                        text = {
                            Text(
                                "Choisis un dossier maintenant. Sinon les téléchargements partent dans Movies/EndlessSea " +
                                    "et peuvent disparaître de la bibliothèque hors ligne. Tu pourras changer ce dossier dans les paramètres.",
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.Button(onClick = { storagePicker.launch(null) }) {
                                Text(dev.endlesssea.app.i18n.t("Choisir un dossier"))
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { prefs.setStoragePromptDismissed(true) }) {
                                Text(dev.endlesssea.app.i18n.t("Plus tard"))
                            }
                        },
                    )
                }
                // Boîte « nouvelle version »
                pendingUpdate.value?.let { update ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { pendingUpdate.value = null },
                        confirmButton = {
                            // §5 : tout se passe dans l'app (dialogue de progression)
                            androidx.compose.material3.Button(onClick = {
                                lastUpdateAttempt.value = update
                                lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    updateChecker.downloadUpdate(context, update)
                                }
                                pendingUpdate.value = null
                            }) { Text("Télécharger ici") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { pendingUpdate.value = null }) {
                                Text("Plus tard")
                            }
                        },
                        title = { Text("Mise à jour ${update.tag} disponible") },
                        modifier = androidx.compose.ui.Modifier.glass(cornerRadius = 28.dp),
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        text = {
                            androidx.compose.foundation.layout.Column(
                                androidx.compose.ui.Modifier
                                    .heightIn(max = 420.dp)
                                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                            ) {
                                Text(update.notes.ifBlank { "Nouvelle version publiée sur GitHub Releases." })
                            }
                        },
                    )
                }

                dev.endlesssea.app.update.UpdateProgressDialog(
                    onRetry = (pendingUpdate.value ?: lastUpdateAttempt.value)?.let { update ->
                        {
                            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                updateChecker.downloadUpdate(context, update)
                            }
                        }
                    },
                )

                val nav = rememberNavController()
                val startTab = androidx.compose.runtime.saveable.rememberSaveable {
                    prefs.startTab.value.takeIf { it.isNotBlank() } ?: "home"
                }
                val incomingIntent by pendingExternalIntent.collectAsState()
                androidx.compose.runtime.LaunchedEffect(incomingIntent) {
                    val incoming = incomingIntent ?: return@LaunchedEffect
                    pendingExternalIntent.value = null

                    val videoUri = externalVideoUri(incoming)
                    val mimeType = videoUri?.let { incoming.type ?: contentResolver.getType(it) }
                    if (videoUri != null && mimeType != null && mimeType.startsWith("video/")) {
                        openExternalVideo(videoUri, mimeType)
                        return@LaunchedEffect
                    }

                    val deepLink = incoming.data
                    if (incoming.action == Intent.ACTION_VIEW &&
                        deepLink?.scheme == "endlesssea" && deepLink.host == "auth"
                    ) {
                        val parsed = dev.endlesssea.app.tracking.TrackerOAuthCoordinator.parseCallbackUri(deepLink.toString())
                        if (parsed != null) {
                            val res = trackerRepository.completeOAuthCallback(parsed)
                            res.onSuccess { (service, user) ->
                                val msg = "$service connecté en tant que $user."
                                dev.endlesssea.app.tracking.TrackerOAuthCoordinator.publishResult(service, msg, isError = false)
                                android.widget.Toast.makeText(this@MainActivity, msg, android.widget.Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                val msg = err.message ?: "Connexion OAuth impossible"
                                dev.endlesssea.app.tracking.TrackerOAuthCoordinator.publishResult(parsed.service, msg, isError = true)
                                android.widget.Toast.makeText(this@MainActivity, msg, android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                        return@LaunchedEffect
                    }
                    if (incoming.action == Intent.ACTION_VIEW &&
                        deepLink?.scheme == "endlesssea" && deepLink.host == "media"
                    ) {
                        val encoded = deepLink.encodedPath?.removePrefix("/")?.takeIf { it.isNotBlank() }
                        val raw = if (encoded != null) "endlesssea://media/$encoded" else deepLink.toString()
                        dev.endlesssea.app.ui.details.mediaIdFromDeepLink(raw)?.let { mediaId ->
                            val activeBranch = dev.endlesssea.app.navigation.NavigationBranches
                                .tabForDestination(nav.currentDestination?.route) ?: startTab
                            nav.navigate("$activeBranch/details/${Uri.encode(mediaId)}") { launchSingleTop = true }
                        }
                    }
                }
                val backStack by nav.currentBackStackEntryAsState()
                val route = backStack?.destination?.route
                var exitArmed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                androidx.compose.runtime.LaunchedEffect(route) { exitArmed = false }
                val atRoot = dev.endlesssea.app.navigation.NavigationBranches.isRootDestination(route)
                androidx.activity.compose.BackHandler(enabled = atRoot) {
                    if (exitArmed) finish() else {
                        exitArmed = true
                        android.widget.Toast.makeText(this@MainActivity, "Appuyez encore pour quitter", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                androidx.compose.runtime.LaunchedEffect(exitArmed) {
                    if (exitArmed) {
                        kotlinx.coroutines.delay(2_000)
                        exitArmed = false
                    }
                }
                val pendingPlay by dev.endlesssea.app.ui.player.PlayConfirm.pending.collectAsState()
                pendingPlay?.let { pending ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { dev.endlesssea.app.ui.player.PlayConfirm.dismiss() },
                        title = { androidx.compose.material3.Text("Lire ?") },
                        text = { androidx.compose.material3.Text("Lancer « ${pending.title} » ?") },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = { dev.endlesssea.app.ui.player.PlayConfirm.confirm() }) {
                                androidx.compose.material3.Text("Lire")
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { dev.endlesssea.app.ui.player.PlayConfirm.dismiss() }) {
                                androidx.compose.material3.Text("Annuler")
                            }
                        },
                    )
                }
                val amoled = themeMode == AppPrefs.THEME_AMOLED
                val darkBg = amoled || themeMode == AppPrefs.THEME_DARK ||
                    (themeMode == AppPrefs.THEME_SYSTEM &&
                        isSystemInDarkTheme())
                val showLiquid = liquidGlass > 0 && interfaceStyle == "endless_sea"
                val activeBranch = dev.endlesssea.app.navigation.NavigationBranches.tabForDestination(route) ?: startTab
                val title = (dev.endlesssea.app.navigation.allTabScreens + Screen.Extensions)
                    .firstOrNull { activeBranch == it.route }
                    ?.label
                    ?: "Endless Sea"

                // ---- Fond d'écran personnalisé (image choisie dans Réglages), assombri pour la lisibilité
                // §verre-dynamique : l'image choisie reste prioritaire ; a
                // defaut, et seulement si l'utilisateur l'a demande, on prend
                // la banniere du dernier titre consulte (ordre de Dartotsu).
                val bgImageChosen by prefs.bgImageUri.collectAsState()
                val followBanner by prefs.glassBgFollowBanner.collectAsState()
                val currentBanner by dev.endlesssea.app.ui.components.GlassBackgroundSource.currentBanner.collectAsState()
                val bgImage = dev.endlesssea.app.ui.components.GlassBackgroundSource.resolve(
                    custom = bgImageChosen,
                    followBanner = followBanner,
                    banner = currentBanner,
                )
                val bgDim by prefs.bgDim.collectAsState()
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    if (showLiquid && bgImage == null) {
                        dev.endlesssea.app.ui.components.LiquidBackground(Modifier.fillMaxSize())
                    }
                    // §theme : texture « film grain » par-dessus tout
                    if (grain) {
                        dev.endlesssea.app.ui.components.GrainOverlay()
                    }
                    val bgBlur by prefs.bgBlur.collectAsState()
                    bgImage?.let { uri ->
                        coil.compose.AsyncImage(
                            model = uri,
                            contentDescription = null,
                            // §fond-flou : flou réglable sur l'image d'arrière-plan
                            modifier = Modifier.fillMaxSize()
                                .then(
                                    if (bgBlur > 0) {
                                        dev.endlesssea.app.ui.components.blurModifier(bgBlur.dp)
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                        androidx.compose.foundation.layout.Box(
                            Modifier.fillMaxSize()
                                .background(Color.Black.copy(alpha = (bgDim / 100f * 0.92f))),
                        )
                    }
                androidx.compose.runtime.SideEffect {
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    window.statusBarColor = android.graphics.Color.TRANSPARENT
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        window.isNavigationBarContrastEnforced = false
                    }
                    val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !darkBg && bgImage == null
                    controller.isAppearanceLightNavigationBars = !darkBg && bgImage == null
                }
                val blockCapture by prefs.blockCapture.collectAsState()
                androidx.compose.runtime.SideEffect {
                    if (blockCapture) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                    containerColor = if (bgImage != null || showLiquid) Color.Transparent
                    else if (amoled) Color.Black else MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    topBar = {
                        // §barre-haut : PLUS DE BARRE DU TOUT. Les deux boutons
                        // (menu logo + recherche) flottent au-dessus du contenu,
                        // sans conteneur ni voile translucide.
                    },
                    bottomBar = {},
                ) { padding ->
                    val immersive = dev.endlesssea.app.navigation.NavigationBranches.isImmersiveDestination(route)

                    val hideBar by prefs.hideFloatingBar.collectAsState()
                    val labelMode by prefs.navLabelMode.collectAsState()
                    val barScale by prefs.barScale.collectAsState()
                    val barLift by prefs.barLift.collectAsState()
                    val barWide by prefs.barWide.collectAsState()
                    val floatingBar by prefs.floatingBar.collectAsState()
                    // §reglages-plein-ecran : pas de barre dans les reglages.
                    val barless = dev.endlesssea.app.navigation.NavigationBranches
                        .isBarlessDestination(route)
                    val showFloatingBar = !immersive && !hideBar && !barless
                    val underBar = if (floatingBar) Color.Transparent
                    else if (amoled) Color.Black
                    else MaterialTheme.colorScheme.surfaceContainer
                    androidx.compose.runtime.SideEffect {
                        window.navigationBarColor = if (floatingBar) android.graphics.Color.TRANSPARENT else underBar.toArgb()
                        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
                    }
                    BoxWithConstraints(
                        Modifier
                            .fillMaxSize()
                            .background(
                                if (bgImage != null || showLiquid) Color.Transparent
                                else if (amoled) Color.Black
                                else MaterialTheme.colorScheme.background,
                            ),
                    ) {
                        val useRail = showFloatingBar && maxWidth >= 600.dp
                        val labelMode by prefs.navLabelMode.collectAsState()
                        val navBarStyle by prefs.navBarStyle.collectAsState()
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                            dev.endlesssea.app.ui.components.LocalSectionMenu provides dev.endlesssea.app.ui.components.SectionMenuActions(
                                settings = { nav.navigate("$activeBranch/settings") },
                                extensions = { nav.navigate("$activeBranch/extensions") },
                                trackers = { nav.navigate("$activeBranch/trackers") },
                                calendar = { nav.navigate("$activeBranch/agenda/programme") },
                                history = { nav.navigate("$activeBranch/history") },
                                statistics = { nav.navigate("$activeBranch/statistics") },
                                suggestions = { nav.navigate("$activeBranch/forYou") },
                                logo = dev.endlesssea.app.branding.AppLogos.resolve(appLogo).drawable,
                                logoTint = logoTint,
                                glassOn = glassEnabled,
                                toggleGlass = { prefs.setGlassEnabled(!glassEnabled) },
                            ),
                        ) {
                            Row(Modifier.fillMaxSize()) {
                                if (useRail) {
                                    dev.endlesssea.app.navigation.EsNavigationRail(
                                        nav = nav,
                                        currentRoute = route,
                                        tabs = barTabs,
                                        order = tabOrder,
                                        labelMode = labelMode,
                                        translucent = translucentNav,
                                    )
                                }
                                EsNavGraphContainer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(padding)
                                        .then(if (!immersive && !immersiveMode) Modifier.statusBarsPadding() else Modifier)
                                        .then(if (showFloatingBar && !floatingBar && !useRail) Modifier.padding(bottom = 56.dp) else Modifier),
                                    nav = nav,
                                    startRoute = startTab,
                                )
                            }
                        }
                        if (showFloatingBar && !useRail) {
                            EsBottomBar(
                                nav, currentRoute = route,
                                tabs = barTabs,
                                order = tabOrder, marginDp = barMargin,
                                translucent = translucentNav && floatingBar,
                                style = navBarStyle,
                                labelMode = labelMode,
                                barScale = barScale,
                                barLift = barLift,
                                barWide = barWide || !floatingBar,
                                floating = floatingBar,
                                plate = underBar,
                                modifier = Modifier.align(Alignment.BottomCenter).then(
                                    if (immersiveMode) Modifier else Modifier.navigationBarsPadding(),
                                ),
                            )
                        }
                        val floatingDebugOverlay by prefs.floatingDebugOverlay.collectAsState()
                        if (floatingDebugOverlay) {
                            dev.endlesssea.app.ui.diagnostics.FloatingDebugOverlay(
                                onOpenDiagnostics = { nav.navigate("$activeBranch/diagnostics") },
                                onClose = { prefs.setFloatingDebugOverlay(false) },
                                modifier = Modifier.align(Alignment.TopEnd),
                            )
                        }
                    }
                }
                }
            }
        }
    }
    override fun onResume() {
        super.onResume()
        if (::prefs.isInitialized) applyImmersiveChrome(prefs.immersiveMode.value)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::prefs.isInitialized) applyImmersiveChrome(prefs.immersiveMode.value)
    }

    private fun applyImmersiveChrome(enabled: Boolean) {
        runCatching { applyImmersiveChromeUnsafe(enabled) }
    }

    private fun applyImmersiveChromeUnsafe(enabled: Boolean) {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (enabled) {
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
            }
        } else if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (enabled) {
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
            }
        }
        if (enabled) {
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
            if (!enabled) insets else {
                androidx.core.view.WindowInsetsCompat.Builder(insets)
                    .setInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars(), androidx.core.graphics.Insets.NONE)
                    .setInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars(), androidx.core.graphics.Insets.NONE)
                    .build()
            }
        }
        androidx.core.view.ViewCompat.requestApplyInsets(window.decorView)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingExternalIntent.value = intent
    }

    override fun onDestroy() {
        if (isFinishing) {
            CaptchaCoordinator.userInitiatedProvider = { false }
            CaptchaCoordinator.detach()
        }
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun externalVideoUri(intent: Intent): Uri? = when (intent.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> (intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        else -> null
    }

    private fun openExternalVideo(uri: Uri, mimeType: String) {
        val displayName = runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Vidéo externe"
        val link = dev.endlesssea.extensions.api.model.VideoLink(
            url = uri.toString(),
            streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
            quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN,
            server = "Fichier externe",
        )
        dev.endlesssea.app.ui.player.PlayerLaunchStore.set(
            title = displayName,
            mediaId = null,
            episodeId = uri.toString(),
            links = listOf(link),
            startIndex = 0,
        )
        val playerIntent = Intent(this, dev.endlesssea.app.ui.player.PlayerActivity::class.java).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(displayName, uri)
        }
        dev.endlesssea.app.ui.player.PlayConfirm.request(displayName) { startActivity(playerIntent) }
    }
}

@androidx.compose.runtime.Composable
private fun EsNavGraphContainer(
    modifier: Modifier,
    nav: androidx.navigation.NavHostController,
    startRoute: String = "home",
) {
    androidx.compose.foundation.layout.Box(modifier) { EsNavGraph(nav, startRoute) }
}
