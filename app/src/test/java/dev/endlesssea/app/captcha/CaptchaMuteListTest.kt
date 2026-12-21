package dev.endlesssea.app.captcha

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Sourdine par site des vérifications anti-robot.
 *
 * Rappel du défaut corrigé : `CaptchaPolicy` donne la priorité absolue à
 * `sourceMuted` et `CaptchaCoordinator` lisait bien `mutedSources`, mais
 * **aucune préférence n'écrivait jamais dans ce champ**. La branche la plus
 * prioritaire de la politique était morte.
 */
class CaptchaMuteListTest {

    @Test
    fun `une url complete est ramenee a son hote`() {
        // L'utilisateur colle ce qu'il a sous les yeux, rarement un hôte nu.
        assertThat(CaptchaMuteList.normalizeHost("https://www.Exemple.com/page?x=1#a"))
            .isEqualTo("exemple.com")
        assertThat(CaptchaMuteList.normalizeHost("  WWW.Site.COM  ")).isEqualTo("site.com")
        assertThat(CaptchaMuteList.normalizeHost("site.com.")).isEqualTo("site.com")
    }

    @Test
    fun `les identifiants et le port ne font pas partie de l hote`() {
        assertThat(CaptchaMuteList.normalizeHost("https://bob:mdp@site.com:8443/x"))
            .isEqualTo("site.com")
    }

    @Test
    fun `une saisie qui n est pas un domaine est refusee`() {
        // Accepter ces entrées remplirait la liste de lignes mortes que
        // l'utilisateur croirait actives.
        assertThat(CaptchaMuteList.normalizeHost("localhost")).isNull()
        assertThat(CaptchaMuteList.normalizeHost("deux mots.com")).isNull()
        assertThat(CaptchaMuteList.normalizeHost("www.")).isNull()
        assertThat(CaptchaMuteList.normalizeHost("")).isNull()
        assertThat(CaptchaMuteList.normalizeHost(null)).isNull()
    }

    @Test
    fun `un sous-domaine est couvert par le domaine mis en sourdine`() {
        // Les défis viennent souvent d'un sous-domaine technique que
        // l'utilisateur n'a jamais vu passer.
        assertThat(CaptchaMuteList.isMuted("cdn.site.com", setOf("site.com"))).isTrue()
        assertThat(CaptchaMuteList.isMuted("a.b.site.com", setOf("site.com"))).isTrue()
    }

    @Test
    fun `un domaine voisin n est pas couvert`() {
        // Le piège d'une comparaison par simple suffixe : « monsite.com »
        // se termine bien par « site.com » et serait tu en silence.
        assertThat(CaptchaMuteList.isMuted("monsite.com", setOf("site.com"))).isFalse()
        assertThat(CaptchaMuteList.isMuted("site.com.attaquant.net", setOf("site.com"))).isFalse()
    }

    @Test
    fun `la comparaison ignore le www et la casse des deux cotes`() {
        assertThat(CaptchaMuteList.isMuted("WWW.Site.com", setOf("site.com"))).isTrue()
        assertThat(CaptchaMuteList.isMuted("site.com", setOf("https://www.SITE.com/"))).isTrue()
    }

    @Test
    fun `une liste vide ne met rien en sourdine`() {
        assertThat(CaptchaMuteList.isMuted("site.com", emptySet())).isFalse()
        assertThat(CaptchaMuteList.isMuted(null, setOf("site.com"))).isFalse()
    }

    @Test
    fun `ajouter deux formes du meme site ne cree qu une entree`() {
        var l = CaptchaMuteList.add(emptySet(), "https://www.site.com/page")
        l = CaptchaMuteList.add(l, "site.com")
        l = CaptchaMuteList.add(l, "SITE.COM")
        assertThat(l).containsExactly("site.com")
    }

    @Test
    fun `une saisie illisible laisse la liste inchangee`() {
        val l = setOf("site.com")
        assertThat(CaptchaMuteList.add(l, "pas un domaine")).isEqualTo(l)
        assertThat(CaptchaMuteList.add(l, "   ")).isEqualTo(l)
    }

    @Test
    fun `retirer accepte n importe quelle forme de l entree`() {
        val l = setOf("site.com", "autre.net")
        assertThat(CaptchaMuteList.remove(l, "https://www.site.com/x")).containsExactly("autre.net")
    }

    @Test
    fun `l affichage est range et sans doublon`() {
        assertThat(CaptchaMuteList.sorted(setOf("zeta.com", "www.alpha.com", "alpha.com")))
            .containsExactly("alpha.com", "zeta.com").inOrder()
    }

    @Test
    fun `la sourdine l emporte sur une action lancee par l utilisateur`() {
        // Contrat de la politique : c'est le sens même du réglage. Ce test
        // relie la liste à la décision, pour qu'un futur réordonnancement
        // des règles ne passe pas inaperçu.
        val action = CaptchaPolicy.decide(
            CaptchaPolicy.Context(
                userInitiated = true,
                headlessAttempted = false,
                sourceMuted = CaptchaMuteList.isMuted("cdn.site.com", setOf("site.com")),
                autoOpenEnabled = true,
            ),
        )
        assertThat(action).isEqualTo(CaptchaPolicy.Action.IGNORE)
    }
}
