package dev.endlesssea.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.text.style.Hyphens
import dev.endlesssea.app.R
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.ui.components.UiTuning
import dev.endlesssea.app.ui.motion.AppMotionProvider

private val SeaDark = darkColorScheme(
    primary = Color(0xFFB9C1FF),
    onPrimary = Color(0xFF0E1633),
    primaryContainer = Color(0xFF283566),
    onPrimaryContainer = Color(0xFFEAEFFF),
    secondary = Color(0xFFC0C8EB),
    onSecondary = Color(0xFF131A36),
    secondaryContainer = Color(0xFF212948),
    onSecondaryContainer = Color(0xFFE3E7FA),
    tertiary = Color(0xFF7AE0E0),
    onTertiary = Color(0xFF002424),
    tertiaryContainer = Color(0xFF123B3E),
    onTertiaryContainer = Color(0xFFD2FAFA),
    background = Color(0xFF141B2D),
    onBackground = Color(0xFFF3F6FC),
    surface = Color(0xFF192238),
    onSurface = Color(0xFFF3F6FC),
    surfaceVariant = Color(0xFF24304D),
    onSurfaceVariant = Color(0xFFC8D0E2),
    surfaceContainerLowest = Color(0xFF101625),
    surfaceContainerLow = Color(0xFF172034),
    surfaceContainer = Color(0xFF1D2740),
    surfaceContainerHigh = Color(0xFF243150),
    surfaceContainerHighest = Color(0xFF2D3C60),
    outline = Color(0xFF6B7490),
    outlineVariant = Color(0xFF2D3448),
    error = Color(0xFFFF8A8A),
    onError = Color(0xFF3E0008),
    errorContainer = Color(0xFF6B141D),
    onErrorContainer = Color(0xFFFFDADA),
)

private val SeaAmoled = darkColorScheme(
    primary = Color(0xFFAFB8FF),
    onPrimary = Color(0xFF0E1633),
    primaryContainer = Color(0xFF26305E),
    onPrimaryContainer = Color(0xFFEAEEFF),
    secondary = Color(0xFFC0C6EA),
    onSecondary = Color(0xFF131A36),
    secondaryContainer = Color(0xFF1C233F),
    onSecondaryContainer = Color(0xFFE3E7FA),
    tertiary = Color(0xFF7AE0E0),
    onTertiary = Color(0xFF002424),
    tertiaryContainer = Color(0xFF0F3538),
    onTertiaryContainer = Color(0xFFD2FAFA),
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF0E1016),
    onSurfaceVariant = Color(0xFFD6DAE4),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF06070A),
    surfaceContainer = Color(0xFF0A0C10),
    surfaceContainerHigh = Color(0xFF0E1016),
    surfaceContainerHighest = Color(0xFF141822),
    outline = Color(0xFF7A829C),
    outlineVariant = Color(0xFF262A36),
    error = Color(0xFFFF8A8A),
    onError = Color(0xFF3E0008),
    errorContainer = Color(0xFF6B141D),
    onErrorContainer = Color(0xFFFFDADA),
)

private val SeaLight = lightColorScheme(
    primary = Color(0xFF005C7A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFEFFF),
    onPrimaryContainer = Color(0xFF001D29),
    secondary = Color(0xFF165B4D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC7EFE5),
    onSecondaryContainer = Color(0xFF00211A),
    tertiary = Color(0xFF0B6878),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC9F2FA),
    onTertiaryContainer = Color(0xFF001F25),
    background = Color(0xFFF4F9FC),
    onBackground = Color(0xFF11151C),
    surface = Color(0xFFFBFDFF),
    onSurface = Color(0xFF11151C),
    surfaceVariant = Color(0xFFDCE6EE),
    onSurfaceVariant = Color(0xFF3E4652),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F8FB),
    surfaceContainer = Color(0xFFEDF3F8),
    surfaceContainerHigh = Color(0xFFE4ECF3),
    surfaceContainerHighest = Color(0xFFDCE6EE),
    outline = Color(0xFF647080),
    outlineVariant = Color(0xFFCFD8E3),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

/**
 * Thème global piloté par [ThemeConfig] (persisté via [ThemeDataStore]).
 */
