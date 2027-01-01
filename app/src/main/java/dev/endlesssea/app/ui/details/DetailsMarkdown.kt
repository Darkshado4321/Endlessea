package dev.endlesssea.app.ui.details

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/** Rendu Markdown léger pour les résumés fournis par les extensions. */
internal fun markdownAnnotated(raw: String): AnnotatedString = buildAnnotatedString {
    val text = raw.lines().joinToString("\n") { line ->
        line.replace(Regex("^\\s{0,3}#{1,6}\\s+"), "")
            .replace(Regex("^\\s*[-*+]\\s+"), "• ")
    }
    val token = Regex("\\*\\*(.+?)\\*\\*|__(.+?)__|(?<!\\*)\\*([^*\\n]+?)\\*|_([^_\\n]+?)_|`([^`\\n]+?)`|\\[([^]]+)]\\((https?://[^)]+)\\)")
    var cursor = 0
    token.findAll(text).forEach { match ->
        append(text.substring(cursor, match.range.first))
        val start = length
        val group = (1..7).firstNotNullOfOrNull { match.groups[it]?.value }.orEmpty()
        append(group)
        when {
            match.groups[1] != null || match.groups[2] != null -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            match.groups[3] != null || match.groups[4] != null -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            match.groups[5] != null -> addStyle(SpanStyle(fontWeight = FontWeight.Medium), start, length)
            match.groups[6] != null -> {
                addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, length)
                append(" (${match.groups[7]?.value.orEmpty()})")
            }
        }
        cursor = match.range.last + 1
    }
    append(text.substring(cursor))
}
