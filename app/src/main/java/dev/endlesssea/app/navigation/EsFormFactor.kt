package dev.endlesssea.app.navigation

import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/**
 * ES-160 / ES-162 — facteur de forme unique (TV, tablette, pliable,
 * téléphone), calculé une fois à la racine et consommé par la navigation
 * et les surfaces. Idée vérifiée dans le code des références
 * (détection leanback + rail latéral + focus D-pad) et la référence /
 * la référence (WindowSizeClass, deux panneaux en Expanded) ; réimplémentation
 * originale, aucun code copié.
 *
 * Règles :
 * - TV = mode UI télévision, OU leanback sans écran tactile (certaines
 *   box Android ne déclarent pas le mode UI TV). Un téléphone/tablette
 *   tactile n'est jamais classé TV même s'il annonce leanback.
 * - Sur TV, la navigation est toujours le rail gauche : les variantes
 *   basse/haute/tiroir supposent le tactile et rendent le D-pad pénible.
 *   Le réglage utilisateur n'est pas modifié ; il redevient effectif sur
 *   un écran non-TV (aucune migration de données).
 * - Tablette/pliable : le choix utilisateur reste respecté (tranche 2 :
 *   le rail n'est plus imposé dès 600 dp) ; seuls les plafonds de largeur
 *   et les deux panneaux en Expanded changent.
 */
data class EsFormFactor(
    val isTelevision: Boolean,
    val widthDp: Int,
    val heightDp: Int,
    val widthClass: WindowWidthSizeClass,
    val heightClass: WindowHeightSizeClass,
    /** Écran tactile réel (faketouch seul ne compte pas). */
    val hasTouchscreen: Boolean,
    /** Clavier matériel, D-pad ou trackball déclarés par la configuration. */
    val hasDirectionalInput: Boolean,
) {
    val isExpandedWidth: Boolean get() = widthClass == WindowWidthSizeClass.Expanded
    val isMediumWidth: Boolean get() = widthClass == WindowWidthSizeClass.Medium
    val isCompactWidth: Boolean get() = widthClass == WindowWidthSizeClass.Compact

    /** Deux panneaux sûrs (fiche, réglages plafonnés) dès Expanded. */
    val twoPane: Boolean get() = isExpandedWidth || isTelevision

    /**
     * Plafond de largeur des colonnes de lecture/réglages : jamais une
     * colonne téléphone étirée sur 1280 dp. Null = pleine largeur
     * (téléphone, inchangé).
     */
    val readingColumnMaxDp: Int?
        get() = when {
            isTelevision -> 880
            isExpandedWidth -> 760
            isMediumWidth -> 680
            else -> null
        }

    /** Marge de sécurité overscan TV (dp), 0 hors TV. */
    val tvOverscanDp: Int get() = if (isTelevision) 24 else 0

    /** Échelle de focus des cartes (1 = aucun zoom, mouvement réduit). */
    fun focusScale(motionEnabled: Boolean): Float = when {
        !motionEnabled -> 1f
        isTelevision -> 1.06f
        else -> 1.03f
    }

    companion object {
        val Phone = EsFormFactor(
            isTelevision = false,
            widthDp = 400,
            heightDp = 800,
            widthClass = WindowWidthSizeClass.Compact,
            heightClass = WindowHeightSizeClass.Medium,
            hasTouchscreen = true,
            hasDirectionalInput = false,
        )

        /** Classification TV pure, testable sans Android. */
        fun isTelevision(
            uiModeType: Int,
            hasLeanback: Boolean,
            hasTouchscreen: Boolean,
        ): Boolean =
            uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
                (hasLeanback && !hasTouchscreen)

        /** Bornes officielles WindowSizeClass (largeur 600/840, hauteur 480/900). */
        fun widthClassOf(widthDp: Int): WindowWidthSizeClass = when {
            widthDp < 600 -> WindowWidthSizeClass.Compact
            widthDp < 840 -> WindowWidthSizeClass.Medium
            else -> WindowWidthSizeClass.Expanded
        }

        fun heightClassOf(heightDp: Int): WindowHeightSizeClass = when {
            heightDp < 480 -> WindowHeightSizeClass.Compact
            heightDp < 900 -> WindowHeightSizeClass.Medium
            else -> WindowHeightSizeClass.Expanded
        }

        fun resolve(
            uiModeType: Int,
            hasLeanback: Boolean,
            hasTouchscreen: Boolean,
            hasDirectionalInput: Boolean,
            widthDp: Int,
            heightDp: Int,
        ): EsFormFactor {
            val w = widthDp.coerceAtLeast(1)
            val h = heightDp.coerceAtLeast(1)
            return EsFormFactor(
                isTelevision = isTelevision(uiModeType, hasLeanback, hasTouchscreen),
                widthDp = w,
                heightDp = h,
                widthClass = widthClassOf(w),
                heightClass = heightClassOf(h),
                hasTouchscreen = hasTouchscreen,
                hasDirectionalInput = hasDirectionalInput,
            )
        }

        /**
         * Emplacement effectif de la navigation : TV => rail (D-pad),
         * sinon le choix utilisateur inchangé.
         */
        fun effectivePlacement(formFactor: EsFormFactor, chosen: NavPlacement): NavPlacement =
            if (formFactor.isTelevision) NavPlacement.RAIL else chosen
    }
}

val LocalEsFormFactor = staticCompositionLocalOf { EsFormFactor.Phone }

/**
 * Fournit [LocalEsFormFactor] depuis la configuration courante (recalculé
 * au redimensionnement / dépliage, `configChanges` déjà déclarés dans le
 * manifeste) et la [WindowSizeClass] officielle correspondante.
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun EsFormFactorProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val formFactor = remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        configuration.uiMode,
        configuration.keyboard,
        configuration.navigation,
        configuration.touchscreen,
    ) {
        val pm = context.packageManager
        val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val hasTouchscreen = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) ||
            configuration.touchscreen == Configuration.TOUCHSCREEN_FINGER
        val directional = configuration.navigation == Configuration.NAVIGATION_DPAD ||
            configuration.navigation == Configuration.NAVIGATION_TRACKBALL ||
            configuration.keyboard == Configuration.KEYBOARD_QWERTY ||
            configuration.keyboard == Configuration.KEYBOARD_12KEY
        // WindowSizeClass officielle (dépendance déjà présente, inutilisée
        // jusqu'ici) : source de vérité des classes, bornes identiques à
        // widthClassOf/heightClassOf ci-dessus (testées en logique pure).
        val windowSizeClass = WindowSizeClass.calculateFromSize(
            DpSize(
                configuration.screenWidthDp.coerceAtLeast(1).dp,
                configuration.screenHeightDp.coerceAtLeast(1).dp,
            ),
        )
        EsFormFactor.resolve(
            uiModeType = configuration.uiMode and Configuration.UI_MODE_TYPE_MASK,
            hasLeanback = hasLeanback,
            hasTouchscreen = hasTouchscreen,
            hasDirectionalInput = directional,
            widthDp = configuration.screenWidthDp,
            heightDp = configuration.screenHeightDp,
        ).copy(
            widthClass = windowSizeClass.widthSizeClass,
            heightClass = windowSizeClass.heightSizeClass,
        )
    }
    CompositionLocalProvider(LocalEsFormFactor provides formFactor, content = content)
}
