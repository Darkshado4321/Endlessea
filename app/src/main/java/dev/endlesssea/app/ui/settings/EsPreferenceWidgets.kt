package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Briques communes des écrans de réglages.
 *
 * §reglages-uniformes — chaque section de réglages dessinait ses lignes à sa
 * façon : hauteurs, marges et tailles de titre variaient d'un écran à
 * l'autre. Ces briques fixent une géométrie unique, reprise d'une référence
 * dont tout l'écran de réglages est construit sur un seul composant de base :
 * marge horizontale 16, marge verticale 16, hauteur minimale 48, titre 16 sp
 * sur deux lignes au plus, en-tête de groupe en `bodyMedium` avec 14 au-dessus
 * et 8 en dessous.
 *
 * Les utiliser partout est ce qui donne une impression d'application réglée,
 * plutôt que d'écrans empilés.
 */

internal val PrefsHorizontalPadding = 16.dp
internal val PrefsVerticalPadding = 16.dp
internal val PrefsMinHeight = 48.dp
internal val PrefsTitleFontSize = 16.sp

/** En-tête d'un groupe de réglages. */
@Composable
internal fun PrefGroupHeader(title: String) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 8.dp),
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
            style = MaterialTheme.typography.bodyMedium.copy(
                lineHeight = 20.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = true),
            ),
        )
    }
}

/**
 * Ligne de réglage générique : icône optionnelle, titre, contenu secondaire
 * (sous-titre, curseur…) et commande à droite.
 */
@Composable
internal fun BasePrefRow(
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    widget: (@Composable () -> Unit)? = null,
    subcomponent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .sizeIn(minHeight = PrefsMinHeight)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier.padding(start = PrefsHorizontalPadding, end = 8.dp),
                content = { icon() },
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = PrefsVerticalPadding),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                    text = title,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = PrefsTitleFontSize,
                        lineHeight = 22.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                    ),
                )
            }
            subcomponent?.invoke(this)
        }
        if (widget != null) {
            Box(
                modifier = Modifier.padding(end = PrefsHorizontalPadding),
                content = { widget() },
            )
        }
    }
}

/** Sous-titre d'une ligne de réglage, aligné sur le titre. */
@Composable
internal fun PrefSubtitle(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            lineHeight = 18.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Ligne à interrupteur. Toute la ligne bascule, pas seulement l'interrupteur. */
@Composable
internal fun PrefSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    BasePrefRow(
        title = title,
        icon = icon,
        onClick = if (enabled) {
            { onCheckedChange(!checked) }
        } else {
            null
        },
        subcomponent = subtitle?.let { { PrefSubtitle(it) } },
        widget = {
            Switch(
                checked = checked,
                onCheckedChange = if (enabled) onCheckedChange else null,
                enabled = enabled,
            )
        },
    )
}

/** Ligne de navigation : titre, description, ouverture au clic. */
@Composable
internal fun PrefNavRow(
    title: String,
    subtitle: String? = null,
    icon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    BasePrefRow(
        title = title,
        icon = icon,
        onClick = onClick,
        widget = trailing,
        subcomponent = subtitle?.let { { PrefSubtitle(it) } },
    )
}
