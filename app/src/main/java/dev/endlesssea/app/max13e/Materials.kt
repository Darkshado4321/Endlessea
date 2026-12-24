package dev.endlesssea.app.max13e

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Chantier 13-E — matériaux visuels (demande Lea : « les liquides, glass,
 * etc. aussi »).
 *
 * Un matériau n'est pas un nouveau moteur de rendu : c'est un **faisceau
 * nommé de réglages réels déjà consommés** par le rendu existant
 * (verre `Glass.kt`, fond liquide, halos). Appliquer un matériau écrit
 * ces préférences existantes — aucun réglage fantôme, aucune clé nouvelle,
 * les curseurs fins restent maîtres après application (comme les presets
 * d'interface : modifier un axe = « personnalisé »).
 *
 * Chaque matériau déclare honnêtement son coût GPU estimé et son risque
 * de lisibilité, calculés depuis ses propres valeurs ([MaterialCost]),
 * et les garde-fous ([MaterialGuard]) produisent une variante repliée
 * pour la performance, le contraste et le mouvement réduit — jamais
 * appliquée en silence : l'aperçu avant/après la montre d'abord.
 */
data class MaterialSnapshot(
    val glassEnabled: Boolean = true,
    /** Reflet « goutte/lentille » du verre liquide, 0..100. */
    val liquid: Int = 40,
    /** Voile clair du verre, 0..30 (consommé par Glass). */
    val glassOverlay: Int = 12,
    /** Assombrissement de lisibilité du verre, 0..100 (consommé par Glass). */
    val glassScrim: Int = 25,
    /** Flou de l'image/fond d'arrière-plan, 0..25 dp. */
    val bgBlur: Int = 0,
    /** Diffusion des halos, multiplicateur 0..5 (1 = défaut historique). */
    val blurMultiplier: Float = 1f,
    /** Intensité des halos/lueurs, multiplicateur. */
    val glowMultiplier: Float = 1f,
    val bloom: Boolean = false,
    val grain: Boolean = false,
    /** Force des bordures/liserés. */
    val borderStrength: Int = 18,
    val translucentNav: Boolean = true,
    val animations: Boolean = true,
) {
    fun coerced(): MaterialSnapshot = copy(
        liquid = liquid.coerceIn(0, 100),
        glassOverlay = glassOverlay.coerceIn(0, 30),
        glassScrim = glassScrim.coerceIn(0, 100),
        bgBlur = bgBlur.coerceIn(0, 25),
        blurMultiplier = blurMultiplier.coerceIn(0f, 5f),
        glowMultiplier = glowMultiplier.coerceIn(0f, 3f),
        borderStrength = borderStrength.coerceIn(0, 60),
    )
}

data class MaterialPreset(
    val id: String,
    val name: String,
    val description: String,
    /** Surfaces où le matériau se voit le plus (navigation, cartes…). */
    val surfaces: String,
    val snapshot: MaterialSnapshot,
    /** Fond d'atelier associé (famille background), null = ne pas toucher. */
    val backgroundStyle: String? = null,
    /** Surface associée (famille surface), null = ne pas toucher. */
    val surfaceStyle: String? = null,
)

object Materials {
    val all: List<MaterialPreset> = listOf(
        MaterialPreset(
            id = "liquide",
            name = "Liquide",
            description = "Verre liquide marqué : reflet goutte, halos diffus, fond aurora.",
            surfaces = "Navigation, cartes, menus, fiche",
            snapshot = MaterialSnapshot(
                glassEnabled = true, liquid = 70, glassOverlay = 16, glassScrim = 28,
                bgBlur = 6, blurMultiplier = 1.4f, glowMultiplier = 1.2f,
                bloom = true, grain = false, borderStrength = 20,
                translucentNav = true, animations = true,
            ),
            backgroundStyle = "aurora", surfaceStyle = "glass",
        ),
        MaterialPreset(
            id = "depoli",
            name = "Dépoli calme",
            description = "Verre dépoli discret : flou doux, reflet faible, lisibilité d'abord.",
            surfaces = "Cartes, menus, paramètres",
            snapshot = MaterialSnapshot(
                glassEnabled = true, liquid = 18, glassOverlay = 10, glassScrim = 38,
                bgBlur = 12, blurMultiplier = 0.8f, glowMultiplier = 0.7f,
                bloom = false, grain = false, borderStrength = 14,
                translucentNav = true, animations = true,
            ),
            backgroundStyle = "mesh", surfaceStyle = "endless_sea",
        ),
        MaterialPreset(
            id = "neon",
            name = "Néon",
            description = "Lueurs fortes et liserés lumineux sur fond sombre. Spectaculaire, coûteux.",
            surfaces = "Navigation, cartes, lecteur (halos)",
            snapshot = MaterialSnapshot(
                glassEnabled = true, liquid = 55, glassOverlay = 8, glassScrim = 18,
                bgBlur = 4, blurMultiplier = 1.8f, glowMultiplier = 2.2f,
                bloom = true, grain = false, borderStrength = 34,
                translucentNav = true, animations = true,
            ),
            backgroundStyle = "cover_halo", surfaceStyle = "glass",
        ),
        MaterialPreset(
            id = "aurora",
            name = "Aurora",
            description = "Dégradés aurora derrière un verre léger, grain de film discret.",
            surfaces = "Fond, accueil, fiche",
            snapshot = MaterialSnapshot(
                glassEnabled = true, liquid = 35, glassOverlay = 14, glassScrim = 30,
                bgBlur = 8, blurMultiplier = 1.2f, glowMultiplier = 1.0f,
                bloom = true, grain = true, borderStrength = 16,
                translucentNav = true, animations = true,
            ),
            backgroundStyle = "aurora", surfaceStyle = "endless_sea",
        ),
        MaterialPreset(
            id = "amoled",
            name = "AMOLED pur",
            description = "Noir pur, aucun halo : batterie et contraste maximal sur OLED.",
            surfaces = "Partout, surtout fond et navigation",
            snapshot = MaterialSnapshot(
                glassEnabled = false, liquid = 0, glassOverlay = 0, glassScrim = 0,
                bgBlur = 0, blurMultiplier = 0f, glowMultiplier = 0f,
                bloom = false, grain = false, borderStrength = 10,
                translucentNav = false, animations = true,
            ),
            backgroundStyle = "amoled", surfaceStyle = "amoled",
        ),
        MaterialPreset(
            id = "lisible",
            name = "Lisible (contraste)",
            description = "Surfaces presque opaques, bordures nettes, aucun reflet : texte d'abord.",
            surfaces = "Menus, paramètres, fiches, lecteur",
            snapshot = MaterialSnapshot(
                glassEnabled = true, liquid = 0, glassOverlay = 4, glassScrim = 72,
                bgBlur = 16, blurMultiplier = 0.4f, glowMultiplier = 0.3f,
                bloom = false, grain = false, borderStrength = 30,
                translucentNav = false, animations = true,
            ),
            backgroundStyle = "plain", surfaceStyle = "minimal",
        ),
        MaterialPreset(
            id = "eco",
            name = "Éco (performance)",
            description = "Aucun flou ni halo animé : le plus léger pour les appareils modestes.",
            surfaces = "Partout",
            snapshot = MaterialSnapshot(
                glassEnabled = false, liquid = 0, glassOverlay = 0, glassScrim = 0,
                bgBlur = 0, blurMultiplier = 0f, glowMultiplier = 0f,
                bloom = false, grain = false, borderStrength = 14,
                translucentNav = false, animations = false,
            ),
            backgroundStyle = "plain", surfaceStyle = "compact",
        ),
    )

    fun byId(id: String?): MaterialPreset? = all.firstOrNull { it.id == id }

    /** Matériau dont l'état courant est exactement celui-ci, sinon null (« personnalisé »). */
    fun matching(current: MaterialSnapshot): MaterialPreset? =
        all.firstOrNull { it.snapshot.coerced() == current.coerced() }
}

/** Coût et lisibilité estimés d'un matériau, dérivés de ses valeurs. */
data class MaterialCost(
    /** 0 (gratuit).. 100 (très coûteux) : flou plein écran + halos + reflets. */
    val gpu: Int,
    /** 0 (texte noyé).. 100 (texte net) : scrim + bordures - reflets. */
    val readability: Int,
) {
    val gpuLabel: String
        get() = when {
            gpu < 15 -> "Très léger"
            gpu < 40 -> "Léger"
            gpu < 65 -> "Modéré"
            else -> "Coûteux (GPU/batterie)"
        }
    val readabilityLabel: String
        get() = when {
            readability >= 75 -> "Excellente"
            readability >= 55 -> "Bonne"
            readability >= 35 -> "Moyenne — texte sur fond chargé"
            else -> "Faible — risque de texte illisible"
        }
}

object MaterialCosting {
    fun of(s: MaterialSnapshot): MaterialCost {
        val v = s.coerced()
        if (!v.glassEnabled && v.liquid == 0 && v.bgBlur == 0 && !v.bloom) {
            return MaterialCost(gpu = 2, readability = 95)
        }
        // Le flou plein écran domine le coût, puis les halos diffusés
        // (rayon élargi = plus de pixels), le reflet liquide et le bloom.
        val gpu = (
            v.bgBlur * 2.2 +
                (if (v.glassEnabled) 14.0 else 0.0) +
                v.liquid * 0.22 +
                v.blurMultiplier * 7.0 +
                v.glowMultiplier * 5.0 +
                (if (v.bloom) 10.0 else 0.0) +
                (if (v.grain) 4.0 else 0.0) +
                (if (v.translucentNav) 6.0 else 0.0)
            ).toInt().coerceIn(0, 100)
        // Le scrim assombrit derrière le texte (lisibilité +), le voile
        // clair et le reflet la diluent, les bordures aident à séparer.
        val readability = (
            42 + v.glassScrim * 0.55 + v.borderStrength * 0.35 -
                v.glassOverlay * 0.7 - v.liquid * 0.18 -
                (if (v.grain) 4.0 else 0.0)
            ).toInt().coerceIn(0, 100)
        return MaterialCost(gpu, readability)
    }
}

enum class MaterialFallback { PERFORMANCE, CONTRAST, REDUCED_MOTION }

object MaterialGuard {
    /**
     * Variante repliée d'un matériau. Toujours montrée en aperçu avant
     * application ; ne modifie jamais l'état en silence.
     */
    fun fallback(s: MaterialSnapshot, kind: MaterialFallback): MaterialSnapshot {
        val v = s.coerced()
        return when (kind) {
            MaterialFallback.PERFORMANCE -> v.copy(
                liquid = min(v.liquid, 15),
                bgBlur = min(v.bgBlur, 4),
                blurMultiplier = min(v.blurMultiplier, 0.6f),
                glowMultiplier = min(v.glowMultiplier, 0.6f),
                bloom = false, grain = false, translucentNav = false,
            )
            MaterialFallback.CONTRAST -> v.copy(
                liquid = 0,
                glassOverlay = min(v.glassOverlay, 4),
                glassScrim = max(v.glassScrim, 70),
                bgBlur = max(v.bgBlur, 14),
                glowMultiplier = min(v.glowMultiplier, 0.3f),
                bloom = false, grain = false,
                borderStrength = max(v.borderStrength, 28),
                translucentNav = false,
            )
            MaterialFallback.REDUCED_MOTION -> v.copy(animations = false)
        }.coerced()
    }

    /** Avertissements honnêtes pour l'aperçu (vide = rien à signaler). */
    fun warnings(s: MaterialSnapshot): List<String> {
        val cost = MaterialCosting.of(s)
        return buildList {
            if (cost.gpu >= 65) add("Coût GPU élevé : flou et halos peuvent saccader sur un appareil modeste et consommer de la batterie.")
            if (cost.readability < 35) add("Lisibilité faible : le texte peut se perdre sur les affiches claires. Le repli contraste corrige cela.")
            if (s.glassEnabled && s.glassScrim < 15 && s.liquid > 50) {
                add("Reflet fort sans assombrissement : joli sur fond sombre, risqué sur fond clair.")
            }
            if (!s.animations) add("Animations coupées par ce matériau (mouvement réduit).")
        }
    }
}

/** Une ligne de diff avant/après, lisible par l'utilisateur. */
data class MaterialDiffLine(val label: String, val before: String, val after: String)

object MaterialDiff {
    fun between(before: MaterialSnapshot, after: MaterialSnapshot): List<MaterialDiffLine> {
        val a = before.coerced(); val b = after.coerced()
        fun onOff(v: Boolean) = if (v) "oui" else "non"
        return buildList {
            if (a.glassEnabled != b.glassEnabled) add(MaterialDiffLine("Verre", onOff(a.glassEnabled), onOff(b.glassEnabled)))
            if (a.liquid != b.liquid) add(MaterialDiffLine("Reflet liquide", "${a.liquid} %", "${b.liquid} %"))
            if (a.glassOverlay != b.glassOverlay) add(MaterialDiffLine("Voile du verre", "${a.glassOverlay} %", "${b.glassOverlay} %"))
            if (a.glassScrim != b.glassScrim) add(MaterialDiffLine("Assombrissement lisibilité", "${a.glassScrim} %", "${b.glassScrim} %"))
            if (a.bgBlur != b.bgBlur) add(MaterialDiffLine("Flou du fond", "${a.bgBlur} dp", "${b.bgBlur} dp"))
            if (a.blurMultiplier != b.blurMultiplier) add(MaterialDiffLine("Diffusion des halos", "×${a.blurMultiplier}", "×${b.blurMultiplier}"))
            if (a.glowMultiplier != b.glowMultiplier) add(MaterialDiffLine("Lueur", "×${a.glowMultiplier}", "×${b.glowMultiplier}"))
            if (a.bloom != b.bloom) add(MaterialDiffLine("Bloom", onOff(a.bloom), onOff(b.bloom)))
            if (a.grain != b.grain) add(MaterialDiffLine("Grain de film", onOff(a.grain), onOff(b.grain)))
            if (a.borderStrength != b.borderStrength) add(MaterialDiffLine("Bordures", "${a.borderStrength}", "${b.borderStrength}"))
            if (a.translucentNav != b.translucentNav) add(MaterialDiffLine("Navigation translucide", onOff(a.translucentNav), onOff(b.translucentNav)))
            if (a.animations != b.animations) add(MaterialDiffLine("Animations", onOff(a.animations), onOff(b.animations)))
        }
    }
}

/** Contraste WCAG entre deux couleurs ARGB (texte sur surface en verre). */
object ContrastMath {
    private fun channel(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(argb: Long): Double {
        val r = channel(((argb shr 16) and 0xFF).toInt())
        val g = channel(((argb shr 8) and 0xFF).toInt())
        val b = channel((argb and 0xFF).toInt())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** Ratio 1..21 ; ≥ 4,5 = texte normal AA, ≥ 7 = AAA. */
    fun ratio(foregroundArgb: Long, backgroundArgb: Long): Double {
        val l1 = luminance(foregroundArgb); val l2 = luminance(backgroundArgb)
        val hi = max(l1, l2); val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    /**
     * Surface en verre effective : fond chargé assombri par le scrim et
     * éclairci par le voile, puis ratio du texte blanc dessus. Sert à
     * prouver qu'un matériau « lisible » l'est vraiment sur affiche claire.
     */
    fun whiteTextRatioOnGlass(backdropArgb: Long, glassOverlay: Int, glassScrim: Int): Double {
        fun mix(channelValue: Int): Int {
            val scrimmed = channelValue * (1.0 - glassScrim.coerceIn(0, 100) / 100.0)
            val veiled = scrimmed + (255.0 - scrimmed) * (glassOverlay.coerceIn(0, 30) / 100.0)
            return veiled.toInt().coerceIn(0, 255)
        }
        val r = mix(((backdropArgb shr 16) and 0xFF).toInt())
        val g = mix(((backdropArgb shr 8) and 0xFF).toInt())
        val b = mix((backdropArgb and 0xFF).toInt())
        val effective = (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
        return ratio(0xFFFFFFFFL, effective)
    }
}
