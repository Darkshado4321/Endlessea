package dev.endlesssea.app.ui.home

/**
 * Configuration de personnalisation de la page d'accueil, de la barre de navigation
 * et des couleurs personnalisées par profil utilisateur.
 */
enum class HomeSectionId(val defaultTitle: String) {
    CONTINUE_WATCHING("Continuer à regarder"),
    RECOMMENDATIONS("Recommandé pour vous"),
    TRENDING("Tendances"),
    COLLECTIONS("Mes collections"),
    IPTV_FAVORITES("IPTV favoris"),
    RECENT_DOWNLOADS("Téléchargements récents"),
}

data class HomeSectionPlacement(
    val id: HomeSectionId,
    val visible: Boolean = true,
    val order: Int,
)

data class HomeLayoutConfig(
    val sections: List<HomeSectionPlacement> = HomeSectionId.entries.mapIndexed { idx, id ->
        HomeSectionPlacement(id = id, visible = true, order = idx)
    },
    val cardScale: Float = 1.0f, // 0.8f..1.3f
    val accentColorArgb: Long = 0xFF4CA8FF,
    val navigationTabs: List<String> = listOf("home", "explore", "library", "downloads", "settings"),
) {
    fun visibleOrderedSections(): List<HomeSectionPlacement> =
        sections.filter { it.visible }.sortedBy { it.order }

    fun moveSection(fromIndex: Int, toIndex: Int): HomeLayoutConfig {
        val mutable = sections.sortedBy { it.order }.toMutableList()
        if (fromIndex !in mutable.indices || toIndex !in mutable.indices) return this
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return copy(sections = mutable.mapIndexed { idx, s -> s.copy(order = idx) })
    }

    fun toggleVisibility(id: HomeSectionId): HomeLayoutConfig = copy(
        sections = sections.map { if (it.id == id) it.copy(visible = !it.visible) else it },
    )
}
