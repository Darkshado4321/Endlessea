package dev.endlesssea.app.ui.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.components.EsChoiceChip
import dev.endlesssea.app.ui.components.EsSpace

/** Primary areas stay distinct from collection types and user folder categories. */
@Composable
internal fun LibraryWorkspaceNavigation(
    navigation: LibraryNavigation,
    destinations: List<Pair<String, String>>,
    onArea: (LibraryArea) -> Unit,
    onDestination: (String) -> Unit,
    onAddCategory: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.XS.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryArea.entries.forEach { area ->
                EsChoiceChip(
                    label = area.label,
                    selected = navigation.area == area,
                    onClick = { onArea(area) },
                )
            }
        }
        if (navigation.area != LibraryArea.DOWNLOADS) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.XS.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                destinations.forEach { (label, key) ->
                    EsChoiceChip(
                        label = label,
                        selected = navigation.destination == key,
                        onClick = { onDestination(key) },
                    )
                }
                if (navigation.area == LibraryArea.FOLDERS) {
                    AssistChip(
                        onClick = onAddCategory,
                        modifier = Modifier.heightIn(min = 48.dp),
                        label = { Text(dev.endlesssea.app.i18n.t("+ Catégorie"), maxLines = 1) },
                    )
                }
            }
        }
    }
}
