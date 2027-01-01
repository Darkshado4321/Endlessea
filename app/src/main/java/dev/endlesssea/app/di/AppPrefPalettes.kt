package dev.endlesssea.app.di

/**
 * Palettes de couleurs, variantes de verre, thèmes lecteur et styles de cartes
 * extraits de [AppPrefs] pour garder la classe de préférences lisible.
 */
object AppPrefPalettes {

    /**
     * Variantes « tout teinté » pour le verre (§24) : couleurs PROFONDES et
     * désaturées — un verre tout bleu/vert/rouge DOIT rester lisible.
     * (Versus ACCENTS qui sont des pastels de bordure.)
     */
    val GLASS_VARIANTS = linkedMapOf(
        "ocean"      to 0xFF0E5D7EL,
        "emeraude"   to 0xFF0F6B4AL,
        "rubis"      to 0xFF8C2B3EL,
        "amethyste"  to 0xFF5B3E8CL,
        "ambre"      to 0xFF9C5B12L,
        "ardoise"    to 0xFF3C4B5CL,
        // §couleurs : palette étendue (teintes profondes — lisibilité préservée)
        "saphir"     to 0xFF21407BL,
        "lagune"     to 0xFF0F6E78L,
        "fuchsia"    to 0xFF7A2563L,
        "bordeaux"   to 0xFF6B1F31L,
        "foret"      to 0xFF1B4A33L,
        "miel"       to 0xFF7A5318L,
        "prune"      to 0xFF4E376CL,
        "nuit"       to 0xFF25314EL,
        "peche"      to 0xFF8A4A2EL,
        "chartreuse" to 0xFF4E6116L,
        // §couleurs-2 : seconde vague de teintes profondes
        "indigo"     to 0xFF2E3A8C,
        "violet"     to 0xFF5A2E8C,
        "magenta"    to 0xFF7E2370,
        "cerise"     to 0xFF8E2347,
        "brique"     to 0xFF8A3A24,
        "cuivre"     to 0xFF8A5A2B,
        "olive"      to 0xFF4F5A1E,
        "jade"       to 0xFF17604F,
        "turquoise"  to 0xFF12616B,
        "ciel"       to 0xFF1C5A8C,
        "acier"      to 0xFF36506B,
        "graphite"   to 0xFF32373D,
        "charbon"    to 0xFF24262B,
        "sable"      to 0xFF6E5A36,
        "cafe"       to 0xFF4A332A,
        "menthe"     to 0xFF1F6B55,
        "lagon"      to 0xFF0E6A86,
        "orchidee"   to 0xFF6A3184,
        "corail"     to 0xFF8C3A3A,
        "safran"     to 0xFF8A6214,
    )

    /**
     * §chantier-C — teinte du verre effectivement appliquée.
     *
     * `glass_variant` existait depuis la 2.0.29 (collectée dans
     * MainActivity, transportée par les profils d'interface) sans
     * jamais teinter quoi que ce soit ni être réglable : fantôme.
     * Règle : une variante nommée connue gagne ; « auto » (défaut) ou
     * inconnu retombe sur l'accent si le lien accent↔verre est actif,
     * sinon aucune teinte (verre neutre, comportement d'avant).
     */
    fun resolveGlassTint(
        variant: String?,
        accentLinkedToGlass: Boolean,
        accentArgb: Long,
    ): Long? {
        val named = variant?.trim()?.lowercase()
            ?.let { GLASS_VARIANTS[it] }
        if (named != null) {
            return (named as Number).toLong() or 0xFF000000L
        }
        return if (accentLinkedToGlass) accentArgb else null
    }

    val GLASS_VARIANT_LABELS = mapOf(
        "ocean" to "Océan", "emeraude" to "Émeraude", "rubis" to "Rubis",
        "amethyste" to "Améthyste", "ambre" to "Ambre", "ardoise" to "Ardoise",
        "saphir" to "Saphir", "lagune" to "Lagune", "fuchsia" to "Fuchsia",
        "bordeaux" to "Bordeaux", "foret" to "Forêt", "miel" to "Miel",
        "prune" to "Prune", "nuit" to "Nuit", "peche" to "Pêche",
        "chartreuse" to "Chartreuse",
        "indigo" to "Indigo", "violet" to "Violet", "magenta" to "Magenta",
        "cerise" to "Cerise", "brique" to "Brique", "cuivre" to "Cuivre",
        "olive" to "Olive", "jade" to "Jade", "turquoise" to "Turquoise",
        "ciel" to "Ciel", "acier" to "Acier", "graphite" to "Graphite",
        "charbon" to "Charbon", "sable" to "Sable", "cafe" to "Café",
        "menthe" to "Menthe", "lagon" to "Lagon", "orchidee" to "Orchidée",
        "corail" to "Corail", "safran" to "Safran",
    )

