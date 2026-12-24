package dev.endlesssea.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil.request.ImageRequest
import dev.endlesssea.app.EsImages
import dev.endlesssea.app.i18n.t
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/**
 * §tranche2 (ES-039/040) — arrière-plans par variante.
 *
 * Existants : `liquid`, `image`, `banner`, `plain`. Nouveaux : `mesh`,
 * `cover_halo`, `profile_gradient`, `amoled`, `aurora`. Rendus en dégradés
 * / canvas légers mis en cache (`drawWithCache`), **aucun blur plein écran
 * permanent ajouté**: le seul flou possible est celui déjà réglé par
 * l'utilisateur pour son image (`bg_blur`, borné). L'aurore est animée
 * lentement (42 s) et figée si le mouvement est désactivé.
 *
 * Image personnalisée : un fichier local copié (`file://`, copie faite par
 * l'agent réglages) est rendu tel quel ; si l'asset a disparu (fichier
 * absent ou erreur Coil sur `content://`), repli propre sur le fond legacy
 * (liquide ou uni) avec un message discret, jamais de crash ni d'écran noir
 * silencieux.
 */
object EsBackgroundLogic {

    val ALL: List<String> = listOf(
        "liquid", "image", "banner", "plain",
        "mesh", "cover_halo", "profile_gradient", "amoled", "aurora",
    )
    val NEW: Set<String> = setOf("mesh", "cover_halo", "profile_gradient", "amoled", "aurora")
    const val DEFAULT: String = "plain"

    fun normalize(stored: String?): String {
        val raw = stored?.trim()?.lowercase().orEmpty()
        return if (raw in ALL) raw else DEFAULT
    }

    /**
     * Fond legacy tel qu'il est réellement dessiné en 2.0.29 : image choisie
     * prioritaire, bannière suivie si présente, liquide si actif, sinon uni.
     */
    fun legacyDerived(
        hasCustomImage: Boolean,
        followBanner: Boolean,
        hasBanner: Boolean,
        showLiquid: Boolean,
    ): String = when {
        hasCustomImage -> "image"
        followBanner && hasBanner -> "banner"
        showLiquid -> "liquid"
        else -> "plain"
    }

    /**
     * Variante effective : la config ne gagne que pour les variantes que le
     * legacy ne représente pas ; pour les quatre existantes, l'état legacy
     * (source visible des réglages actuels) fait foi. Aucun changement de
     * rendu par défaut.
     */
    fun effective(configChoice: String?, legacyDerived: String): String {
        val config = configChoice?.trim()?.lowercase().orEmpty()
        return if (config in NEW) config else normalize(legacyDerived)
    }

    enum class AssetState { OK, MISSING, REMOTE_OR_CONTENT }

    /**
     * État d'un asset de fond, logique pure : un chemin local est vérifiable
     * par [fileExists]; `content://`/`http(s)://` ne se tranche qu'au
     * chargement (erreur Coil → repli). Vide = manquant.
     */
    fun assetState(uri: String?, fileExists: (String) -> Boolean): AssetState {
        val clean = uri?.trim().orEmpty()
        if (clean.isEmpty()) return AssetState.MISSING
        val path = when {
            clean.startsWith("file://") -> clean.removePrefix("file://")
            clean.startsWith("/") -> clean
            else -> return AssetState.REMOTE_OR_CONTENT
        }
        val decoded = runCatching {
            java.net.URLDecoder.decode(path, "UTF-8")
        }.getOrDefault(path)
        return if (fileExists(decoded)) AssetState.OK else AssetState.MISSING
    }

    /** Repli quand l'image est perdue : liquide si actif, sinon uni. */
    fun lostAssetFallback(showLiquid: Boolean): String = if (showLiquid) "liquid" else "plain"

    /**
     * Saturation depuis les params config (`saturation`/`bg_saturation`) :
     * facteur 0..2, ou pourcentage si > 2. Défaut 1 (inchangé).
     */
    fun saturation(params: Map<String, String>): Float {
        val raw = (params["saturation"] ?: params["bg_saturation"])
            ?.toFloatOrNull()?.takeIf { it.isFinite() } ?: return 1f
        val factor = if (raw > 2f) raw / 100f else raw
        return factor.coerceIn(0f, 2f)
    }

