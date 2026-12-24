package dev.endlesssea.app.max13j

/**
 * §max13j — rendu Markdown d'un inventaire d'audit : tableaux échappés et
 * constats priorisés. Pur et local ; sert au rapport et à un éventuel écran
 * « bilan » sans jamais envoyer quoi que ce soit.
 */
object AuditReport {

    enum class Severity { P0, P1, P2, P3 }

    data class Finding(
        val severity: Severity,
        val title: String,
        val evidence: String,
        val owner: String,
    )

    /** Tri stable : gravité d'abord, puis titre (déterministe). */
    fun prioritized(findings: List<Finding>): List<Finding> =
        findings.sortedWith(compareBy({ it.severity.ordinal }, { it.title.lowercase() }))

    fun escapeCell(text: String): String =
        text.replace("|", "\\|").replace("\n", " ").trim()

    /** Tableau Markdown ; [rows] vides = ligne « — » explicite, pas de trou. */
    fun table(headers: List<String>, rows: List<List<String>>): String {
        require(headers.isNotEmpty()) { "en-têtes requis" }
        val head = "| " + headers.joinToString(" | ") { escapeCell(it) } + " |"
        val sep = "|" + headers.joinToString("|") { "---" } + "|"
        val body = if (rows.isEmpty()) {
            listOf("| " + headers.joinToString(" | ") { "—" } + " |")
        } else {
            rows.map { row ->
                val cells = (row + List(headers.size) { "" }).take(headers.size)
                "| " + cells.joinToString(" | ") { escapeCell(it) } + " |"
            }
        }
        return (listOf(head, sep) + body).joinToString("\n")
    }

    fun findingsTable(findings: List<Finding>): String = table(
        listOf("Priorité", "Constat", "Preuve (fichier/ligne ou compteur)", "Chantier propriétaire"),
        prioritized(findings).map {
            listOf(it.severity.name, it.title, it.evidence, it.owner)
        },
    )
}