    // Palettes d'accent (primary) proposées dans les réglages
    val ACCENTS = linkedMapOf(
        // §accent (conversation 3) : le bleu #4FC3F7 est l'accent
        // par défaut — toute la palette Material 3 en découle.
        "bleu" to 0xFF4FC3F7,
        "lavande" to 0xFFB9C1FF,
        "cyan" to 0xFF7AD8FF,
        "menthe" to 0xFF8CD6C3,
        "corail" to 0xFFFFB4A2,
        "ambre" to 0xFFFFD08A,
        "rose" to 0xFFFFB1C5,
        // §couleurs : demande « beaucoup de couleurs » (contrastes AA vérifiés)
        "violet" to 0xFFBC92FF,
        "indigo" to 0xFF92A6FF,
        "océan" to 0xFF60C8FF,
        "turquoise" to 0xFF5FE3DB,
        "emeraude" to 0xFF74DFA0,
        "citron" to 0xFFDCE67A,
        "orange" to 0xFFFFB36B,
        "framboise" to 0xFFFF8FB1,
        "magenta" to 0xFFFF8BD1,
        "rouge" to 0xFFFF9285,
        "doré" to 0xFFE7C96F,
        "chocolat" to 0xFFDDB08C,
        "neige" to 0xFFD9E1F2,
        // §couleurs-2 : palette étendue (toutes testées sur fond sombre)
        "pervenche" to 0xFFA8B8FF,
        "bleuet" to 0xFF8FB4FF,
        "azur" to 0xFF79CBFF,
        "glacier" to 0xFF9FE4F2,
        "aigue" to 0xFF7FE6D2,
        "jade" to 0xFF86E0B8,
        "sauge" to 0xFFAEDBA6,
        "tilleul" to 0xFFC9E79A,
        "mangue" to 0xFFFFCD7A,
        "abricot" to 0xFFFFC199,
        "terracotta" to 0xFFE8A188,
        "brique" to 0xFFE89B8F,
        "cerise" to 0xFFFF9BA8,
        "orchidee" to 0xFFE2A5FF,
        "lilas" to 0xFFCDB4FF,
        "mauve" to 0xFFD7A8E8,
        "prune" to 0xFFC79BD8,
        "perle" to 0xFFE8E2F2,
        // §couleurs-3 : teintes vives demandées (retour #6)
        "saphir" to 0xFF6FA8FF,
        "cobalt" to 0xFF7E9BFF,
        "electrique" to 0xFF6FD2FF,
        "lagon" to 0xFF5FD6C8,
        "menthol" to 0xFF7CE8B4,
        "pistache" to 0xFFB6E88A,
        "olive" to 0xFFCBD98A,
        "miel" to 0xFFFFD98A,
        "cuivre" to 0xFFF0A878,
        "corail_vif" to 0xFFFF9A8A,
        "fuchsia" to 0xFFFF8ED0,
        "bonbon" to 0xFFFFA6D2,
        "amethyste" to 0xFFC49BFF,
        "nuit_bleue" to 0xFF8FA8E8,
        "argent" to 0xFFD2D8E2,
        "sable" to 0xFFE6D5B8,
        "etain" to 0xFFB9C2CC,
        "moutarde" to 0xFFE0C06A,
        "caramel" to 0xFFD9AE7E,
        "cacao" to 0xFFC9A18A,
        "sakura" to 0xFFFF9EC8,
        "lagune" to 0xFF3EE0C5,
        "neon" to 0xFF7CFF6B,
        "vin" to 0xFFE07A9A,
        "ardoise" to 0xFF9BB0C9,
        "soleil" to 0xFFFFE08A,
        "lune" to 0xFFC5D0E6,
        "foret" to 0xFF7CBF8A,
        "braise" to 0xFFFF7A59,
        "iris" to 0xFF9B8CFF,
        "glace" to 0xFFB8F0FF,
        "encre" to 0xFF8E9AAF,
    )
    const val DEFAULT_ACCENT = "bleu"

    /**
     * Habillages de lecteur reellement implementes (voir ThemeProvider).
     * Les anciens identifiants restent reconnus pour migrer les sauvegardes.
     */
    val PLAYER_THEMES = linkedMapOf(
        "cinema" to Pair(0xFF73B7FFL, "Essentiel"),
        "epure" to Pair(0xFF9AD0A8L, "Épuré"),
        // Tranche 3 (P4, ES-092) : thèmes lecteur supplémentaires.
        "minimal_gestes" to Pair(0xFFB8C4D8L, "Minimal gestes"),
        "pro" to Pair(0xFFFFC46BL, "Pro"),
        "liquide_verre" to Pair(0xFF8FE3FFL, "Liquide verre"),
        "tv_focus" to Pair(0xFFC5A3FFL, "TV focus"),
        // Tranche 14 (chantier J) : habillages lecteur supplémentaires,
        // couleurs d'aperçu proposées par le chantier.
        "cinematique" to Pair(0xFF8CD3FAL, "Cinématique"),
        "minimal" to Pair(0xFFB8C4D8L, "Minimal"),
        "gestes" to Pair(0xFF9AD0A8L, "Gestes"),
    )
    private val LEGACY_PLAYER_THEME_IDS = setOf(
        "default", "zen", "orbit", "compactbar", "neonframe", "split", "floating",
    )

    fun isKnownPlayerTheme(id: String): Boolean =
        PLAYER_THEMES.containsKey(id) || id in LEGACY_PLAYER_THEME_IDS

    /** Les anciens identifiants gardent leur équivalent Essentiel ; un choix
     * absent ou réellement inconnu retombe sur le thème Épuré par défaut. */
    fun migratePlayerTheme(old: String?): String = when {
        old != null && PLAYER_THEMES.containsKey(old) -> old
        old != null && old in LEGACY_PLAYER_THEME_IDS -> "cinema"
        else -> "epure"
    }

    /** Styles de carte média proposés dans la page Interface. */
    val CARD_STYLES = listOf("portrait", "exotic", "minimal_exotic", "modern", "list", "cover")

    /** Anciennes valeurs (0.12-) → style équivalent actuel. */
    fun migrateCardStyle(v: String?): String = when (v) {
        null, "detail", "saikou" -> "portrait"
        "poster" -> "modern"
        "minimal" -> "minimal_exotic"
        in CARD_STYLES -> v ?: "portrait"
        else -> "portrait"
    }
}