    /**
     * Position de recadrage (`position`/`bg_position`) en biais
     * d'alignement -1..1 : mot-clé (`top`, `bottom`, `left`, `right`,
     * `center`) ou paire `x,y`. Défaut centre (0,0) = rendu actuel.
     */
    fun positionBias(params: Map<String, String>): Pair<Float, Float> {
        val raw = (params["position"] ?: params["bg_position"])
            ?.trim()?.lowercase().orEmpty()
        return when (raw) {
            "", "center", "centre" -> 0f to 0f
            "top", "haut" -> 0f to -1f
            "bottom", "bas" -> 0f to 1f
            "left", "gauche" -> -1f to 0f
            "right", "droite" -> 1f to 0f
            else -> {
                val parts = raw.split(',').mapNotNull { it.trim().toFloatOrNull() }
                if (parts.size == 2 && parts.all { it.isFinite() }) {
                    parts[0].coerceIn(-1f, 1f) to parts[1].coerceIn(-1f, 1f)
                } else {
                    0f to 0f
                }
            }
        }
    }

    /** Assombrissement effectif borné (le halo assombrit davantage). */
    fun effectiveDimPercent(dimPercent: Int, variant: String): Int {
        val base = dimPercent.coerceIn(0, 90)
        return if (normalize(variant) == "cover_halo") (base + 25).coerceAtMost(92) else base
    }

    /** Flou honoré mais borné ; jamais ajouté aux variantes dégradé. */
    fun effectiveBlurDp(blurDp: Int, variant: String): Int =
        if (normalize(variant) in setOf("image", "banner")) blurDp.coerceIn(0, 32) else 0

    // ---- §restes-t2 : fond par section, recadrage, accent de profil ----

    /**
     * Variantes proposables par section : générées seulement (aucune image
     * à charger par section, aucun contenu par défaut). `inherit` = fond
     * global inchangé (défaut, aucune couche dessinée).
     */
    val SECTION_VARIANTS: List<String> = listOf(
        "inherit", "plain", "liquid", "mesh", "cover_halo",
        "profile_gradient", "amoled", "aurora",
    )

    /** Sections (routes d'onglet) pouvant porter leur propre fond. */
    val SECTIONS: List<String> = listOf(
        "home", "explore", "library", "favorites", "forYou",
        "agenda", "downloads", "statistics", "settings", "search",
    )

    /** Clé de param du fond d'une section (`section_home`, …). */
    fun sectionParamKey(section: String): String =
        "section_" + section.trim().lowercase()

    /**
     * Variante de fond d'une section, ou null = hériter du fond global.
     * Valeur inconnue, `inherit`, section inconnue : null (aucun effet,
     * jamais de fond surprise). `image`/`banner` sont refusées ici : le
     * fond image reste global (recadrage/saturation ci-dessous).
     */
    fun sectionVariant(params: Map<String, String>, section: String?): String? {
        val key = section?.trim()?.takeIf { it in SECTIONS } ?: return null
        val raw = params[sectionParamKey(key)]?.trim()?.lowercase().orEmpty()
        return raw.takeIf { it in SECTION_VARIANTS && it != "inherit" }
    }

    /** Encode un biais de recadrage borné au format lu par [positionBias]. */
    fun encodePosition(biasX: Float, biasY: Float): String {
        fun fmt(v: Float): String =
            "%.2f".format(java.util.Locale.ROOT, v.coerceIn(-1f, 1f))
        return fmt(biasX) + "," + fmt(biasY)
    }

    /** Saturation en pourcentage entier borné (100 = inchangé). */
    fun saturationPercent(params: Map<String, String>): Int =
        (saturation(params) * 100f).toInt().coerceIn(0, 200)

    /**
     * Accent effectif de `profile_gradient`: l'accent du profil actif
     * gagne, sinon l'accent du thème fourni par l'appelant, sinon null
     * (le rendu retombe sur `primary`). Un accent profil transparent ou
     * nul est ignoré ; l'alpha est forcé opaque.
     */
    fun profileAccent(profileAccentArgb: Long?, themeAccentArgb: Long?): Long? {
        val profile = profileAccentArgb?.takeIf { (it and 0x00FFFFFFL) != 0L }
        val chosen = profile ?: themeAccentArgb?.takeIf { (it and 0x00FFFFFFL) != 0L }
        return chosen?.let { (it and 0x00FFFFFFL) or 0xFF000000L }
    }
}

/**
 * Point d'entrée Hilt local : l'accent du profil actif vit dans
 * `ProfileRepository` (hors périmètre de ce chantier) ; on le lit ici,
 * seulement quand `profile_gradient` est rendu, sans toucher
 * MainActivity ni les profils.
 */
@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface EsProfileAccentEntryPoint {
    fun profileRepository(): dev.endlesssea.app.profiles.ProfileRepository
}

