package dev.endlesssea.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
    background = Color(0xFF080A14),
    onBackground = Color(0xFFF1F4FA),
    surface = Color(0xFF0B0E1A),
    onSurface = Color(0xFFF1F4FA),
    surfaceVariant = Color(0xFF141830),
    onSurfaceVariant = Color(0xFFC2C9DA),
    surfaceContainerLowest = Color(0xFF070912),
    surfaceContainerLow = Color(0xFF0D1120),
    surfaceContainer = Color(0xFF111629),
    surfaceContainerHigh = Color(0xFF161C34),
    surfaceContainerHighest = Color(0xFF1D2442),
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
    animationsEnabled: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        AppPrefs.THEME_LIGHT -> false
        AppPrefs.THEME_DARK, AppPrefs.THEME_AMOLED -> true
        else -> isSystemInDarkTheme()
    }
    val amoled = themeMode == AppPrefs.THEME_AMOLED
    val context = LocalContext.current
    val baseScheme = when {
        amoled -> SeaAmoled
        dynamicColor && android.os.Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> SeaDark
        else -> SeaLight
    }.withPalette(AppPalettes.byId(paletteId), dark, amoled)

    val accented = applyAccentWithContrast(baseScheme, accentArgb, dark)
    val lift = (uiBrightness.coerceIn(0, 40)) / 100f
    val lifted = if (lift <= 0f || !dark || amoled) {
        accented
    } else {
        accented.copy(
            background = Color.White.copy(alpha = lift * 0.45f).compositeOver(accented.background),
            surface = Color.White.copy(alpha = lift * 0.75f).compositeOver(accented.surface),
            surfaceVariant = Color.White.copy(alpha = lift * 0.90f).compositeOver(accented.surfaceVariant),
            surfaceContainer = Color.White.copy(alpha = lift * 0.80f).compositeOver(accented.surfaceContainer),
            surfaceContainerHigh = Color.White.copy(alpha = lift * 0.90f).compositeOver(accented.surfaceContainerHigh),
        )
    }

    val accessible = enforceAccessibilityContrast(lifted)
    val family = runCatching { fontFamilyFor(fontId) }.getOrNull()
    val baseTypo = (if (family == null) Typography() else Typography().withFamily(family)).withHyphensOff()
    val haloDark = accessible.onSurface.luminance() > 0.5f
    val typography = if (!textOutline) {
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

    val sharedMotion = UiTuning.animations.collectAsState().value
    AppMotionProvider(animationsEnabled ?: sharedMotion) {
        MaterialTheme(colorScheme = accessible, typography = typography, content = content)
    }
}

private fun applyAccentWithContrast(colors: ColorScheme, accentArgb: Long, dark: Boolean): ColorScheme {
    if (accentArgb == 0L) return colors
    val rawAccent = Color(accentArgb).copy(alpha = 1f)
    val accent = readableAccent(
        rawAccent,
        listOf(colors.background, colors.surface, colors.surfaceContainer, colors.surfaceVariant),
        minRatio = 4.5,
    )
    val primaryContainerBase = accent.copy(alpha = if (dark) 0.26f else 0.18f).compositeOver(colors.surfaceContainerHigh)
    val secondaryBase = accent.copy(alpha = if (dark) 0.78f else 0.88f).compositeOver(colors.surface)
    val secondaryContainerBase = accent.copy(alpha = if (dark) 0.20f else 0.14f).compositeOver(colors.surfaceContainer)
    val tertiaryContainerBase = accent.copy(alpha = if (dark) 0.16f else 0.12f).compositeOver(colors.surfaceContainerLow)

    return colors.copy(
        primary = accent,
        onPrimary = contrastForeground(accent, colors.surface),
        primaryContainer = primaryContainerBase,
        onPrimaryContainer = ensureContrast(contrastForeground(primaryContainerBase, colors.surface), primaryContainerBase, 4.8),
        secondary = secondaryBase,
        onSecondary = contrastForeground(secondaryBase, colors.surface),
        secondaryContainer = secondaryContainerBase,
        onSecondaryContainer = ensureContrast(contrastForeground(secondaryContainerBase, colors.surface), secondaryContainerBase, 4.8),
        tertiary = accent,
        onTertiary = contrastForeground(accent, colors.surface),
        tertiaryContainer = tertiaryContainerBase,
        onTertiaryContainer = ensureContrast(contrastForeground(tertiaryContainerBase, colors.surface), tertiaryContainerBase, 4.8),
        surfaceTint = accent,
        inversePrimary = accent,
        outline = accent.copy(alpha = 0.45f).compositeOver(colors.outline),
    )
}

private fun enforceAccessibilityContrast(scheme: ColorScheme): ColorScheme {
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

    fun readableOnSurfaces(color: Color, minRatio: Double = 4.5): Color =
        Color(readableColor(color.copy(alpha = 1f).toArgb(), allSurfaces, minRatio))

    val primary = readableOnSurfaces(scheme.primary)
    val secondary = readableOnSurfaces(scheme.secondary)
    val tertiary = readableOnSurfaces(scheme.tertiary)
    return scheme.copy(
        primary = primary,
        onPrimary = contrastForeground(primary, scheme.surface),
        onPrimaryContainer = ensureContrast(scheme.onPrimaryContainer, scheme.primaryContainer, 4.8),
        secondary = secondary,
        onSecondary = contrastForeground(secondary, scheme.surface),
        onSecondaryContainer = ensureContrast(scheme.onSecondaryContainer, scheme.secondaryContainer, 4.8),
        tertiary = tertiary,
        onTertiary = contrastForeground(tertiary, scheme.surface),
        onTertiaryContainer = ensureContrast(scheme.onTertiaryContainer, scheme.tertiaryContainer, 4.8),
        onBackground = ensureContrast(scheme.onBackground, scheme.background, 7.0),
        onSurface = ensureContrast(scheme.onSurface, scheme.surface, 7.0),
        onSurfaceVariant = ensureContrast(scheme.onSurfaceVariant, scheme.surfaceVariant, 4.5),
        onError = contrastForeground(scheme.error, scheme.surface),
        onErrorContainer = ensureContrast(scheme.onErrorContainer, scheme.errorContainer, 4.8),
        inverseOnSurface = ensureContrast(scheme.inverseOnSurface, scheme.inverseSurface, 5.0),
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
