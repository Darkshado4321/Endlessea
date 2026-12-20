package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §épisodes : les tranches doivent annoncer les vrais numéros.
 */
class EpisodeRangesTest {

    private fun nums(vararg v: Double) = v.toList() as List<Double?>

    @Test
    fun `a plain series is labelled as before`() {
        // Non-regression : numerotation 1..50, on attend 1-25 et 26-50.
        val ranges = EpisodeRanges.build((1..50).map { it.toDouble() }, 25)
        assertThat(ranges.map { it.label }).containsExactly("1–25", "26–50").inOrder()
        assertThat(ranges[0].fromIndex).isEqualTo(0)
        assertThat(ranges[0].toIndex).isEqualTo(24)
        assertThat(ranges[1].toIndex).isEqualTo(49)
    }

    @Test
    fun `a season starting high is labelled with its real numbers`() {
        // Le defaut corrige : la tranche affichait « 1-25 » pour 112-136.
        val ranges = EpisodeRanges.build((112..136).map { it.toDouble() }, 25)
        assertThat(ranges).hasSize(1)
        assertThat(ranges[0].label).isEqualTo("112–136")
    }

    @Test
    fun `gaps in numbering are respected`() {
        val ranges = EpisodeRanges.build(nums(1.0, 2.0, 7.0, 20.0), 2)
        assertThat(ranges.map { it.label }).containsExactly("1–2", "7–20").inOrder()
    }

    @Test
    fun `an episode numbered zero is not mistaken for missing`() {
        val ranges = EpisodeRanges.build(nums(0.0, 1.0, 2.0), 3)
        assertThat(ranges[0].label).isEqualTo("0–2")
    }

    @Test
    fun `a half numbered special keeps its decimal`() {
        // Sans cela, 7 et 7.5 donneraient le meme libelle.
        assertThat(EpisodeRanges.format(7.0)).isEqualTo("7")
        assertThat(EpisodeRanges.format(7.5)).isEqualTo("7.5")
        val ranges = EpisodeRanges.build(nums(7.0, 7.5), 2)
        assertThat(ranges[0].label).isEqualTo("7–7.5")
    }

    @Test
    fun `a single episode range is not written as a span`() {
        val ranges = EpisodeRanges.build(nums(1.0, 2.0, 9.0), 2)
        assertThat(ranges.map { it.label }).containsExactly("1–2", "9").inOrder()
    }

    @Test
    fun `unknown numbers fall back to positions`() {
        val ranges = EpisodeRanges.build(listOf(null, null, null), 2)
        assertThat(ranges.map { it.label }).containsExactly("1–2", "3").inOrder()
    }

    @Test
    fun `a partly unknown range uses the numbers it has`() {
        val ranges = EpisodeRanges.build(listOf(null, 5.0, 8.0, null), 4)
        assertThat(ranges[0].label).isEqualTo("5–8")
    }

    @Test
    fun `the last range may be partial`() {
        val ranges = EpisodeRanges.build((1..7).map { it.toDouble() }, 3)
        assertThat(ranges).hasSize(3)
        assertThat(ranges.last().fromIndex).isEqualTo(6)
        assertThat(ranges.last().toIndex).isEqualTo(6)
        assertThat(ranges.last().label).isEqualTo("7")
    }

    @Test
    fun `ranges cover every episode exactly once`() {
        val numbers = (1..53).map { it.toDouble() }
        val ranges = EpisodeRanges.build(numbers, 10)
        val covered = ranges.flatMap { (it.fromIndex..it.toIndex).toList() }
        assertThat(covered).isEqualTo(numbers.indices.toList())
    }

    @Test
    fun `edge cases do not crash`() {
        assertThat(EpisodeRanges.build(emptyList(), 25)).isEmpty()
        assertThat(EpisodeRanges.build(nums(1.0), 0)).isEmpty()
        assertThat(EpisodeRanges.build(nums(1.0), -5)).isEmpty()
    }
}
