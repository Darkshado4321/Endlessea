package dev.endlesssea.app.ui.details

/** Langues proposées aux sources et aux filtres. « all » n'en impose aucune. */
object AudioLanguageChoices {
    val preferred = listOf(
        "all" to "Toutes",
        "auto" to "Auto",
        "vf" to "VF",
        "vostfr" to "VOSTFR",
        "vo" to "VO",
        "vfq" to "VFQ",
        "vosten" to "VOSTEN",
        "en" to "EN",
        "ja" to "JA",
        "es" to "ES",
        "de" to "DE",
        "pt" to "PT",
        "it" to "IT",
        "ar" to "AR",
        "zh" to "ZH",
        "ko" to "KO",
        "ru" to "RU",
        "pl" to "PL",
        "tr" to "TR",
        "nl" to "NL",
        "hi" to "HI",
        "id" to "ID",
        "multi" to "Multi",
    )
    val keys = preferred.map { it.first }.toSet()
    val search = preferred.filter { it.first != "auto" }

    fun forExtensions(value: String): String = if (value == "all" || value.isBlank()) "auto" else value
}
