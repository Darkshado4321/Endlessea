package dev.endlesssea.app.max13f

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Chantier F (13) — TV, accessibilité, performance, matériaux visuels.
 * Logique PURE (aucun Android, aucune télémétrie, aucun contenu) :
 * télécommande/D-pad, contraste WCAG, budget GPU des matériaux
 * (liquid glass, verre dépoli, flou, reflets, néon, aurora, mesh,
 * AMOLED, grain), dimensionnement caches images, préchargement borné,
 * démarrage différé. Idées confrontées au code des références
 * étudiées — rien copié. Aucune mesure de performance n'est
 * prétendue : ce sont des garde-fous structurels, pas des benchmarks.
 */

// ---------------------------------------------------------------- TV

object TvRemoteLogic {

    enum class RemoteAction {
        UP, DOWN, LEFT, RIGHT, CONFIRM, BACK, MENU, INFO,
        PAGE_UP, PAGE_DOWN, ROW_PREV, ROW_NEXT,
        MEDIA_PLAY_PAUSE, MEDIA_STOP, MEDIA_NEXT, MEDIA_PREV,
        SEEK_BACK, SEEK_FORWARD, HOME_ROW, END_ROW, SEARCH, NONE,
    }

    // Codes Android KeyEvent, recopiés en constantes pures testables.
    fun classify(keyCode: Int): RemoteAction = when (keyCode) {
        19 -> RemoteAction.UP            // DPAD_UP
        20 -> RemoteAction.DOWN
        21 -> RemoteAction.LEFT
        22 -> RemoteAction.RIGHT
        23, 66, 160, 96 -> RemoteAction.CONFIRM // DPAD_CENTER/ENTER/NUMPAD_ENTER/BUTTON_A
        4, 111, 97 -> RemoteAction.BACK  // BACK/ESCAPE/BUTTON_B
        82 -> RemoteAction.MENU
        165 -> RemoteAction.INFO
        92 -> RemoteAction.PAGE_UP
        93 -> RemoteAction.PAGE_DOWN
        166 -> RemoteAction.ROW_PREV     // CHANNEL_DOWN -> rangée précédente
        167 -> RemoteAction.ROW_NEXT     // CHANNEL_UP
        85, 126, 127 -> RemoteAction.MEDIA_PLAY_PAUSE
        86 -> RemoteAction.MEDIA_STOP
        87 -> RemoteAction.MEDIA_NEXT
        88 -> RemoteAction.MEDIA_PREV
        89 -> RemoteAction.SEEK_BACK     // MEDIA_REWIND
        90 -> RemoteAction.SEEK_FORWARD  // MEDIA_FAST_FORWARD
        122 -> RemoteAction.HOME_ROW     // MOVE_HOME
        123 -> RemoteAction.END_ROW      // MOVE_END
        84 -> RemoteAction.SEARCH
        else -> RemoteAction.NONE
    }

    /** Saut de rangée (Channel +/-) dans une liste de rangées de tailles variables. */
    fun rowJump(rowSizes: List<Int>, currentFlatIndex: Int, deltaRows: Int): Int {
        val sizes = rowSizes.filter { it > 0 }
        if (sizes.isEmpty()) return 0
        val total = sizes.sum()
        val current = currentFlatIndex.coerceIn(0, total - 1)
        var row = 0
        var start = 0
        while (row < sizes.lastIndex && current >= start + sizes[row]) {
            start += sizes[row]; row++
        }
        val column = current - start
        val targetRow = (row + deltaRows).coerceIn(0, sizes.lastIndex)
        val targetStart = sizes.take(targetRow).sum()
        return targetStart + min(column, sizes[targetRow] - 1)
    }

    /**
     * Focus initial TV : mémorisé s'il existe encore, sinon premier
     * élément « actionnable » (reprise de lecture prioritaire), sinon 0.
     * Évite le focus perdu/invisible au premier appui D-pad.
     */
    fun initialFocusIndex(remembered: Int?, itemCount: Int, priorityIndices: List<Int>): Int {
        if (itemCount <= 0) return 0
        if (remembered != null && remembered in 0 until itemCount) return remembered
        return priorityIndices.firstOrNull { it in 0 until itemCount } ?: 0
    }

    /**
     * Inédit — « boussole D-pad » : position annoncée/affichée quand le
     * focus bouge (rangée/élément), pour ne jamais se perdre sur TV.
     */
    fun positionLabel(row: Int, rowCount: Int, indexInRow: Int, rowSize: Int): String {
        val r = (row + 1).coerceIn(1, max(1, rowCount))
        val i = (indexInRow + 1).coerceIn(1, max(1, rowSize))
        return "Rangée $r sur ${max(1, rowCount)}, élément $i sur ${max(1, rowSize)}"
    }

