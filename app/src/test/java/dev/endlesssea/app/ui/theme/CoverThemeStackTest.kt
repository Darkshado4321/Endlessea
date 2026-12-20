package dev.endlesssea.app.ui.theme

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §3 : la pile de propriétaires du thème suivant la couverture.
 */
class CoverThemeStackTest {

    private val RED = 0xFFCC0000.toInt()
    private val BLUE = 0xFF0033CC.toInt()
    private val GREEN = 0xFF008844.toInt()

    @Test
    fun `an empty stack imposes no colour`() {
        val stack = CoverThemeStack()
        assertThat(stack.currentArgb).isNull()
        assertThat(stack.depth).isEqualTo(0)
    }

    @Test
    fun `the top of the stack decides`() {
        val stack = CoverThemeStack()
        stack.push("home", RED)
        stack.push("details", BLUE)
        assertThat(stack.currentArgb).isEqualTo(BLUE)
        assertThat(stack.currentOwner).isEqualTo("details")
    }

    @Test
    fun `leaving a screen restores the previous one`() {
        // Le defaut qu'une variable globale produirait : rester bloque sur
        // la derniere affiche vue apres avoir quitte la fiche.
        val stack = CoverThemeStack()
        stack.push("home", RED)
        stack.push("details", BLUE)
        stack.pop("details")
        assertThat(stack.currentArgb).isEqualTo(RED)
    }

    @Test
    fun `re-declaring the same owner updates in place`() {
        // Une fiche qui charge d'abord une vignette puis l'affiche pleine ne
        // doit pas laisser deux entrees derriere elle.
        val stack = CoverThemeStack()
        stack.push("details", RED)
        stack.push("details", BLUE)
        assertThat(stack.depth).isEqualTo(1)
        assertThat(stack.currentArgb).isEqualTo(BLUE)
        stack.pop("details")
        assertThat(stack.currentArgb).isNull()
    }

    @Test
    fun `popping twice is harmless`() {
        val stack = CoverThemeStack()
        stack.push("home", RED)
        stack.push("details", BLUE)
        stack.pop("details")
        stack.pop("details")
        assertThat(stack.currentArgb).isEqualTo(RED)
        assertThat(stack.depth).isEqualTo(1)
    }

    @Test
    fun `popping an unknown owner changes nothing`() {
        val stack = CoverThemeStack()
        stack.push("home", RED)
        assertThat(stack.pop("ghost")).isFalse()
        assertThat(stack.currentArgb).isEqualTo(RED)
    }

    @Test
    fun `a screen without a cover still owns the theme`() {
        // Un ecran sans affiche doit neutraliser la couleur du precedent,
        // pas la laisser regner.
        val stack = CoverThemeStack()
        stack.push("details", BLUE)
        stack.push("settings", null)
        assertThat(stack.currentArgb).isNull()
        stack.pop("settings")
        assertThat(stack.currentArgb).isEqualTo(BLUE)
    }

    @Test
    fun `push and pop report whether the reigning colour moved`() {
        val stack = CoverThemeStack()
        assertThat(stack.push("home", RED)).isTrue()
        assertThat(stack.push("other", RED)).isFalse()
        assertThat(stack.push("top", BLUE)).isTrue()
        assertThat(stack.pop("other")).isFalse()
        assertThat(stack.pop("top")).isTrue()
    }

    @Test
    fun `an arriving colour is damped`() {
        val stack = CoverThemeStack()
        assertThat(stack.delayFor(null, RED)).isEqualTo(450L)
        assertThat(stack.delayFor(RED, BLUE)).isEqualTo(450L)
    }

    @Test
    fun `a removed colour applies at once`() {
        // Revenir en arriere doit etre franc, sans trainer une demi-seconde
        // sur l'affiche qu'on vient de quitter.
        val stack = CoverThemeStack()
        assertThat(stack.delayFor(RED, null)).isEqualTo(0L)
    }

    @Test
    fun `an unchanged colour waits for nothing`() {
        val stack = CoverThemeStack()
        assertThat(stack.delayFor(GREEN, GREEN)).isEqualTo(0L)
        assertThat(stack.delayFor(null, null)).isEqualTo(0L)
    }

    @Test
    fun `the damping delay is configurable`() {
        val stack = CoverThemeStack(settleMillis = 120L)
        assertThat(stack.delayFor(null, RED)).isEqualTo(120L)
    }

    @Test
    fun `clear empties the stack`() {
        val stack = CoverThemeStack()
        stack.push("a", RED)
        stack.push("b", BLUE)
        stack.clear()
        assertThat(stack.currentArgb).isNull()
        assertThat(stack.depth).isEqualTo(0)
    }
}
