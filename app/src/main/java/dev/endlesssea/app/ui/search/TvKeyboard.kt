package dev.endlesssea.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

/**
 * ES-160 — clavier TV à l'écran (D-pad), affiché uniquement sur
 * télévision dans la recherche. Aucun clavier maison n'existait : le
 * clavier système leanback reste disponible via le champ texte, celui-ci
 * évite de quitter la grille de résultats et garde le focus visible
 * (anneau global) de touche en touche. Disposition AZERTY (langue
 * source de l'application), logique d'édition pure et testée.
 */
object TvKeyboardLogic {
    const val MAX_QUERY_LENGTH = 120

    val ROWS: List<List<String>> = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("q", "s", "d", "f", "g", "h", "j", "k", "l", "m"),
        listOf("w", "x", "c", "v", "b", "n", "'", "-", ".", ":"),
    )

    fun append(query: String, token: String): String =
        (query + token).take(MAX_QUERY_LENGTH)

    fun appendSpace(query: String): String =
        if (query.isEmpty() || query.endsWith(' ')) query else append(query, " ")

    /** Retire le dernier caractère (paire de substitution comprise). */
    fun backspace(query: String): String {
        if (query.isEmpty()) return query
        val last = query.length - 1
        return if (last > 0 &&
            Character.isLowSurrogate(query[last]) &&
            Character.isHighSurrogate(query[last - 1])
        ) {
            query.dropLast(2)
        } else {
            query.dropLast(1)
        }
    }
}

@Composable
fun TvKeyboard(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
            .padding(10.dp)
            .testTag("tv_keyboard"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TvKeyboardLogic.ROWS.forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { key ->
                    TvKey(
                        label = key,
                        description = key,
                        modifier = Modifier.weight(1f),
                    ) { onQueryChange(TvKeyboardLogic.append(query, key)) }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TvKey(
                label = t("Espace"),
                description = t("Espace"),
                modifier = Modifier.weight(3f),
            ) { onQueryChange(TvKeyboardLogic.appendSpace(query)) }
            TvKey(
                label = "⌫",
                description = t("Effacer le dernier caractère"),
                modifier = Modifier.weight(1.4f),
            ) { onQueryChange(TvKeyboardLogic.backspace(query)) }
            TvKey(
                label = t("Effacer"),
                description = t("Effacer la recherche"),
                modifier = Modifier.weight(1.6f),
            ) { onQueryChange("") }
            TvKey(
                label = t("Masquer"),
                description = t("Masquer le clavier TV"),
                modifier = Modifier.weight(1.6f),
                onClick = onHide,
            )
            TvKey(
                label = t("Chercher"),
                description = t("Lancer la recherche"),
                modifier = Modifier.weight(2f),
                primary = true,
                onClick = onSearch,
            )
        }
    }
}

@Composable
private fun TvKey(
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) scheme.primary else scheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (primary) FontWeight.Bold else FontWeight.Medium,
            color = if (primary) scheme.onPrimary else scheme.onSurface,
            maxLines = 1,
        )
    }
}
