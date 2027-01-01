package dev.endlesssea.app.captcha

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §captcha (ES-009) : notifications groupées, état persisté sans hôte,
 * source adulte ou inconnue secrète et sans nom d'hôte.
 *
 * Ne teste que la logique pure de [CaptchaNotificationLogic] : le post
 * Android (groupe, `setDeleteIntent`, récepteur) n'est pas simulé ici.
 */
class CaptchaNotifierLogicTest {

    private fun key(host: String) =
        CaptchaNotificationLogic.hostKey(host, "https://$host/verification")

    @Test
    fun `two simultaneous challenges get two distinct grouped notifications`() {
        // Le défaut corrigé : un identifiant unique écrasait le défi
        // précédent dès qu'un deuxième hôte demandait une vérification.
        val first = CaptchaNotificationLogic.upsert(emptyList(), key("un.test"), false, 1_000L)
        val second = CaptchaNotificationLogic.upsert(first.entries, key("deux.test"), false, 2_000L)

        assertThat(second.entries).hasSize(2)
        assertThat(second.entry.notificationId).isNotEqualTo(first.entry.notificationId)
        val summary = CaptchaNotificationLogic.summaryFor(second.entries)
        assertThat(summary).isNotNull()
        assertThat(summary!!.count).isEqualTo(2)
        assertThat(summary.text).contains("2")
        // Le résumé ne nomme aucun hôte.
        assertThat(summary.text).doesNotContain("un.test")
        assertThat(summary.text).doesNotContain("deux.test")
    }

    @Test
    fun `the same host updates its notification instead of stacking`() {
        val first = CaptchaNotificationLogic.upsert(emptyList(), key("un.test"), false, 1_000L)
        val again = CaptchaNotificationLogic.upsert(first.entries, key("www.un.test"), false, 9_000L)

        assertThat(again.entries).hasSize(1)
        assertThat(again.entry.notificationId).isEqualTo(first.entry.notificationId)
        // Pas de résumé pour un seul défi : il ferait doublon.
        assertThat(CaptchaNotificationLogic.summaryFor(again.entries)).isNull()
    }

    @Test
    fun `notification ids avoid taken ids and the summary id`() {
        val hostKey = key("collision.test")
        val natural = CaptchaNotificationLogic.notificationId(hostKey, emptySet())
        val probed = CaptchaNotificationLogic.notificationId(hostKey, setOf(natural))
        assertThat(probed).isNotEqualTo(natural)
        assertThat(probed).isNotEqualTo(CaptchaNotificationLogic.SUMMARY_ID)
        assertThat(natural).isAtLeast(CaptchaNotificationLogic.ID_BASE)
        assertThat(natural)
            .isLessThan(CaptchaNotificationLogic.ID_BASE + CaptchaNotificationLogic.ID_RANGE)
    }

    @Test
    fun `an adult source is secret and never named, even in the summary`() {
        assertThat(CaptchaNotificationLogic.childVisibility(true))
            .isEqualTo(CaptchaPolicy.VISIBILITY_SECRET)
        assertThat(CaptchaNotificationLogic.childVisibility(false))
            .isEqualTo(CaptchaPolicy.VISIBILITY_PRIVATE)
        assertThat(CaptchaNotificationLogic.childText("adulte.test", sourceIsNsfw = true))
            .doesNotContain("adulte.test")
        assertThat(CaptchaNotificationLogic.childText("public.test", sourceIsNsfw = false))
            .contains("public.test")

        val adult = CaptchaNotificationLogic.upsert(emptyList(), key("adulte.test"), true, 1_000L)
        val mixed = CaptchaNotificationLogic.upsert(adult.entries, key("public.test"), false, 2_000L)
        assertThat(CaptchaNotificationLogic.summaryFor(mixed.entries)!!.visibility)
            .isEqualTo(CaptchaPolicy.VISIBILITY_SECRET)
    }

    @Test
    fun `secrecy is monotonic for a pending entry`() {
        // D'abord inconnu donc secret, puis reconnu public : la
        // notification en attente ne redevient pas visible verrouillée.
        val first = CaptchaNotificationLogic.upsert(emptyList(), key("un.test"), true, 1_000L)
        val second = CaptchaNotificationLogic.upsert(first.entries, key("un.test"), false, 2_000L)
        assertThat(second.entry.sourceIsNsfw).isTrue()
    }

    @Test
    fun `persisted state round-trips without any host name or url`() {
        val first = CaptchaNotificationLogic.upsert(emptyList(), key("adulte.test"), true, 1_000L)
        val second = CaptchaNotificationLogic.upsert(first.entries, key("public.test"), false, 2_000L)

        val encoded = CaptchaNotificationLogic.encode(second.entries)
        assertThat(encoded).doesNotContain("adulte")
        assertThat(encoded).doesNotContain("public")
        assertThat(encoded).doesNotContain("https")
        assertThat(CaptchaNotificationLogic.decode(encoded)).isEqualTo(second.entries)
    }

