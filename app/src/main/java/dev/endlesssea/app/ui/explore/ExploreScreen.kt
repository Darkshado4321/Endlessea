package dev.endlesssea.app.ui.explore

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsChoiceChip
import dev.endlesssea.app.ui.components.EsFilterGroup
import dev.endlesssea.app.ui.components.EsFilterSheet

// §14-I : filtres Explorer en feuille structurée (avant : dialogue à
// 3 rangées défilantes dont 76 chips d'année). Années groupées par
// décennie, groupes titrés, réinitialisation visible.
@Composable
internal fun FilterDialog(
    onDismiss: () -> Unit,
    selectedGenre: String?,
    selectedYear: Int?,
    selectedType: String?,
    onGenreSelected: (String?) -> Unit,
    onYearSelected: (Int?) -> Unit,
    onTypeSelected: (String?) -> Unit,
    onReset: () -> Unit,
    availableGenres: List<String> = emptyList(),
    availableYears: List<Int> = emptyList(),
    availableTypes: List<String> = emptyList(),
) {
    val genres = availableGenres.ifEmpty { listOf(
        "Action", "Aventure", "Comédie", "Drame", "Fantastique",
        "Horreur", "Romance", "SF", "Thriller",
    ) }
    val years = availableYears.ifEmpty { (1950..java.time.Year.now().value).reversed().toList() }
    val types = availableTypes.ifEmpty { listOf("Anime", "Film", "Série", "OVA", "ONA") }
    val yearsByDecade = EsBeautyLogic.yearsByDecade(years)
    var visibleDecades by remember(selectedYear, yearsByDecade.size) {
        val selectedIndex = yearsByDecade.indexOfFirst { (_, decadeYears) ->
            selectedYear in decadeYears
        }
        mutableStateOf(minOf(yearsByDecade.size, maxOf(3, selectedIndex + 1)))
    }
    val active = EsBeautyLogic.activeFilterCount(
        selectedGenre != null, selectedYear != null, selectedType != null,
    )
    EsFilterSheet(
        title = if (active > 0) t("Filtres") + " ($active)" else "Filtres",
        onDismiss = onDismiss,
        onReset = onReset,
    ) {
        EsFilterGroup(t("Genre")) {
            genres.forEach { genre ->
                EsChoiceChip(
                    label = genre,
                    selected = selectedGenre == genre,
                    onClick = {
                        onGenreSelected(if (selectedGenre == genre) null else genre)
                    },
                )
            }
        }
        EsFilterGroup(t("Type")) {
            types.forEach { type ->
                EsChoiceChip(
                    label = type,
                    selected = selectedType == type,
                    onClick = {
                        onTypeSelected(if (selectedType == type) null else type)
                    },
                )
            }
        }
        yearsByDecade.take(visibleDecades).forEach { (decade, decadeYears) ->
            EsFilterGroup(t("Année") + " · ${decade}s") {
                decadeYears.forEach { year ->
                    EsChoiceChip(
                        label = year.toString(),
                        selected = selectedYear == year,
                        onClick = {
                            onYearSelected(if (selectedYear == year) null else year)
                        },
                    )
                }
            }
        }
        if (visibleDecades < yearsByDecade.size) {
            EsFilterGroup(t("Autres années")) {
                EsChoiceChip(
                    label = t("Afficher la suite") +
                        " (${yearsByDecade.size - visibleDecades} décennies)",
                    selected = false,
                    onClick = {
                        visibleDecades = (visibleDecades + 3)
                            .coerceAtMost(yearsByDecade.size)
                    },
                )
            }
        }
    }
}
