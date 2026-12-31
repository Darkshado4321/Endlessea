package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.extensions.api.model.MediaType
import org.json.JSONObject
import org.junit.Test

class CustomMetadataEditTest {
    @Test
    fun `local edits persist all supported fields and manual marker`() {
        val old = MediaEntity(
            id = "local:demo",
            extensionId = "local",
            type = MediaType.OTHER.name,
            title = "Ancien titre",
            titleKey = "ancien titre",
        )

        val edited = applyCustomMetadataEdit(
            old = old,
            current = null,
            customTitle = "Nouveau titre",
            customCoverUri = "content://cover/1",
            synopsis = "Résumé",
            genres = listOf("Action", "Drame"),
            year = 2024,
            mediaType = MediaType.MOVIE,
        ).entity

        assertThat(edited.customTitle).isEqualTo("Nouveau titre")
        assertThat(edited.customCoverUri).isEqualTo("content://cover/1")
        assertThat(edited.synopsis).isEqualTo("Résumé")
        assertThat(edited.genresJson).contains("Action")
        assertThat(edited.year).isEqualTo(2024)
        assertThat(edited.type).isEqualTo(MediaType.MOVIE.name)
        assertThat(JSONObject(edited.externalIdsJson).optBoolean("local_manual_meta")).isTrue()
        assertThat(JSONObject(edited.externalIdsJson).optBoolean("local_media_type")).isTrue()
    }
}
