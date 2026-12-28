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
import androidx.compose.foundation.layout.padding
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    @Inject lateinit var uiConfigRepository: dev.endlesssea.app.ui.config.UiConfigRepository
    @Inject lateinit var profileRepository: dev.endlesssea.app.profiles.ProfileRepository
    private val lockOpen = MutableStateFlow(false)
    private var firstRunApplying = false
    // Tranche 15 F : délai de reverrouillage du profil actif enfin
    // appliqué (avant : reverrouillage immédiat systématique, réglage
    // fantôme). Premier lancement du processus : code toujours exigé.
    private var lastClosedMs: Long? = null
    private var unlockedThisProcess = false

    private fun activeProfilePrivacy(): dev.endlesssea.app.max13g.ProfilePrivacy? =
        if (::prefs.isInitialized) {
            dev.endlesssea.app.max13g.PrivacyGate.privacy(this, prefs.activeProfileId.value)
        } else {
            null
        }

    override fun onStop() {
        if (!isChangingConfigurations) {
            lastClosedMs = System.currentTimeMillis()
            val delay = activeProfilePrivacy()?.lockDelay
                ?: dev.endlesssea.app.max13g.LockDelay.IMMEDIATE
            if (delay == dev.endlesssea.app.max13g.LockDelay.IMMEDIATE) {
                lockOpen.value = false
            }
        }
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
            val themeConfig by themeManager.themeConfig.collectAsStateWithLifecycle()
            // §accent-par-profil : l'accent du profil actif, quand il en a
            // choisi un, devient l'accent global (contraste toujours
            // corrigé par le thème). Sans accent de profil, le thème
            // global historique s'applique inchangé ; un suivi de
            // couverture explicite garde la priorité (voir Theme.kt).
            val activeProfile by profileRepository.observeActiveProfile()
                .collectAsStateWithLifecycle(initialValue = null)
            val profileAccent = activeProfile?.accentColor
                ?.takeIf { it != 0L }
                ?.let { (it and 0x00FFFFFFL) or 0xFF000000L }
            val effectiveThemeConfig = if (profileAccent != null) {
                themeConfig.copy(
                    accentKey = dev.endlesssea.app.ui.theme.ThemeConfig.CUSTOM_ACCENT_KEY,
                    customAccentArgb = profileAccent,
                )
            } else {
                themeConfig
            }
            val themeMode = themeConfig.themeMode
            androidx.compose.runtime.LaunchedEffect(themeMode) {
                themeManager.applySystemNightMode(themeMode)
            }
            val effectiveAccentArgb = effectiveThemeConfig.effectiveAccentArgb()
            val barTabs by prefs.barTabs.collectAsStateWithLifecycle()
            val tabOrder by prefs.tabOrder.collectAsStateWithLifecycle()
            val barMargin by prefs.barMargin.collectAsStateWithLifecycle()
            val autoCheckUpdate by prefs.updateAutoCheck.collectAsStateWithLifecycle()
            val glassOverlay by prefs.glassOverlay.collectAsStateWithLifecycle()
            val glassScrim by prefs.glassScrim.collectAsStateWithLifecycle()
            val cardStyle by prefs.cardStyle.collectAsStateWithLifecycle()

            // Réglages « verre »/cartes → composants globaux (sans ré-injection)
            val preferredAudioLang by prefs.preferredAudioLang.collectAsStateWithLifecycle()
            val glassVariant by prefs.glassVariant.collectAsStateWithLifecycle()
            val liquidGlass by prefs.liquidGlass.collectAsStateWithLifecycle()
            val bloom by prefs.bloom.collectAsStateWithLifecycle()
            val grain by prefs.grain.collectAsStateWithLifecycle()
            val immersiveMode by prefs.immersiveMode.collectAsStateWithLifecycle()
            androidx.compose.runtime.DisposableEffect(immersiveMode) {
                applyImmersiveChrome(immersiveMode)
                onDispose { }
            }
            // §interface : réglages de la page « Interface »
            val glowMult by prefs.glowMultiplier.collectAsStateWithLifecycle()
            val radiusMult by prefs.radiusMultiplier.collectAsStateWithLifecycle()
            val blurMult by prefs.blurMultiplier.collectAsStateWithLifecycle()
            val cardRoundness by prefs.cardRoundness.collectAsStateWithLifecycle()
            val cardAnim by prefs.cardAnimation.collectAsStateWithLifecycle()
            val carouselStyle by prefs.carouselStyle.collectAsStateWithLifecycle()
            val historyCardStyle by prefs.historyCardStyle.collectAsStateWithLifecycle()
            val animationsOn by prefs.enableAnimation.collectAsStateWithLifecycle()
            val translucentNav by prefs.translucentNav.collectAsStateWithLifecycle()
            val borderStrength by prefs.borderStrength.collectAsStateWithLifecycle()
            val glassEnabled by prefs.glassEnabled.collectAsStateWithLifecycle()
            val cardScale by prefs.cardScale.collectAsStateWithLifecycle()
            val posterShape by prefs.posterShape.collectAsStateWithLifecycle()
            val seasonPosterShape by prefs.seasonPosterShape.collectAsStateWithLifecycle()
            val localPosterShape by prefs.localPosterShape.collectAsStateWithLifecycle()
            val showNsfw by prefs.showNsfw.collectAsStateWithLifecycle()
            val hiddenSources by prefs.hiddenSources.collectAsStateWithLifecycle()
            val hideNsfwCatalog by prefs.hideNsfwCatalog.collectAsStateWithLifecycle()
            val captchaAutoOpen by prefs.captchaAutoOpen.collectAsStateWithLifecycle()
            val captchaMutedHosts by prefs.captchaMutedHosts.collectAsStateWithLifecycle()
            val playConfirm by prefs.playConfirm.collectAsStateWithLifecycle()
            val cardGap by prefs.cardGap.collectAsStateWithLifecycle()
            val logoScale by prefs.logoScale.collectAsStateWithLifecycle()
            val spoilerLevel by prefs.spoilerLevel.collectAsStateWithLifecycle()
            val accentGlassLink by prefs.accentLinkedToGlass.collectAsStateWithLifecycle()
            val interfaceStyle by prefs.interfaceStyle.collectAsStateWithLifecycle()
            val showRowSourceIcons by prefs.showRowSourceIcons.collectAsStateWithLifecycle()
            val autoTranslate by prefs.autoTranslate.collectAsStateWithLifecycle()
            val cardSpecJson by prefs.cardSpecJson.collectAsStateWithLifecycle()
            // §es-020 tranche 2 : la config resolue est fournie via
            // LocalUiConfig et consommee par les surfaces ; les reglages
            // legacy restent refletes dans le document (mergeLegacy).
            val resolvedUiConfig by uiConfigRepository.resolved.collectAsStateWithLifecycle()
            // Tranche 2 : document d'interface par profil (null/"default" =
            // document global historique, aucun changement pour le profil
            // par defaut) + reflet legacy elargi (navbar/fond/onglets).
            val activeProfileId by prefs.activeProfileId.collectAsStateWithLifecycle()
            val navBarStyleForUi by prefs.navBarStyle.collectAsStateWithLifecycle()
            val bgImageUriForUi by prefs.bgImageUri.collectAsStateWithLifecycle()
            val tabOrderForUi by prefs.tabOrder.collectAsStateWithLifecycle()
            androidx.compose.runtime.LaunchedEffect(activeProfileId) {
                uiConfigRepository.setActiveProfile(activeProfileId)
            }
            androidx.compose.runtime.LaunchedEffect(
                interfaceStyle, cardStyle, carouselStyle, historyCardStyle,
                navBarStyleForUi, bgImageUriForUi, tabOrderForUi,
            ) {
                uiConfigRepository.refreshFromLegacy()
            }
            androidx.compose.runtime.LaunchedEffect(
                glassOverlay, glassScrim, cardStyle, preferredAudioLang, posterShape, seasonPosterShape, localPosterShape, playConfirm, showNsfw, hiddenSources, hideNsfwCatalog,
                captchaAutoOpen, captchaMutedHosts,
                themeMode, glassVariant, liquidGlass, accentGlassLink, effectiveAccentArgb, bloom,
                glowMult, radiusMult, blurMult, cardRoundness, cardAnim,
                carouselStyle, historyCardStyle, animationsOn, borderStrength,
                glassEnabled, cardScale, cardGap, logoScale, interfaceStyle,
                showRowSourceIcons, autoTranslate, cardSpecJson, spoilerLevel,
            ) {
                // §chantier-C : la variante de verre nommée teinte
                // réellement les surfaces ; « auto » garde l'accent lié.
                val tuningAmoled = themeMode == AppPrefs.THEME_AMOLED
                val tint: Long? = if (tuningAmoled) null else
                    dev.endlesssea.app.di.AppPrefPalettes.resolveGlassTint(glassVariant,
                        accentGlassLink, effectiveAccentArgb,
                    )
                dev.endlesssea.app.ui.components.UiTuning.update(
                    glassOverlay, glassScrim, cardStyle,
                    tintArgb = tint, liquid = if (tuningAmoled) 0 else liquidGlass,
                )
                dev.endlesssea.app.ui.components.UiTuning.updateInterfaceStyle(interfaceStyle)
                dev.endlesssea.app.ui.components.UiTuning.updateBloom(bloom && !tuningAmoled)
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
                dev.endlesssea.app.ui.components.UiTuning.updateSpoilerLevel(spoilerLevel)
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
                // §chantier-M : vérification automatique = appel public,
                // jamais en hors-ligne strict ni sans réseau (échec muet
                // et journal d'erreur à chaque ouverture, avant).
                if (autoCheckUpdate && pendingUpdate.value == null &&
                    dev.endlesssea.app.net.MobileData.availability(context)
                        .allowsAutomaticPublicCall
                ) {
                    updateChecker.latest()?.let { latest ->
                        if (updateChecker.isNewer(latest.tag)) pendingUpdate.value = latest
                    }
                }
            }

            EndlessSeaTheme(
                themeConfig = effectiveThemeConfig,
                animationsEnabled = animationsOn,
            ) {
              // ES-160/162 : facteur de forme (TV/tablette/pliable) +
              // anneau de focus D-pad global, hors lecteur (activité
              // séparée, non touchée).
              dev.endlesssea.app.navigation.EsFormFactorProvider {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.foundation.LocalIndication provides
                        dev.endlesssea.app.ui.focus.rememberEsFocusIndication(),
                ) {
                val appLogo by prefs.appLogo.collectAsStateWithLifecycle()
                val logoTint by prefs.logoTint.collectAsStateWithLifecycle()
                val storageRoot by prefs.storageRoot.collectAsStateWithLifecycle()
                val storagePromptDismissed by prefs.storagePromptDismissed.collectAsStateWithLifecycle()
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
                val uiLanguage by prefs.uiLanguage.collectAsStateWithLifecycle()
                val firstRunDone by prefs.firstRunDone.collectAsStateWithLifecycle()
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
                                unlockedThisProcess = true
                                prefs.setFirstRunDone(true)
                                } finally {
                                    if (!prefs.firstRunDone.value) firstRunApplying = false
                                }
                            }
                        },
                    )
                }
                val lockHash by prefs.appLockHash.collectAsStateWithLifecycle()
                val unlocked by lockOpen.collectAsStateWithLifecycle()
                if (firstRunDone && lockHash.isNotEmpty() && !unlocked) {
                    val biometricEnabled = dev.endlesssea.app.max13g.PrivacyGate
                        .biometricUnlock(context, prefs.activeProfileId.value)
                    dev.endlesssea.app.ui.lock.AppLockScreen(
                        onUnlock = { code ->
                            val ok = prefs.matchesAppLock(code)
                            if (ok) {
                                lockOpen.value = true
                                unlockedThisProcess = true
                            }
                            ok
                        },
                        onBiometricUnlock = if (biometricEnabled) {
                            {
                                lockOpen.value = true
                                unlockedThisProcess = true
                            }
                        } else {
                            null
                        },
                    )
                }
                if (firstRunDone && (lockHash.isEmpty() || unlocked)) {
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
                        text = {
                            Text(update.notes.take(500).ifBlank { "Nouvelle version publiée sur GitHub Releases." })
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
                val incomingIntent by pendingExternalIntent.collectAsStateWithLifecycle()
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
                        return@LaunchedEffect
                    }
                    // §es-044 : raccourcis lanceur / deep links d'écrans.
                    if (incoming.action == Intent.ACTION_VIEW &&
                        deepLink?.scheme == "endlesssea"
                    ) {
                        val tab = dev.endlesssea.app.navigation.NavigationBranches
                            .tabForDeepLinkHost(deepLink.host)
                        if (tab != null) {
                            dev.endlesssea.app.navigation.NavigationBranches
                                .navigateToBranch(nav, tab, nav.currentDestination?.route)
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
                val pendingPlay by dev.endlesssea.app.ui.player.PlayConfirm.pending.collectAsStateWithLifecycle()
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
                // la banniere du dernier titre consulte (ordre de la référence).
                val bgImageChosen by prefs.bgImageUri.collectAsStateWithLifecycle()
                val followBanner by prefs.glassBgFollowBanner.collectAsStateWithLifecycle()
                val currentBanner by dev.endlesssea.app.ui.components.GlassBackgroundSource.currentBanner.collectAsStateWithLifecycle()
                val bgImage = dev.endlesssea.app.ui.components.GlassBackgroundSource.resolve(
                    custom = bgImageChosen,
                    followBanner = followBanner,
                    banner = currentBanner,
                )
                val bgDim by prefs.bgDim.collectAsStateWithLifecycle()
                val bgBlur by prefs.bgBlur.collectAsStateWithLifecycle()
                // §tranche2 : variante de fond depuis la config composable,
                // repli legacy pour les quatre fonds existants (aucun
                // changement par défaut). Les nouvelles variantes
                // (mesh/halo/profil/amoled/aurore) sont rendues par
                // EsBackground ; image locale perdue = repli propre.
                val bgLegacyDerived = dev.endlesssea.app.ui.components.EsBackgroundLogic
                    .legacyDerived(
                        hasCustomImage = !bgImageChosen.isNullOrBlank(),
                        followBanner = followBanner,
                        hasBanner = !currentBanner.isNullOrBlank(),
                        showLiquid = showLiquid,
                    )
                val configuredBgVariant = dev.endlesssea.app.ui.components.EsBackgroundLogic
                    .effective(resolvedUiConfig.choices["background"], bgLegacyDerived)
                // AMOLED gagne sur les images, halos, meshes et matériaux.
                val bgVariant = if (amoled) "amoled" else configuredBgVariant
                val hasBackground = bgVariant != "plain"
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    if (hasBackground) {
                        dev.endlesssea.app.ui.components.EsBackground(
                            variant = bgVariant,
                            imageUri = bgImageChosen,
                            bannerUri = currentBanner,
                            dimPercent = bgDim,
                            blurDp = bgBlur,
                            params = resolvedUiConfig.params["background"].orEmpty(),
                            motionEnabled = animationsOn &&
                                resolvedUiConfig.choices["motion"] != "disabled",
                            accentArgb = effectiveAccentArgb,
                            fallbackVariant = dev.endlesssea.app.ui.components
                                .EsBackgroundLogic.lostAssetFallback(showLiquid),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    // §theme : texture « film grain » par-dessus tout
                    if (grain && !amoled) {
                        dev.endlesssea.app.ui.components.GrainOverlay()
                    }
                // (le Box de fond englobe le Scaffold, comme en 2.0.29)
                androidx.compose.runtime.SideEffect {
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    window.statusBarColor = android.graphics.Color.TRANSPARENT
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        window.isNavigationBarContrastEnforced = false
                    }
                    val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !darkBg && bgImage == null && bgVariant != "amoled"
                    controller.isAppearanceLightNavigationBars = !darkBg && bgImage == null && bgVariant != "amoled"
                }
                val blockCapture by prefs.blockCapture.collectAsStateWithLifecycle()
                val activeProfileId by prefs.activeProfileId.collectAsStateWithLifecycle()
                // Tranche 15 F : masquage récents du profil = même
                // FLAG_SECURE que le blocage des captures.
                val hideInRecents = dev.endlesssea.app.max13g.PrivacyGate
                    .hideInRecents(context, activeProfileId)
                androidx.compose.runtime.SideEffect {
                    if (blockCapture || hideInRecents) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                    containerColor = if (hasBackground) Color.Transparent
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
                    // §tranche14-O : retour post-clic unifié à la racine.
                    val rootFeedback = dev.endlesssea.app.ui.components.rememberEsFeedbackController()

                    val hideBar by prefs.hideFloatingBar.collectAsStateWithLifecycle()
                    val labelMode by prefs.navLabelMode.collectAsStateWithLifecycle()
                    val barScale by prefs.barScale.collectAsStateWithLifecycle()
                    val barLift by prefs.barLift.collectAsStateWithLifecycle()
                    val barWide by prefs.barWide.collectAsStateWithLifecycle()
                    val floatingBar by prefs.floatingBar.collectAsStateWithLifecycle()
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
                                if (hasBackground) Color.Transparent
                                else if (amoled) Color.Black
                                else MaterialTheme.colorScheme.background,
                            ),
                    ) {
                        val labelMode by prefs.navLabelMode.collectAsStateWithLifecycle()
                        val navBarStyle by prefs.navBarStyle.collectAsStateWithLifecycle()
                        // §tranche2 : style effectif (config pour les
                        // nouvelles variantes, legacy sinon) et placement.
                        // Le rail n'est plus imposé par la largeur : seulement
                        // si la variante `rail` est choisie.
                        val effectiveNavStyle = dev.endlesssea.app.navigation
                            .effectiveNavBarStyle(resolvedUiConfig.choices["navbar"], navBarStyle)
                        // ES-160 : sur TV, rail gauche toujours (D-pad) ;
                        // le réglage utilisateur n'est pas modifié et
                        // redevient effectif hors TV. Tablette/pliable :
                        // choix respecté (tranche 2).
                        val formFactor = dev.endlesssea.app.navigation.LocalEsFormFactor.current
                        val navPlacement = dev.endlesssea.app.navigation.EsFormFactor
                            .effectivePlacement(
                                formFactor,
                                dev.endlesssea.app.navigation
                                    .navBarRenderParams(effectiveNavStyle, labelMode, barWide, floatingBar)
                                    .placement,
                            )
                        val useRail = showFloatingBar &&
                            navPlacement == dev.endlesssea.app.navigation.NavPlacement.RAIL
                        val bottomNavInsetDp = dev.endlesssea.app.navigation.navContentBottomInsetDp(
                            visible = showFloatingBar,
                            placement = navPlacement,
                            usesRail = useRail,
                            floating = floatingBar,
                            style = effectiveNavStyle,
                            barLift = barLift,
                        )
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
                                        barScale = barScale,
                                    )
                                }
                                // ES-206 : echelle d'interface 85-115 %
                                // (surface.ui_scale, defaut 100 = inchange).
                                val uiScalePercent =
                                    dev.endlesssea.app.ui.config.UiScale.fromConfig(resolvedUiConfig)
                                val baseDensity =
                                    androidx.compose.ui.platform.LocalDensity.current
                                val scaledDensity = androidx.compose.runtime.remember(
                                    baseDensity, uiScalePercent,
                                ) {
                                    val f = dev.endlesssea.app.ui.config.UiScale
                                        .factor(uiScalePercent)
                                    androidx.compose.ui.unit.Density(
                                        density = baseDensity.density * f,
                                        fontScale = baseDensity.fontScale * f,
                                    )
                                }
                                androidx.compose.runtime.CompositionLocalProvider(
                                    dev.endlesssea.app.ui.config.LocalUiConfig provides resolvedUiConfig,
                                    androidx.compose.ui.platform.LocalDensity provides scaledDensity,
                                ) {
                                  androidx.compose.runtime.CompositionLocalProvider(
                                    dev.endlesssea.app.ui.components.LocalEsFeedback provides rootFeedback,
                                  ) {
                                    EsNavGraphContainer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .padding(padding)
                                            .then(
                                                if (formFactor.isTelevision && !immersive) {
                                                    Modifier.padding(
                                                        horizontal = formFactor.tvOverscanDp.dp,
                                                        vertical = 12.dp,
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .then(if (!immersive && !immersiveMode) Modifier.statusBarsPadding() else Modifier)
                                            .then(
                                                if (showFloatingBar && navPlacement == dev.endlesssea.app.navigation.NavPlacement.TOP) {
                                                    Modifier.padding(top = 64.dp)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .then(
                                                if (bottomNavInsetDp > 0) {
                                                    Modifier.padding(bottom = bottomNavInsetDp.dp)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        nav = nav,
                                        startRoute = startTab,
                                    )
                                  }
                                }
                            }
                        }
                        dev.endlesssea.app.ui.components.EsFeedbackHost(
                            controller = rootFeedback,
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .padding(bottom = bottomNavInsetDp.dp),
                        )
                        if (showFloatingBar &&
                            navPlacement == dev.endlesssea.app.navigation.NavPlacement.TOP
                        ) {
                            dev.endlesssea.app.navigation.EsTopNavigationBar(
                                nav = nav, currentRoute = route,
                                tabs = barTabs, order = tabOrder, marginDp = barMargin,
                                labelMode = labelMode, barScale = barScale,
                                translucent = translucentNav,
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        }
                        if (showFloatingBar &&
                            navPlacement == dev.endlesssea.app.navigation.NavPlacement.DRAWER
                        ) {
                            dev.endlesssea.app.navigation.EsDrawerNavigation(
                                nav = nav, currentRoute = route,
                                tabs = barTabs, order = tabOrder,
                                labelMode = labelMode, barLift = barLift,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (showFloatingBar && !useRail &&
                            navPlacement == dev.endlesssea.app.navigation.NavPlacement.BOTTOM
                        ) {
                            EsBottomBar(
                                nav, currentRoute = route,
                                tabs = barTabs,
                                order = tabOrder, marginDp = barMargin,
                                translucent = translucentNav && floatingBar,
                                style = effectiveNavStyle,
                                labelMode = labelMode,
                                barScale = barScale,
                                barLift = barLift,
                                barWide = barWide || !floatingBar,
                                floating = floatingBar,
                                plate = underBar,
                                // ES-162 : barre plafonnée et centrée en
                                // Expanded, jamais étirée sur tablette.
                                modifier = Modifier.align(Alignment.BottomCenter)
                                    .then(
                                        if (formFactor.isExpandedWidth) {
                                            Modifier.widthIn(max = 680.dp)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .then(
                                        if (immersiveMode) Modifier else Modifier.navigationBarsPadding(),
                                    ),
                            )
                        }
                        val floatingDebugOverlay by prefs.floatingDebugOverlay.collectAsStateWithLifecycle()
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
                } // fin branche principale (premier lancement / verrou)
                }
              }
            }
        }
    }
    // ES-160 : suivre le dernier type d'entrée pour n'afficher l'anneau
    // de focus qu'en D-pad/clavier (jamais après un toucher).
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            dev.endlesssea.app.ui.focus.EsInputMode.onKeyEvent(event.keyCode)
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            dev.endlesssea.app.ui.focus.EsInputMode.onTouchDown()
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
        if (::prefs.isInitialized) {
            applyImmersiveChrome(prefs.immersiveMode.value)
            val privacy = activeProfilePrivacy()
            if (privacy != null && dev.endlesssea.app.max13g.LockPolicy.requiresUnlock(
                    delay = privacy.lockDelay,
                    processRestarted = false,
                    lastClosedMs = lastClosedMs,
                    nowMs = System.currentTimeMillis(),
                    alreadyUnlockedThisProcess = unlockedThisProcess,
                )
            ) {
                lockOpen.value = false
            }
        }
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