@Composable
fun EndlessSeaTheme(
    themeConfig: ThemeConfig,
    animationsEnabled: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeConfig.themeMode) {
        AppPrefs.THEME_LIGHT -> false
        AppPrefs.THEME_DARK, AppPrefs.THEME_AMOLED -> true
        else -> systemDark
    }
    val amoled = themeConfig.themeMode == AppPrefs.THEME_AMOLED
    val context = LocalContext.current
    val dynamicBase = if (!amoled && themeConfig.dynamicColor && android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }
    // §3 : la couleur de l'affiche consultee, si un ecran en declare une et
    // que l'utilisateur a active l'option. La porte est posee au point de
    // declaration (CoverThemeController.FollowCover) : quand l'option est
    // eteinte, aucune couleur n'est jamais empilee et ce qui suit reste
    // inerte. Le theme n'a donc pas besoin de lire les preferences lui-meme.
    CoverThemeController.Settle()
    val coverArgb = CoverThemeController.appliedArgb
    val coverSwatches = CoverThemeController.appliedSwatches
    val configWithCover = if (coverArgb == null) {
        themeConfig
    } else {
        themeConfig.copy(
            followCoverArgb = coverArgb,
            followCoverSwatches = coverSwatches,
        )
    }
    val accessible = resolveEndlessSeaColorScheme(
        config = configWithCover,
        systemDark = systemDark,
        dynamicBaseScheme = dynamicBase,
    )
    val family = runCatching { fontFamilyFor(themeConfig.fontId) }.getOrNull()
    val baseTypo = (if (family == null) Typography() else Typography().withFamily(family)).withHyphensOff()
    val haloDark = accessible.onSurface.luminance() > 0.5f
    val typography = if (!themeConfig.textOutline) {
        baseTypo
    } else {
        baseTypo.withShadow(
            Shadow(
                color = (if (haloDark) Color.Black else Color.White).copy(alpha = if (dark) 0.55f else 0.35f),
                offset = Offset(0f, 1f),
                blurRadius = 3f,
            ),
        )
    }

    val sharedMotion = UiTuning.animations.collectAsStateWithLifecycle().value
    val motion = animationsEnabled ?: sharedMotion
    // Tranche 14-J : transition douce d'une affiche à l'autre (accent,
    // fond, surface), instantanée si mouvement réduit. La palette
    // complète est publiée dans LocalPosterPalette pour les écrans qui
    // veulent verre/chips/barres teintés sans recalculer.
    val colorSpec: androidx.compose.animation.core.AnimationSpec<Color> =
        if (motion) tween(durationMillis = 450) else snap()
    val animatedPrimary by animateColorAsState(accessible.primary, colorSpec, label = "themePrimary")
    val animatedBackground by animateColorAsState(
        accessible.background, colorSpec, label = "themeBackground",
    )
    val animatedSurface by animateColorAsState(accessible.surface, colorSpec, label = "themeSurface")
    val animatedScheme = accessible.copy(
        primary = animatedPrimary,
        background = animatedBackground,
        surface = animatedSurface,
        surfaceTint = animatedPrimary,
    )
    val posterSpec = remember(coverArgb, coverSwatches, themeConfig.posterColorIntensity, dark, amoled) {
        when {
            coverSwatches.isNotEmpty() -> PosterPalette.fromSwatches(
                coverSwatches,
                PosterBaseColors(
                    primary = accessible.primary.toArgb(),
                    background = accessible.background.toArgb(),
                    surface = accessible.surface.toArgb(),
                    surfaceContainer = accessible.surfaceContainer.toArgb(),
                    onSurface = accessible.onSurface.toArgb(),
                ),
                dark = dark,
                amoled = amoled,
                intensity = themeConfig.posterColorIntensity,
            )
            coverArgb != null -> PosterPalette.fromSeed(
                coverArgb,
                PosterBaseColors(
                    primary = accessible.primary.toArgb(),
                    background = accessible.background.toArgb(),
                    surface = accessible.surface.toArgb(),
                    surfaceContainer = accessible.surfaceContainer.toArgb(),
                    onSurface = accessible.onSurface.toArgb(),
                ),
                dark = dark,
                amoled = amoled,
                intensity = themeConfig.posterColorIntensity,
            )
            else -> null
        }
    }
    AppMotionProvider(motion) {
        MaterialTheme(colorScheme = animatedScheme, typography = typography) {
            PosterPaletteProvider(posterSpec, animationsEnabled = motion, content = content)
        }
    }
}