    /**
     * Inédit — « sonar de bord » : retour (annonce/vibration légère)
     * quand on pousse contre un bord, borné dans le temps pour ne pas
     * spammer TalkBack à chaque appui répété.
     */
    class EdgeFeedback(private val minIntervalMs: Long = 1_200L) {
        private var lastAtMs: Long = Long.MIN_VALUE / 2
        fun shouldSignal(atEdge: Boolean, nowMs: Long): Boolean {
            if (!atEdge) return false
            if (nowMs - lastAtMs < minIntervalMs) return false
            lastAtMs = nowMs
            return true
        }
    }

    /**
     * Appui long sur OK/Centre de la télécommande (menu contextuel sans
     * touche Menu, absente de beaucoup de télécommandes) : machine à
     * états pure. Les répétitions système ne redéclenchent pas ; un
     * déplacement D-pad annule ; le relâchement après déclenchement est
     * consommé pour ne pas aussi valider l'élément.
     */
    class CenterLongPress(private val thresholdMs: Long = 450L) {
        private var downAtMs: Long = -1L
        private var fired: Boolean = false
        fun onDown(nowMs: Long, repeatCount: Int): Boolean {
            if (repeatCount > 0) {
                if (!fired && downAtMs >= 0 && nowMs - downAtMs >= thresholdMs) {
                    fired = true; return true
                }
                return false
            }
            downAtMs = nowMs; fired = false; return false
        }
        /** true = relâchement à consommer (long déjà déclenché). */
        fun onUp(nowMs: Long): Boolean {
            val consume = fired || (downAtMs >= 0 && nowMs - downAtMs >= thresholdMs)
            downAtMs = -1L; fired = false
            return consume
        }
        fun onMove() { downAtMs = -1L; fired = false }
        val isArmed: Boolean get() = downAtMs >= 0
    }
}

// ------------------------------------------------------- Accessibilité

object A11yLogic {