/**
 * Dessine le fond [variant] plein écran. [imageUri] = image choisie/copie
 * locale, [bannerUri] = bannière suivie / couverture du halo.
 * [fallbackVariant] = repli si l'asset est perdu (`liquid` ou `plain`).
 */
@Composable
fun EsBackground(
    variant: String,
    imageUri: String?,
    bannerUri: String?,
    dimPercent: Int,
    blurDp: Int,
    params: Map<String, String> = emptyMap(),
    motionEnabled: Boolean = true,
    accentArgb: Long? = null,
    fallbackVariant: String = "plain",
    modifier: Modifier = Modifier,
    /**
     * §restes-t2 : `plain` opaque (fond par section qui doit couvrir le
     * fond global) au lieu du transparent historique.
     */
    solidPlain: Boolean = false,
    /** Accent profil explicite (aperçu/tests) ; null = lu du profil actif. */
    profileAccentArgb: Long? = null,
) {
    val normalized = EsBackgroundLogic.normalize(variant)
    // Accent de profil consommé par profile_gradient : collecte bornée à
    // cette variante, échec d'accès (aperçu sans Hilt) = accent du thème.
    val context = LocalContext.current
    val profileAccentState: State<Long?> = produceState<Long?>(
        initialValue = profileAccentArgb,
        normalized, profileAccentArgb,
    ) {
        if (normalized != "profile_gradient" || profileAccentArgb != null) {
            value = profileAccentArgb
            return@produceState
        }
        val flow = runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                context.applicationContext,
                EsProfileAccentEntryPoint::class.java,
            ).profileRepository().observeActiveProfile()
        }.getOrNull() ?: return@produceState
        flow.collect { profile -> value = profile?.accentColor }
    }
    val effectiveAccent = EsBackgroundLogic.profileAccent(
        profileAccentState.value, accentArgb,
    )
    when (normalized) {
        "liquid" -> LiquidBackground(modifier.fillMaxSize())
        "plain" -> if (solidPlain) {
            val base = MaterialTheme.colorScheme.background
            Canvas(modifier.fillMaxSize()) { drawRect(base) }
        } else {
            Canvas(modifier.fillMaxSize()) {
                drawRect(Color.Transparent)
            }
        }
        "image", "banner" -> BackgroundImage(
            uri = if (normalized == "image") imageUri else (bannerUri ?: imageUri),
            dimPercent = EsBackgroundLogic.effectiveDimPercent(dimPercent, normalized),
            blurDp = EsBackgroundLogic.effectiveBlurDp(blurDp, normalized),
            params = params,
            fallbackVariant = fallbackVariant,
            modifier = modifier,
        )
        "cover_halo" -> CoverHaloBackground(
            coverUri = bannerUri ?: imageUri,
            dimPercent = EsBackgroundLogic.effectiveDimPercent(dimPercent, normalized),
            params = params,
            accentArgb = accentArgb,
            modifier = modifier,
        )
        "mesh" -> MeshBackground(accentArgb, modifier)
        "profile_gradient" -> ProfileGradientBackground(effectiveAccent, modifier)
        "amoled" -> AmoledBackground(accentArgb, modifier)
        "aurora" -> AuroraBackground(motionEnabled, accentArgb, modifier)
        else -> Canvas(modifier.fillMaxSize()) { drawRect(Color.Transparent) }
    }
}

@Composable
private fun BackgroundImage(
    uri: String?,
    dimPercent: Int,
    blurDp: Int,
    params: Map<String, String>,
    fallbackVariant: String,
    modifier: Modifier,
) {
    val state = remember(uri) {
        EsBackgroundLogic.assetState(uri) { path -> runCatching { File(path).isFile }.getOrDefault(false) }
    }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    if (uri.isNullOrBlank() || state == EsBackgroundLogic.AssetState.MISSING || loadFailed) {
        // Asset perdu : repli propre + message discret, pas de crash.
        Box(modifier.fillMaxSize()) {
            if (EsBackgroundLogic.normalize(fallbackVariant) == "liquid") {
                LiquidBackground(Modifier.fillMaxSize())
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 104.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    t("Image de fond introuvable, fond par défaut utilisé."),
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        return
    }
    Box(modifier.fillMaxSize()) {
        BoundedBackgroundImage(
            uri = uri,
            params = params,
            blurDp = blurDp,
            onError = { loadFailed = true },
        )
        if (dimPercent > 0) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = dimPercent / 100f * 0.92f)),
            )
        }
    }
}

