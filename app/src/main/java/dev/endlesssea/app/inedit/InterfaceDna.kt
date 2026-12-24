package dev.endlesssea.app.inedit

/**
 * §chantier J (inédit EndlessSea) — Carte ADN d'interface.
 *
 * L'existant sait exporter/importer un profil d'interface complet
 * (`.esui.json`, `ui/settings/UiProfileTransferUi.kt`). L'ADN est autre
 * chose : une **empreinte courte et visuelle** du style actuel — un code
 * lisible (`ES-XXXX-XXXX`) et des barres déterministes — pour montrer,
 * comparer ou reconnaître « son » interface d'un coup d'œil, sans fichier
 * et sans rien de personnel. Seules des clés d'apparence **en liste
 * blanche** entrent dans l'empreinte ; tout le reste (profil, historique,
 * sources) est ignoré par construction. Le code identifie un style, il ne
 * le transporte pas : l'import reste le rôle du `.esui.json` existant.
 */
object InterfaceDna {

    /** Clés d'apparence admises dans l'empreinte. Tout le reste est ignoré. */
    val ALLOWED_KEYS: Set<String> = setOf(
        "theme", "palette", "accent", "background", "navbar", "home",
        "carousel", "cards", "history", "surface", "player_theme",
        "density", "corner_radius", "font_scale",
    )

    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789" // sans I/L/O/0/1 ambigus
    private const val BAR_COUNT = 12

    data class DnaCard(
        /** Code court partageable, ex. `ES-K7QX-4MND`. */
        val code: String,
        /** Hauteurs de barres 0..1, déterministes pour un même style. */
        val bars: List<Float>,
        /** Choix d'apparence retenus (liste blanche), triés, pour l'affichage. */
        val traits: List<Pair<String, String>>,
    )

    /** Empreinte FNV-1a 64 bits, stable entre versions et appareils. */
    private fun fingerprint(canonical: String): Long {
        var hash = -3750763034362895579L // offset basis FNV-1a 64
        for (byte in canonical.toByteArray(Charsets.UTF_8)) {
            hash = hash xor (byte.toLong() and 0xFF)
            hash *= 1099511628211L // prime FNV
        }
        return hash
    }

    fun card(choices: Map<String, String>): DnaCard {
        val traits = choices.entries
            .filter { it.key in ALLOWED_KEYS && it.value.isNotBlank() }
            .map { it.key to it.value.trim().lowercase() }
            .sortedBy { it.first }
        val canonical = traits.joinToString(";") { "${it.first}=${it.second}" }
        var state = fingerprint(canonical)
        fun next(): Long {
            // xorshift64*: déterministe, aucun aléa système.
            state = state xor (state ushr 12)
            state = state xor (state shl 25)
            state = state xor (state ushr 27)
            return state * 2685821657736338717L
        }
        val chars = (1..8).map { ALPHABET[((next() ushr 33) % ALPHABET.length).toInt()] }
        val code = "ES-" + chars.subList(0, 4).joinToString("") + "-" + chars.subList(4, 8).joinToString("")
        val bars = (1..BAR_COUNT).map { 0.25f + ((next() ushr 40) % 1000) / 1000f * 0.75f }
        return DnaCard(code, bars, traits)
    }

    /** Vrai si [code] a la forme d'un code ADN (ne prouve pas le style). */
    fun isWellFormed(code: String): Boolean {
        val normalized = code.trim().uppercase()
        if (!normalized.startsWith("ES-")) return false
        val parts = normalized.removePrefix("ES-").split("-")
        return parts.size == 2 && parts.all { part ->
            part.length == 4 && part.all { it in ALPHABET }
        }
    }

    /** Texte de partage : code + traits d'apparence, rien d'autre. */
    fun shareText(card: DnaCard): String = buildString {
        append("Mon interface EndlessSea : ").append(card.code)
        if (card.traits.isNotEmpty()) {
            append('\n')
            append(card.traits.joinToString(" · ") { "${it.first}=${it.second}" })
        }
    }
}