/**
 * Thème global piloté par les préférences :
 * [AppPrefs.THEME_SYSTEM|THEME_LIGHT|THEME_DARK|THEME_AMOLED].
 */
@Composable
fun EndlessSeaTheme(
    themeMode: Int = AppPrefs.THEME_SYSTEM,
    accentArgb: Long = 0xFFB9C1FF,
    uiBrightness: Int = 0,
    textOutline: Boolean = true,
    dynamicColor: Boolean = false,
    fontId: String = "system",
    paletteId: String = "mer",
    paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    animationsEnabled: Boolean? = null,
    content: @Composable () -> Unit,
) {
    EndlessSeaTheme(
        themeConfig = ThemeConfig(
            themeMode = themeMode,
            dynamicColor = dynamicColor,
            accentKey = ThemeConfig.CUSTOM_ACCENT_KEY,
            customAccentArgb = accentArgb,
            paletteId = paletteId,
            paletteStyle = paletteStyle,
            contrastLevel = contrastLevel,
            uiBrightness = uiBrightness,
            textOutline = textOutline,
            fontId = fontId,
        ),
        animationsEnabled = animationsEnabled,
        content = content,
    )
}

internal fun resolveEndlessSeaColorScheme(
    config: ThemeConfig,
    systemDark: Boolean = true,
    dynamicBaseScheme: ColorScheme? = null,
): ColorScheme {
    val dark = when (config.themeMode) {
        AppPrefs.THEME_LIGHT -> false
        AppPrefs.THEME_DARK, AppPrefs.THEME_AMOLED -> true
        else -> systemDark
    }
    val amoled = config.themeMode == AppPrefs.THEME_AMOLED
    val baseScheme = when {
        dynamicBaseScheme != null -> dynamicBaseScheme
        amoled -> SeaAmoled.withPalette(AppPalettes.byId(config.paletteId), dark = true, amoled = true)
        dark -> SeaDark.withPalette(AppPalettes.byId(config.paletteId), dark = true, amoled = false)
        else -> SeaLight.withPalette(AppPalettes.byId(config.paletteId), dark = false, amoled = false)
    }

    // §personnalisation : le thème importé se substitue au schéma de base,
    // EN AMONT de l'éclaircissement et du contrôle de contraste. Un fichier
    // mal fichu ne peut donc pas produire du texte illisible.
    // Un JSON devenu invalide est ignoré en silence : il ne doit jamais
    // empêcher l'application de s'afficher.
    val imported = config.customThemeJson.isNotBlank()
    val importedScheme = if (!imported) {
        baseScheme
    } else {
        runCatching { CustomJsonTheme.apply(config.customThemeJson, baseScheme).scheme }
            .getOrDefault(baseScheme)
    }

    // Un thème importé décrit déjà sa couleur primaire. Lui réappliquer
    // l'accent l'écraserait aussitôt, et l'import semblerait sans effet.
    // L'accent ne reprend la main que si l'utilisateur en a explicitement
    // choisi un, ce qui reste un arbitrage volontaire de sa part.
    // §3 : une couleur tiree de l'affiche prime sur tout le reste du choix
    // d'accent. L'utilisateur a active « suivre la couverture » en sachant ce
    // qu'il demandait ; la laisser derriere un theme importe rendrait
    // l'option muette sur les appareils concernes, exactement le defaut deja
    // rencontre avec l'accent applique apres l'import.
    // Intensité 0 = couleur d'affiche désactivée : accent et surfaces
    // restent ceux de l'utilisateur, sans exception.
    val cover = config.followCoverArgb?.takeIf {
        PosterPalette.sanitizeIntensity(config.posterColorIntensity) > 0.001f
    }
    val styled = if (cover != null) {
        applyAccentWithContrast(
            colors = importedScheme,
            accentArgb = (cover.toLong() and 0x00FFFFFFL) or 0xFF000000L,
            dark = dark,
            style = config.paletteStyle,
            contrastLevel = config.contrastLevel,
        )
    } else if (imported && !config.isCustomAccent) {
        importedScheme
    } else if (dynamicBaseScheme != null && !config.isCustomAccent && config.paletteStyle == PaletteStyle.TONAL_SPOT) {
        importedScheme
    } else {
        applyAccentWithContrast(
            colors = importedScheme,
            accentArgb = config.effectiveAccentArgb(),
            dark = dark,
            style = config.paletteStyle,
            contrastLevel = config.contrastLevel,
        )
    }

    // Tranche 14-J : fond, surfaces, conteneurs et contours suivent
    // l'affiche selon l'intensité réglée. En AMOLED, fond et surface
    // restent noir pur (la spécification les rend noirs) et seuls les
    // conteneurs prennent une teinte faible. Le contrôle de contraste
    // ci-dessous reste le dernier mot : aucune teinte ne rend le texte
    // illisible.
    val posterTinted = if (cover == null) {
        styled
    } else {
        val base = PosterBaseColors(
            primary = styled.primary.toArgb(),
            background = styled.background.toArgb(),
            surface = styled.surface.toArgb(),
            surfaceContainer = styled.surfaceContainer.toArgb(),
            onSurface = styled.onSurface.toArgb(),
        )
        val spec = if (config.followCoverSwatches.isNotEmpty()) {
            PosterPalette.fromSwatches(
                config.followCoverSwatches, base,
                dark = dark, amoled = amoled, intensity = config.posterColorIntensity,
            )
        } else {
            PosterPalette.fromSeed(
                cover, base,
                dark = dark, amoled = amoled, intensity = config.posterColorIntensity,
            )
        }
        if (spec == null) {
            styled
        } else {
            styled.copy(
                background = spec.backgroundTintColor,
                surface = spec.surfaceTintColor,
                surfaceContainerLowest = if (amoled) Color.Black else spec.backgroundTintColor,
                surfaceContainerLow = spec.surfaceTintColor,
                surfaceContainer = spec.surfaceContainerTintColor,
                surfaceContainerHigh = spec.accentContainerColor,
                surfaceVariant = spec.surfaceContainerTintColor,
                outlineVariant = spec.outlineTintColor.copy(alpha = 0.55f)
                    .compositeOver(spec.surfaceTintColor),
                surfaceTint = spec.accentColor,
            )
        }
    }

    val lift = if (config.contrastLevel == ThemeContrastLevel.HIGH) 0f else (config.uiBrightness.coerceIn(0, 40)) / 100f
    val lifted = if (lift <= 0f || !dark || amoled) {
        posterTinted
    } else {
        posterTinted.copy(
            background = Color.White.copy(alpha = lift * 0.45f).compositeOver(posterTinted.background),
            surface = Color.White.copy(alpha = lift * 0.75f).compositeOver(posterTinted.surface),
            surfaceVariant = Color.White.copy(alpha = lift * 0.90f).compositeOver(posterTinted.surfaceVariant),
            surfaceContainer = Color.White.copy(alpha = lift * 0.80f).compositeOver(posterTinted.surfaceContainer),
            surfaceContainerHigh = Color.White.copy(alpha = lift * 0.90f).compositeOver(posterTinted.surfaceContainerHigh),
        )
    }

    // Le mode AMOLED est une contrainte finale. Un thème importé, la couleur
    // d'une affiche ou un matériau ne doit jamais réintroduire des panneaux
    // colorés autour du centre noir.
    val amoledComplete = if (!amoled) lifted else lifted.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceVariant = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color.Black,
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color.Black,
        surfaceContainerHighest = Color.Black,
        outlineVariant = Color(0xFF292929),
    )
    return enforceAccessibilityContrast(amoledComplete, config.contrastLevel)
}

