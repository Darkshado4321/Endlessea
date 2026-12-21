package dev.endlesssea.extensions.loader

/**
 * §noms-deformes — accès local au décodeur partagé.
 *
 * L'implémentation vit désormais dans `:core` (`dev.endlesssea.core.text.HtmlEntities`)
 * parce que `app` en avait besoin et que `internal` ne traverse pas les
 * modules : quatre copies manuelles et divergentes en étaient nées.
 * Ce relais garde les appelants et les tests de ce module inchangés.
 */
internal object HtmlEntities {
    fun decode(raw: String?): String? = dev.endlesssea.core.text.HtmlEntities.decode(raw)
    fun decodeRequired(raw: String): String = dev.endlesssea.core.text.HtmlEntities.decodeRequired(raw)
}