/** Image de fond bornée (décodage ≤ ~900 dp), saturation/position honorées. */
@Composable
private fun BoundedBackgroundImage(
    uri: String,
    params: Map<String, String>,
    blurDp: Int = 0,
    onError: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val saturation = EsBackgroundLogic.saturation(params)
    val (biasX, biasY) = EsBackgroundLogic.positionBias(params)
    val motion = dev.endlesssea.app.ui.motion.LocalAppMotion.current
    val crossfadeMs = motion.duration(180)
    // Chantier F : flou plein écran plafonné par palier (0 = net + dim).
    val budget = dev.endlesssea.app.max13f.rememberMaterialBudget()
    val cappedBlurDp = dev.endlesssea.app.max13f.MaterialBudgetLogic.cappedBlurDp(blurDp, budget)
    val request = remember(context, uri, density, crossfadeMs) {
        val (w, h) = EsImages.boundedRequestSize(900f, 900f, density)
        // Même validation que les affiches : une bannière de source en
        // schéma exotique part en placeholder/erreur propre, pas en
        // requête Coil brute. file:// (fond personnalisé copié) reste ok.
        val safeUri = EsImages.safeImageUrl(uri)
        ImageRequest.Builder(context)
            .data(safeUri)
            .size(w, h)
            .memoryCacheKey(EsSurfaceLogic.imageMemoryCacheKey(safeUri, w, h))
            .crossfade(crossfadeMs)
            .build()
    }
    val loader = remember(context) { EsImages.imageLoader(context) }
    // Chantier F : AsyncImage direct (plus de sous-composition).
    coil.compose.AsyncImage(
        model = request,
        contentDescription = null,
        imageLoader = loader,
        modifier = Modifier.fillMaxSize()
            .then(if (cappedBlurDp > 0) blurModifier(cappedBlurDp.dp) else Modifier),
        contentScale = ContentScale.Crop,
        alignment = BiasAlignment(biasX, biasY),
        colorFilter = if (saturation != 1f) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })
        } else {
            null
        },
        onError = { onError() },
    )
}

@Composable
private fun accentColor(accentArgb: Long?): Color =
    accentArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary

/** Mesh : quatre nappes radiales fixes, dégradés mis en cache, statique. */
@Composable
private fun MeshBackground(accentArgb: Long?, modifier: Modifier) {
    val base = MaterialTheme.colorScheme.background
    val primary = accentColor(accentArgb)
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val dark = base.luminance() < 0.45f
    val strength = if (dark) 1f else 0.45f
    Box(
        modifier.fillMaxSize().drawWithCache {
            val maxDim = maxOf(size.width, size.height).coerceAtLeast(1f)
            fun blob(color: Color, alpha: Float, radius: Float) = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to color.copy(alpha = (alpha * strength).coerceIn(0f, 1f)),
                    1f to color.copy(alpha = 0f),
                ),
                center = Offset.Zero, radius = radius,
            )
            val blobs = listOf(
                Triple(blob(primary, 0.34f, 0.62f * maxDim), 0.12f, 0.08f),
                Triple(blob(secondary, 0.28f, 0.58f * maxDim), 0.88f, 0.22f),
                Triple(blob(tertiary, 0.24f, 0.66f * maxDim), 0.24f, 0.78f),
                Triple(blob(primary, 0.20f, 0.52f * maxDim), 0.82f, 0.92f),
            )
            onDrawBehind {
                drawRect(base)
                blobs.forEach { (brush, fx, fy) ->
                    translate(left = fx * size.width, top = fy * size.height) {
                        drawCircle(brush = brush, radius = 0.66f * maxDim, center = Offset.Zero)
                    }
                }
            }
        },
    )
}

/**
 * Halo de couverture : la bannière/couverture en fond très assombri, halo
 * radial aux couleurs d'accent par-dessus. Sans couverture (ou perdue),
 * halo d'accent seul sur le fond du thème. Pas de blur plein écran ajouté.
 */