private fun applyAccentWithContrast(
    colors: ColorScheme,
    accentArgb: Long,
    dark: Boolean,
    style: PaletteStyle,
    contrastLevel: ThemeContrastLevel,
): ColorScheme {
    if (accentArgb == 0L) return colors
    val rawAccent = Color(accentArgb).copy(alpha = 1f)
    val styledPrimaryRaw = when (style) {
        PaletteStyle.TONAL_SPOT -> rawAccent
        PaletteStyle.VIBRANT -> shiftHsl(rawAccent, hueDelta = 0f, satScale = 1.25f, lightDelta = if (dark) 0.03f else -0.03f)
        PaletteStyle.EXPRESSIVE -> shiftHsl(rawAccent, hueDelta = 12f, satScale = 1.18f, lightDelta = 0f)
        PaletteStyle.MONOCHROME -> shiftHsl(rawAccent, hueDelta = 0f, satScale = 0.08f, lightDelta = 0f)
    }
    val styledSecondaryRaw = when (style) {
        PaletteStyle.TONAL_SPOT -> styledPrimaryRaw.copy(alpha = if (dark) 0.78f else 0.88f).compositeOver(colors.surface)
        PaletteStyle.VIBRANT -> shiftHsl(styledPrimaryRaw, hueDelta = 24f, satScale = 1.10f, lightDelta = 0f)
        PaletteStyle.EXPRESSIVE -> shiftHsl(styledPrimaryRaw, hueDelta = 42f, satScale = 1.05f, lightDelta = 0f)
        PaletteStyle.MONOCHROME -> shiftHsl(styledPrimaryRaw, hueDelta = 0f, satScale = 0.05f, lightDelta = if (dark) -0.06f else 0.06f)
    }
    val styledTertiaryRaw = when (style) {
        PaletteStyle.TONAL_SPOT -> styledPrimaryRaw
        PaletteStyle.VIBRANT -> shiftHsl(styledPrimaryRaw, hueDelta = -32f, satScale = 1.15f, lightDelta = 0f)
        PaletteStyle.EXPRESSIVE -> shiftHsl(styledPrimaryRaw, hueDelta = 145f, satScale = 1.12f, lightDelta = if (dark) 0.04f else -0.04f)
        PaletteStyle.MONOCHROME -> shiftHsl(styledPrimaryRaw, hueDelta = 0f, satScale = 0.04f, lightDelta = if (dark) 0.08f else -0.08f)
    }

    val surfaces = listOf(colors.background, colors.surface, colors.surfaceContainer, colors.surfaceVariant)
    val accent = readableAccent(styledPrimaryRaw, surfaces, minRatio = contrastLevel.primaryMinRatio)
    val secondary = readableAccent(styledSecondaryRaw, surfaces, minRatio = contrastLevel.primaryMinRatio)
    val tertiary = readableAccent(styledTertiaryRaw, surfaces, minRatio = contrastLevel.primaryMinRatio)

    val primaryContainerBase = accent.copy(alpha = if (dark) 0.26f else 0.18f).compositeOver(colors.surfaceContainerHigh)
    val secondaryContainerBase = secondary.copy(alpha = if (dark) 0.20f else 0.14f).compositeOver(colors.surfaceContainer)
    val tertiaryContainerBase = tertiary.copy(alpha = if (dark) 0.18f else 0.13f).compositeOver(colors.surfaceContainerLow)

    return colors.copy(
        primary = accent,
        onPrimary = contrastForeground(accent, colors.surface),
        primaryContainer = primaryContainerBase,
        onPrimaryContainer = ensureContrast(contrastForeground(primaryContainerBase, colors.surface), primaryContainerBase, 4.8),
        secondary = secondary,
        onSecondary = contrastForeground(secondary, colors.surface),
        secondaryContainer = secondaryContainerBase,
        onSecondaryContainer = ensureContrast(contrastForeground(secondaryContainerBase, colors.surface), secondaryContainerBase, 4.8),
        tertiary = tertiary,
        onTertiary = contrastForeground(tertiary, colors.surface),
        tertiaryContainer = tertiaryContainerBase,
        onTertiaryContainer = ensureContrast(contrastForeground(tertiaryContainerBase, colors.surface), tertiaryContainerBase, 4.8),
        surfaceTint = accent,
        inversePrimary = accent,
        outline = accent.copy(alpha = if (contrastLevel == ThemeContrastLevel.HIGH) 0.72f else 0.45f).compositeOver(colors.outline),
    )
}

