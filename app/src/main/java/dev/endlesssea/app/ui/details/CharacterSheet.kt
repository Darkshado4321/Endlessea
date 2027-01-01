package dev.endlesssea.app.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.people.CharacterProfile
import dev.endlesssea.app.SafeAsyncImage

/**
 * Fiche d'un personnage, ouverte en touchant un casting.
 *
 * Les castings etaient jusqu'ici decoratifs. On y trouve maintenant la
 * description, le doubleur, et surtout les autres oeuvres ou le personnage
 * apparait : chacune renvoie vers une recherche dans vos extensions, ce qui
 * est notre equivalent d'ouvrir une fiche.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CharacterSheet(
    profile: CharacterProfile,
    onDismiss: () -> Unit,
    onOpenTitle: (String) -> Unit,
    /** §personnes : ouvre la fiche de la voix. */
    onOpenVoiceActor: (String) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var expanded by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("character_sheet"),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    SafeAsyncImage(
                        url = profile.imageUrl,
                        contentDescription = profile.name,
                        modifier = Modifier.size(84.dp),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = 84f, targetHeightDp = 84f,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        profile.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    profile.nativeName?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    profile.occupation?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    profile.voiceActor?.let {
                        // §personnes : le nom etait un texte inerte. Il mene
                        // desormais a la fiche de la personne et a ses autres
                        // roles ; le retour ramene a ce personnage.
                        Text(
                            // « Voix » n'a de sens qu'en animation : pour une
                            // serie en prises de vues reelles c'est l'interprete.
                            t(if (profile.appearances.any { a -> a.format == "FILM" || a.format == "SERIE" }) "Interprété par : " else "Voix : ") + it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .testTag("character_voice_actor")
                                .clickable { onOpenVoiceActor(it) },
                        )
                    }
                    if (profile.favourites > 0) {
                        Text(
                            "${profile.favourites} " + t("favoris publics"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // §tranche15-C : personnage / voix en favori, local et persistant.
            val peopleContext = androidx.compose.ui.platform.LocalContext.current
            var favoritePeople by remember {
                mutableStateOf(
                    dev.endlesssea.app.ui.surfaces.SurfacesStore.favoritePeople(peopleContext),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dev.endlesssea.app.ui.components.EsToggleButton(
                    label = t("Personnage favori"),
                    selected = profile.name in favoritePeople,
                    selectedLabel = t("Personnage favori"),
                    onClick = {
                        favoritePeople = dev.endlesssea.app.ui.surfaces.SurfacesStore
                            .setFavoritePerson(
                                peopleContext, profile.name,
                                profile.name !in favoritePeople,
                            )
                    },
                    modifier = Modifier.testTag("character_favorite"),
                )
                profile.voiceActor?.takeIf { it.isNotBlank() }?.let { voice ->
                    dev.endlesssea.app.ui.components.EsToggleButton(
                        label = t("Voix favorite"),
                        selected = voice in favoritePeople,
                        selectedLabel = t("Voix favorite"),
                        onClick = {
                            favoritePeople = dev.endlesssea.app.ui.surfaces.SurfacesStore
                                .setFavoritePerson(
                                    peopleContext, voice, voice !in favoritePeople,
                                )
                        },
                        modifier = Modifier.testTag("voice_favorite"),
                    )
                }
            }
            if (favoritePeople.isNotEmpty()) {
                Text(
                    t("Vos personnes favorites : ") +
                        favoritePeople.sorted().take(8).joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (profile.loading) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                }
            }

            profile.error?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }

            if (profile.description.isNotBlank()) {
                Text(
                    profile.description,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 6,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) t("Réduire") else t("Lire la suite"))
                }
            }

            if (profile.appearances.isNotEmpty()) {
                Text(
                    t("Apparaît dans"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(profile.appearances, key = { it.title }) { work ->
                        Column(
                            Modifier
                                .width(104.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenTitle(work.title) }
                                .testTag("character_work"),
                        ) {
                            Box(
                                Modifier
                                    .width(104.dp)
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                SafeAsyncImage(
                                    url = work.coverUrl,
                                    contentDescription = work.title,
                                    modifier = Modifier.fillMaxWidth().height(150.dp),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                work.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(work.format, work.year?.toString()).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