    /** Luminance relative WCAG 2.x depuis des composantes sRGB 0..1. */
    fun relativeLuminance(r: Float, g: Float, b: Float): Float {
        fun lin(c: Float): Float {
            val v = c.coerceIn(0f, 1f)
            return if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * lin(r) + 0.7152f * lin(g) + 0.0722f * lin(b)
    }

    fun contrastRatio(lumA: Float, lumB: Float): Float {
        val hi = max(lumA, lumB); val lo = min(lumA, lumB)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    /**
     * Pire cas du verre : le fond derrière est inconnu (affiche claire
     * ou sombre). Luminance composite = scrim*surface + (1-scrim)*fond,
     * évaluée aux deux extrêmes du fond ; on garde le pire ratio.
     */
    fun worstCaseGlassContrast(
        textLuminance: Float, surfaceLuminance: Float, scrimAlpha: Float,
    ): Float {
        val a = scrimAlpha.coerceIn(0f, 1f)
        val overBlack = a * surfaceLuminance
        val overWhite = a * surfaceLuminance + (1f - a) * 1f
        return min(
            contrastRatio(textLuminance, overBlack),
            contrastRatio(textLuminance, overWhite),
        )
    }

    /** Alpha minimal du voile pour atteindre [target] dans le pire cas (recherche bornée). */
    fun minScrimAlphaForContrast(
        textLuminance: Float, surfaceLuminance: Float, target: Float = 4.5f,
    ): Float {
        if (worstCaseGlassContrast(textLuminance, surfaceLuminance, 0f) >= target) return 0f
        var lo = 0f; var hi = 1f
        repeat(24) {
            val mid = (lo + hi) / 2f
            if (worstCaseGlassContrast(textLuminance, surfaceLuminance, mid) >= target) hi = mid else lo = mid
        }
        return hi
    }

    /** Cible tactile/focusable : 48 dp minimum (WCAG/Material), plus sur TV. */
    fun minTargetDp(isTelevision: Boolean): Int = if (isTelevision) 56 else 48

    fun targetOk(widthDp: Float, heightDp: Float, isTelevision: Boolean): Boolean {
        val m = minTargetDp(isTelevision).toFloat()
        return widthDp >= m && heightDp >= m
    }

    /**
     * Échelle de texte bornée : honorer le réglage système sans casser
     * les rangées TV (plafond plus bas à distance de canapé, où la
     * densité est déjà pensée grande).
     */
    fun boundedFontScale(systemScale: Float, isTelevision: Boolean): Float {
        val s = if (systemScale.isFinite() && systemScale > 0f) systemScale else 1f
        return s.coerceIn(0.85f, if (isTelevision) 1.3f else 2f)
    }

    /** Libellé TalkBack sans doublon (titre répété dans le sous-titre, espaces). */
    fun dedupeLabel(parts: List<String?>): String {
        val seen = HashSet<String>()
        return parts.mapNotNull { it?.trim()?.takeIf { p -> p.isNotEmpty() } }
            .filter { seen.add(it.lowercase()) }
            .joinToString(", ")
    }

    /** Annonce de progression bornée : seulement aux franchissements de quart. */
    class ProgressAnnouncer {
        private var lastQuartile: Int = -1
        fun shouldAnnounce(percent: Int): Boolean {
            val q = (percent.coerceIn(0, 100) / 25).coerceIn(0, 4)
            if (q == lastQuartile) return false
            lastQuartile = q
            return true
        }
        fun reset() { lastQuartile = -1 }
    }
}

// ------------------------------------------------- Matériaux / budget GPU

/**
 * Budget des matériaux visuels. Défauts constatés avant ce chantier :
 * verre = jusqu'à 5 couches plein-surface empilées par carte (overdraw),
 * voile haut à 0,30 sans plancher de contraste (texte illisible sur
 * affiche claire), liquide = 3 animations infinies plein écran même sur
 * box TV faible, flou plein écran jusqu'à 32 dp, flou silencieusement
 * absent avant Android 12 alors que la translucidité restait, grain
 * régénéré à chaque dessin. Ici : paliers explicites, replis automatiques.
 */
object MaterialBudgetLogic {

    enum class Tier { FULL, REDUCED, MINIMAL }

    data class Budget(
        val tier: Tier,
        /** Couches de fond empilées autorisées par surface de verre. */
        val glassLayers: Int,
        /** Plancher d'opacité du voile (lisibilité pire cas). */
        val scrimFloorTop: Float,
        val scrimFloorBottom: Float,
        val specularAllowed: Boolean,
        val tintLayerAllowed: Boolean,
        /** Rayon de flou maximal (dp) ; 0 = pas de flou, surface opaque. */
        val blurCapDp: Int,
        val liquidAnimated: Boolean,
        val liquidStrengthCap: Float,
        val bloomAllowed: Boolean,
        val auroraAnimated: Boolean,
        val meshBlobs: Int,
        val grainDensityCap: Int,
        /** Halo néon/reflets décoratifs animés autorisés. */
        val glowAnimated: Boolean,
    )

    fun resolve(
        isTelevision: Boolean,
        lowRamDevice: Boolean,
        powerSave: Boolean,
        reducedMotion: Boolean,
        sdkInt: Int,
        memoryClassMb: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
    ): Budget {
        val megapixels = (screenWidthPx.toLong() * screenHeightPx) / 1_000_000.0
        val tier = when {
            lowRamDevice || memoryClassMb in 1..128 -> Tier.MINIMAL
            powerSave -> Tier.REDUCED
            // TV : GPU souvent faible malgré le 1080p/4K ; on garde le
            // verre mais on borne animation plein écran et couches.
            isTelevision && (memoryClassMb in 1..256 || megapixels > 4.0) -> Tier.REDUCED
            isTelevision -> Tier.REDUCED
            megapixels > 6.0 && memoryClassMb in 1..256 -> Tier.REDUCED
            else -> Tier.FULL
        }
        val blurSupported = sdkInt >= 31
        return when (tier) {
            Tier.FULL -> Budget(
                tier, glassLayers = 5,
                scrimFloorTop = 0.42f, scrimFloorBottom = 0.66f,
                specularAllowed = true, tintLayerAllowed = true,
                blurCapDp = if (blurSupported) 24 else 0,
                liquidAnimated = !reducedMotion, liquidStrengthCap = 1f,
                bloomAllowed = true, auroraAnimated = !reducedMotion,
                meshBlobs = 4, grainDensityCap = 1400, glowAnimated = !reducedMotion,
            )
            Tier.REDUCED -> Budget(
                tier, glassLayers = 3,
                scrimFloorTop = 0.55f, scrimFloorBottom = 0.78f,
                specularAllowed = true, tintLayerAllowed = false,
                blurCapDp = if (blurSupported) 12 else 0,
                // Liquide figé (halos statiques) : l'identité visuelle
                // reste, le redessin plein écran permanent disparaît.
                liquidAnimated = false, liquidStrengthCap = 0.7f,
                bloomAllowed = false, auroraAnimated = false,
                meshBlobs = 3, grainDensityCap = 700, glowAnimated = false,
            )
            Tier.MINIMAL -> Budget(
                tier, glassLayers = 1,
                scrimFloorTop = 0.88f, scrimFloorBottom = 0.94f,
                specularAllowed = false, tintLayerAllowed = false,
                blurCapDp = 0,
                liquidAnimated = false, liquidStrengthCap = 0.35f,
                bloomAllowed = false, auroraAnimated = false,
                meshBlobs = 2, grainDensityCap = 0, glowAnimated = false,
            )
        }
    }

    /** Estimation d'overdraw d'une surface (couches × surface), pour arbitrer. */
    fun overdrawLayers(budget: Budget, hasTint: Boolean): Int =
        min(budget.glassLayers, 2 + (if (hasTint && budget.tintLayerAllowed) 1 else 0) +
            (if (budget.specularAllowed) 2 else 0))

    fun cappedBlurDp(requestedDp: Int, budget: Budget): Int =
        requestedDp.coerceIn(0, budget.blurCapDp)

    fun cappedLiquidStrength(requestedPercent: Int, budget: Budget): Float =
        (requestedPercent.coerceIn(0, 100) / 100f).coerceAtMost(budget.liquidStrengthCap)
}

// ------------------------------------------------------------ Performance

object PerfLogic {

    data class ImageCaches(val memoryBytes: Long, val diskBytes: Long)

    /**
     * Caches images dimensionnés par l'appareil (avant : 32 Mo mémoire /
     * 512 Mo disque fixes — trop pour une box TV 8 Go, peu pour un
     * téléphone haut de gamme). Bornés des deux côtés, jamais illimités.
     */
    fun imageCaches(
        memoryClassMb: Int, lowRamDevice: Boolean, isTelevision: Boolean,
        freeDiskBytes: Long,
    ): ImageCaches {
        val memMb = when {
            lowRamDevice -> 12
            memoryClassMb <= 0 -> 24
            else -> (memoryClassMb / 6).coerceIn(16, 96)
        }
        val diskCap = when {
            lowRamDevice -> 96L * 1024 * 1024
            isTelevision -> 192L * 1024 * 1024
            else -> 384L * 1024 * 1024
        }
        val disk = if (freeDiskBytes > 0) {
            min(diskCap, max(32L * 1024 * 1024, freeDiskBytes / 20))
        } else diskCap
        return ImageCaches(memMb.toLong() * 1024 * 1024, disk)
    }

    /** Décodage borné selon palier : TV/faible RAM = affiches plus légères. */
    fun decodeCapPx(tier: MaterialBudgetLogic.Tier, dataSaver: Boolean): Int = when {
        dataSaver -> 720
        tier == MaterialBudgetLogic.Tier.MINIMAL -> 800
        tier == MaterialBudgetLogic.Tier.REDUCED -> 1200
        else -> 1600
    }

    /**
     * Fenêtre de préchargement d'une rangée/grille : visible + avance
     * dans le sens du défilement, bornée en nombre (jamais toute la
     * liste, jamais en arrière au-delà d'un écran).
     */
    fun prefetchWindow(
        firstVisible: Int, lastVisible: Int, itemCount: Int,
        scrollingForward: Boolean, maxExtra: Int = 12,
    ): IntRange {
        if (itemCount <= 0) return IntRange.EMPTY
        val first = firstVisible.coerceIn(0, itemCount - 1)
        val last = lastVisible.coerceIn(first, itemCount - 1)
        val extra = maxExtra.coerceIn(0, 24)
        return if (scrollingForward) {
            first..min(itemCount - 1, last + extra)
        } else {
            max(0, first - extra)..last
        }
    }

    enum class StartupPhase { CRITICAL, FIRST_FRAME, IDLE }

    data class StartupTask(val name: String, val phase: StartupPhase, val estimatedMs: Int)

    /**
     * Plan de démarrage : seul le critique bloque le premier écran ;
     * le reste est différé après première frame / en idle, avec budget.
     * (Classification structurelle, aucune durée mesurée prétendue.)
     */
    fun startupPlan(tasks: List<StartupTask>, criticalBudgetMs: Int = 120): List<StartupTask> {
        var spent = 0
        return tasks.map { task ->
            if (task.phase == StartupPhase.CRITICAL) {
                spent += task.estimatedMs.coerceAtLeast(0)
                if (spent > criticalBudgetMs) task.copy(phase = StartupPhase.FIRST_FRAME) else task
            } else task
        }
    }

    /** Clé Lazy stable + type de contenu : évite recompositions/recyclages croisés. */
    fun contentType(kind: String, variant: String?): String =
        kind.trim().lowercase() + ":" + (variant?.trim()?.lowercase()?.ifEmpty { "default" } ?: "default")
}