private fun enforceAccessibilityContrast(
    scheme: ColorScheme,
    contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
): ColorScheme {
    val allSurfaces = listOf(
        scheme.background,
        scheme.surface,
        scheme.surfaceVariant,
        scheme.surfaceContainerLowest,
        scheme.surfaceContainerLow,
        scheme.surfaceContainer,
        scheme.surfaceContainerHigh,
        scheme.surfaceContainerHighest,
    ).map { it.copy(alpha = 1f).toArgb() }

    fun readableOnSurfaces(color: Color, minRatio: Double = contrastLevel.primaryMinRatio): Color =
        Color(readableColor(color.copy(alpha = 1f).toArgb(), allSurfaces, minRatio))

    val primary = readableOnSurfaces(scheme.primary)
    val secondary = readableOnSurfaces(scheme.secondary)
    val tertiary = readableOnSurfaces(scheme.tertiary)
    val containerMin = if (contrastLevel == ThemeContrastLevel.HIGH) 6.0 else 4.8
    val variantTextMin = if (contrastLevel == ThemeContrastLevel.HIGH) 6.5 else 4.6

    return scheme.copy(
        primary = primary,
        onPrimary = contrastForeground(primary, scheme.surface),
        onPrimaryContainer = ensureContrast(scheme.onPrimaryContainer, scheme.primaryContainer, containerMin),
        secondary = secondary,
        onSecondary = contrastForeground(secondary, scheme.surface),
        onSecondaryContainer = ensureContrast(scheme.onSecondaryContainer, scheme.secondaryContainer, containerMin),
        tertiary = tertiary,
        onTertiary = contrastForeground(tertiary, scheme.surface),
        onTertiaryContainer = ensureContrast(scheme.onTertiaryContainer, scheme.tertiaryContainer, containerMin),
        onBackground = ensureContrast(scheme.onBackground, scheme.background, contrastLevel.textMinRatio),
        onSurface = ensureContrast(scheme.onSurface, scheme.surface, contrastLevel.textMinRatio),
        onSurfaceVariant = readableAccent(
            scheme.onSurfaceVariant,
            listOf(scheme.background, scheme.surface, scheme.surfaceVariant, scheme.surfaceContainerHigh),
            minRatio = variantTextMin,
        ),
        onError = contrastForeground(scheme.error, scheme.surface),
        onErrorContainer = ensureContrast(scheme.onErrorContainer, scheme.errorContainer, containerMin),
        inverseOnSurface = ensureContrast(scheme.inverseOnSurface, scheme.inverseSurface, 5.0),
    )
}

