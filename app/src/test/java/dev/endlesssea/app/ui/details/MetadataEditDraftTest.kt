package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MetadataEditDraftTest {

    @Test
    fun `metadata input validation accepts blank optional fields and scalar ids`() {
        val validation = validateMetadataInputs(
            year = "",
            episodeCount = "12",
            duration = "24",
            rating = "8.7",
            status = "completed",
            externalIds = """{"anilist": 21, "imdb": "tt0388629", "manual": true}""",
        )

        assertThat(validation.isValid).isTrue()
        assertThat(externalIdsMetadataOrNull("""{"anilist": 21}""")).containsExactly("anilist", "21")
    }

    @Test
    fun `metadata input validation rejects values that would otherwise be silently discarded`() {
        val validation = validateMetadataInputs(
            year = "12",
            episodeCount = "0",
            duration = "0",
            rating = "17.2",
            status = "FINISHED_SOMEDAY",
            externalIds = """{"anilist": {"nested": 21}}""",
        )

        assertThat(validation.isValid).isFalse()
        assertThat(validation.yearError).isNotNull()
        assertThat(validation.episodeCountError).isNotNull()
        assertThat(validation.durationError).isNotNull()
        assertThat(validation.ratingError).isNotNull()
        assertThat(validation.statusError).isNotNull()
        assertThat(validation.externalIdsError).isNotNull()
    }

    @Test
    fun `invalid json is distinguishable from an intentionally empty object`() {
        assertThat(externalIdsMetadataOrNull("not json")).isNull()
        assertThat(externalIdsMetadataOrNull("{}")).isEmpty()
        assertThat(externalIdsMetadata("not json")).isEmpty()
    }
}