@Composable
private fun CoverHaloBackground(
    coverUri: String?,
    dimPercent: Int,
    params: Map<String, String>,
    accentArgb: Long?,
    modifier: Modifier,
) {
    val base = MaterialTheme.colorScheme.background
    val primary = accentColor(accentArgb)
    val state = remember(coverUri) {
        EsBackgroundLogic.assetState(coverUri) { path ->
            runCatching { File(path).isFile }.getOrDefault(false)
        }
    }
    var loadFailed by remember(coverUri) { mutableStateOf(false) }
    val showCover = !coverUri.isNullOrBlank() &&
        state != EsBackgroundLogic.AssetState.MISSING && !loadFailed
    Box(modifier.fillMaxSize().background(base)) {
        if (showCover) {
            BoundedBackgroundImage(
                uri = coverUri!!, params = params, onError = { loadFailed = true },
            )
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = dimPercent / 100f * 0.92f)),
            )
        }
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val maxDim = maxOf(size.width, size.height).coerceAtLeast(1f)
                val halo = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to primary.copy(alpha = 0.30f),
                        0.55f to primary.copy(alpha = 0.10f),
                        1f to primary.copy(alpha = 0f),
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.30f),
                    radius = 0.85f * maxDim,
                )
                val fade = Brush.verticalGradient(
                    listOf(Color.Transparent, base.copy(alpha = 0.88f)),
                    startY = size.height * 0.45f, endY = size.height,
                )
                onDrawBehind {
                    drawRect(halo)
                    drawRect(fade)
                }
            },
        )
    }
}

/** Dégradé de profil : accent du profil → secondaire → fond, diagonal. */
@Composable
private fun ProfileGradientBackground(accentArgb: Long?, modifier: Modifier) {
    val base = MaterialTheme.colorScheme.background
    val primary = accentColor(accentArgb)
    val secondary = MaterialTheme.colorScheme.secondary
    val dark = base.luminance() < 0.45f
    Box(
        modifier.fillMaxSize().drawWithCache {
            val brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0f to primary.copy(alpha = if (dark) 0.42f else 0.26f),
                    0.45f to secondary.copy(alpha = if (dark) 0.22f else 0.14f),
                    1f to base,
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
            onDrawBehind {
                drawRect(base)
                drawRect(brush)
            }
        },
    )
}

/** AMOLED : noir pur, lueur d'accent à peine perceptible en bas. */
@Composable
private fun AmoledBackground(accentArgb: Long?, modifier: Modifier) {
    val primary = accentColor(accentArgb)
    Box(
        modifier.fillMaxSize().drawWithCache {
            val glow = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to primary.copy(alpha = 0.07f),
                    1f to primary.copy(alpha = 0f),
                ),
                center = Offset(size.width * 0.5f, size.height * 1.05f),
                radius = maxOf(size.width, size.height) * 0.75f,
            )
            onDrawBehind {
                drawRect(Color.Black)
                drawRect(glow)
            }
        },
    )
}

/**
 * Aurore : trois rubans sinusoïdaux lents. Animation bornée (42 s, 3
 * chemins de 25 points lus en phase de dessin) et **figée** si le
 * mouvement est désactivé (config `motion=disabled` ou politique système).
 */
@Composable
private fun AuroraBackground(motionEnabled: Boolean, accentArgb: Long?, modifier: Modifier) {
    val budget = dev.endlesssea.app.max13f.rememberMaterialBudget()
    if (motionEnabled && budget.auroraAnimated) {
        val phase = dev.endlesssea.app.ui.motion.rememberMotionPhase(42_000, 0.25f)
        AuroraCanvas(phase, accentArgb, modifier)
    } else {
        AuroraCanvas(remember { mutableStateOf(0.25f) }, accentArgb, modifier)
    }
}

@Composable
private fun AuroraCanvas(phase: State<Float>, accentArgb: Long?, modifier: Modifier) {
    val base = MaterialTheme.colorScheme.background
    val primary = accentColor(accentArgb)
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val dark = base.luminance() < 0.45f
    val strength = if (dark) 1f else 0.4f
    // Chantier F : chemins réutilisés (reset) au lieu d'allocations par frame.
    val paths = remember { List(3) { Path() } }
    Canvas(modifier.fillMaxSize()) {
        drawRect(base)
        val w = size.width
        val h = size.height
        val tau = 2f * PI.toFloat()
        val bands = listOf(
            Triple(primary, 0.20f, 0.16f),
            Triple(secondary, 0.42f, 0.13f),
            Triple(tertiary, 0.64f, 0.10f),
        )
        bands.forEachIndexed { index, (color, baseY, alpha) ->
            val path = paths[index].apply { reset() }
            val steps = 24
            for (i in 0..steps) {
                val fx = i.toFloat() / steps
                val y = h * (baseY + 0.07f * sin(
                    phase.value * tau + fx * tau * 1.3f + index * 1.7f,
                ))
                if (i == 0) path.moveTo(fx * w, y) else path.lineTo(fx * w, y)
            }
            drawPath(
                path = path,
                color = color.copy(alpha = (alpha * strength).coerceIn(0f, 1f)),
                style = Stroke(width = h * 0.16f),
            )
        }
    }
}