internal fun shiftHsl(color: Color, hueDelta: Float, satScale: Float, lightDelta: Float): Color {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    var l = (max + min) / 2f
    var s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
    var h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    if (h < 0f) h += 360f

    h = ((h + hueDelta) % 360f + 360f) % 360f
    s = (s * satScale).coerceIn(0f, 1f)
    l = (l + lightDelta).coerceIn(0.08f, 0.92f)

    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

@OptIn(ExperimentalTextApi::class)
private val esFontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

@OptIn(ExperimentalTextApi::class)
private fun fontFamilyFor(fontId: String): FontFamily? = when (fontId) {
    "outfit" -> FontFamily(Font(googleFont = GoogleFont("Outfit"), fontProvider = esFontProvider))
    "rubik" -> FontFamily(Font(googleFont = GoogleFont("Rubik"), fontProvider = esFontProvider))
    "lora" -> FontFamily(Font(googleFont = GoogleFont("Lora"), fontProvider = esFontProvider))
    else -> null
}

private fun Typography.withHyphensOff() = copy(
    bodyLarge = bodyLarge.copy(hyphens = Hyphens.None),
    bodyMedium = bodyMedium.copy(hyphens = Hyphens.None),
    bodySmall = bodySmall.copy(hyphens = Hyphens.None),
    labelLarge = labelLarge.copy(hyphens = Hyphens.None),
    labelMedium = labelMedium.copy(hyphens = Hyphens.None),
    labelSmall = labelSmall.copy(hyphens = Hyphens.None),
    titleSmall = titleSmall.copy(hyphens = Hyphens.None),
    titleMedium = titleMedium.copy(hyphens = Hyphens.None),
)

private fun Typography.withFamily(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f),
    displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f),
    headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f),
    titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f),
    bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f),
    labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f),
)

private fun Typography.withShadow(shadow: Shadow): Typography = copy(
    displayLarge = displayLarge.copy(shadow = shadow),
    displayMedium = displayMedium.copy(shadow = shadow),
    displaySmall = displaySmall.copy(shadow = shadow),
    headlineLarge = headlineLarge.copy(shadow = shadow),
    headlineMedium = headlineMedium.copy(shadow = shadow),
    headlineSmall = headlineSmall.copy(shadow = shadow),
    titleLarge = titleLarge.copy(shadow = shadow),
    titleMedium = titleMedium.copy(shadow = shadow),
    titleSmall = titleSmall.copy(shadow = shadow),
    bodyLarge = bodyLarge.copy(shadow = shadow),
    bodyMedium = bodyMedium.copy(shadow = shadow),
    bodySmall = bodySmall.copy(shadow = shadow),
    labelLarge = labelLarge.copy(shadow = shadow),
    labelMedium = labelMedium.copy(shadow = shadow),
    labelSmall = labelSmall.copy(shadow = shadow),
)