    @Test
    fun `corrupt persisted state is ignored line by line`() {
        val valid = CaptchaNotificationLogic.upsert(emptyList(), key("un.test"), false, 1_000L)
        val raw = listOf(
            "nimporte quoi",
            "",
            "123|2|1000|${key("deux.test")}",
            "999999999|0|1000|${key("trois.test")}",
            CaptchaNotificationLogic.encode(valid.entries),
            // Doublon de la ligne valide.
            CaptchaNotificationLogic.encode(valid.entries),
        ).joinToString("\n")
        assertThat(CaptchaNotificationLogic.decode(raw)).isEqualTo(valid.entries)
        assertThat(CaptchaNotificationLogic.decode(null)).isEmpty()
        assertThat(CaptchaNotificationLogic.decode("")).isEmpty()
    }

    @Test
    fun `dismissing a child or the summary updates the persisted state`() {
        val first = CaptchaNotificationLogic.upsert(emptyList(), key("un.test"), false, 1_000L)
        val second = CaptchaNotificationLogic.upsert(first.entries, key("deux.test"), false, 2_000L)

        val afterChild = CaptchaNotificationLogic.remove(second.entries, first.entry.notificationId)
        assertThat(afterChild).hasSize(1)
        assertThat(CaptchaNotificationLogic.summaryFor(afterChild)).isNull()

        // Écarter le résumé écarte tout le groupe.
        assertThat(
            CaptchaNotificationLogic.remove(second.entries, CaptchaNotificationLogic.SUMMARY_ID),
        ).isEmpty()
    }

    @Test
    fun `reconciliation drops entries whose notification is gone`() {
        val first = CaptchaNotificationLogic.upsert(emptyList(), key("un.test"), false, 1_000L)
        val second = CaptchaNotificationLogic.upsert(first.entries, key("deux.test"), false, 2_000L)
        // Écartée pendant que le processus était mort : seule la
        // deuxième notification est encore présente.
        val kept = CaptchaNotificationLogic.retainActive(
            second.entries,
            setOf(second.entry.notificationId, CaptchaNotificationLogic.SUMMARY_ID),
        )
        assertThat(kept.map { it.notificationId }).containsExactly(second.entry.notificationId)
    }

    @Test
    fun `pending entries are capped, oldest first`() {
        var entries = emptyList<CaptchaNotificationLogic.Entry>()
        repeat(CaptchaNotificationLogic.MAX_ENTRIES + 3) { index ->
            entries = CaptchaNotificationLogic.upsert(
                entries,
                key("hote$index.test"),
                false,
                1_000L + index,
            ).entries
        }
        assertThat(entries).hasSize(CaptchaNotificationLogic.MAX_ENTRIES)
        assertThat(entries.map { it.hostKey }).doesNotContain(key("hote0.test"))
        assertThat(entries.map { it.hostKey })
            .contains(key("hote${CaptchaNotificationLogic.MAX_ENTRIES + 2}.test"))
    }

    @Test
    fun `nsfw decision follows the declared source site`() {
        val sources = listOf(
            CaptchaNotificationLogic.SourceDescriptor("https://public.test", false),
            CaptchaNotificationLogic.SourceDescriptor("https://www.adulte.test", true),
        )
        assertThat(CaptchaNotificationLogic.sourceIsNsfw("public.test", sources)).isFalse()
        assertThat(CaptchaNotificationLogic.sourceIsNsfw("cdn.public.test", sources)).isFalse()
        assertThat(CaptchaNotificationLogic.sourceIsNsfw("adulte.test", sources)).isTrue()
        assertThat(CaptchaNotificationLogic.sourceIsNsfw("cdn.adulte.test", sources)).isTrue()
        // Frontière de point : un autre site au nom voisin ne correspond pas.
        assertThat(CaptchaNotificationLogic.hostMatches("monpublic.test", "https://public.test"))
            .isFalse()
    }

    @Test
    fun `an unknown source is treated as adult by discretion`() {
        // Le défi ne dit pas de quelle extension il vient : sans
        // rapprochement, on masque plutôt que de risquer un hôte adulte
        // sur l'écran verrouillé.
        val sources = listOf(
            CaptchaNotificationLogic.SourceDescriptor("https://public.test", false),
        )
        assertThat(CaptchaNotificationLogic.sourceIsNsfw("inconnu.test", sources)).isTrue()
        assertThat(CaptchaNotificationLogic.sourceIsNsfw(null, sources)).isTrue()
        assertThat(CaptchaNotificationLogic.sourceIsNsfw("public.test", emptyList())).isTrue()
        assertThat(
            CaptchaNotificationLogic.sourceIsNsfw(
                "public.test",
                listOf(CaptchaNotificationLogic.SourceDescriptor(null, false)),
            ),
        ).isTrue()
    }

    @Test
    fun `a host declared by both a public and an adult source stays secret`() {
        val sources = listOf(
            CaptchaNotificationLogic.SourceDescriptor("https://partage.test", false),
            CaptchaNotificationLogic.SourceDescriptor("https://partage.test", true),
        )
        assertThat(CaptchaNotificationLogic.sourceIsNsfw("partage.test", sources)).isTrue()
    }
}
