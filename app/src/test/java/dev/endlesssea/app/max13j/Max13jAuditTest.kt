package dev.endlesssea.app.max13j

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §max13j : logique pure d'audit, aucun réseau, aucune compilation requise ici. */
class Max13jAuditTest {

    @Test fun `setting classification covers the four verdicts`() {
        assertThat(AuditInventory.classifySetting(2, 3))
            .isEqualTo(AuditInventory.SettingVerdict.UI_AND_CONSUMED)
        assertThat(AuditInventory.classifySetting(1, 0))
            .isEqualTo(AuditInventory.SettingVerdict.UI_ONLY_GHOST_SUSPECT)
        assertThat(AuditInventory.classifySetting(0, 1))
            .isEqualTo(AuditInventory.SettingVerdict.CONSUMED_NO_SETTINGS_UI)
        assertThat(AuditInventory.classifySetting(0, 0))
            .isEqualTo(AuditInventory.SettingVerdict.STORAGE_ONLY)
    }

    @Test fun `route leaf strips branch and arguments`() {
        val tabs = setOf("home", "library")
        assertThat(AuditInventory.routeLeaf("home/details/{id}", tabs)).isEqualTo("details")
        assertThat(AuditInventory.routeLeaf("branch/library/root", tabs)).isEqualTo("root")
        assertThat(AuditInventory.routeLeaf("settings", tabs)).isEqualTo("settings")
        assertThat(AuditInventory.duplicateRoutes(listOf("a", "b", "a")))
            .containsExactly("a")
        assertThat(AuditInventory.undeclaredTargets(setOf("a"), setOf("a", "b")))
            .containsExactly("b")
    }

    @Test fun `screen state gaps are ordered and retry needs error`() {
        val s = AuditInventory.ScreenStates("X", hasLoading = false, hasEmpty = true, hasError = true, hasRetry = false)
        assertThat(s.gaps).containsExactly("chargement", "réessayer").inOrder()
        assertThat(s.complete).isFalse()
        assertThat(AuditInventory.ScreenStates("Y", true, true, true, true).complete).isTrue()
    }

    @Test fun `i18n parity and phrase coverage`() {
        val p = AuditInventory.parity(setOf("a", "b"), setOf("a", "c"))
        assertThat(p.missing).containsExactly("b")
        assertThat(p.extra).containsExactly("c")
        val cov = AuditInventory.phraseCoverage(setOf("Accueil", "Inconnu", "\$n titres"), setOf("Accueil"))
        assertThat(cov.translated).isEqualTo(1)
        assertThat(cov.interpolated).isEqualTo(1)
        assertThat(cov.missing).isEqualTo(1)
    }

    @Test fun `a11y perf ratios and touch target`() {
        assertThat(AuditInventory.touchTargetOk(48)).isTrue()
        assertThat(AuditInventory.touchTargetOk(47)).isFalse()
        assertThat(AuditInventory.lifecycleCollectionRatio(0, 0).percent).isEqualTo(100)
        assertThat(AuditInventory.lazyKeyRatio(3, 4).percent).isEqualTo(75)
    }

    @Test fun `secret keys cleartext allowlist and redaction`() {
        assertThat(AuditInventory.isSecretLikeKey("jellyfin_key")).isFalse()
        assertThat(AuditInventory.isSecretLikeKey("anime_schedule_token")).isTrue()
        assertThat(AuditInventory.cleartextAllowed("cdn.bigcdn.cc", setOf("bigcdn.cc"))).isTrue()
        assertThat(AuditInventory.cleartextAllowed("bigcdn.cc.evil.example", setOf("bigcdn.cc"))).isFalse()
        assertThat(AuditInventory.redact("token=abc123 ok")).isEqualTo("token=<masqué> ok")
    }

    @Test fun `room audit finds missing schemas and steps`() {
        val audit = AuditInventory.RoomAudit(
            databaseVersion = 4,
            schemaVersionsPresent = listOf(4),
            migrationSteps = listOf(1 to 2, 2 to 3),
        )
        assertThat(audit.missingSchemas).containsExactly(1, 2, 3).inOrder()
        assertThat(audit.missingMigrationSteps).containsExactly(3 to 4)
        assertThat(audit.chainComplete).isFalse()
    }

    @Test fun `dead code entry points are not called dead`() {
        assertThat(AuditInventory.deadCodeRisk(1, isEntryPoint = true))
            .isEqualTo(AuditInventory.DeadCodeRisk.ENTRY_POINT_OR_DI)
        assertThat(AuditInventory.deadCodeRisk(1, isEntryPoint = false))
            .isEqualTo(AuditInventory.DeadCodeRisk.LIKELY_DEAD)
    }

    @Test fun `report table escapes pipes and sorts findings`() {
        val md = AuditReport.table(listOf("A|B"), listOf(listOf("x\ny")))
        assertThat(md).contains("A\\|B")
        assertThat(md).contains("x y")
        val sorted = AuditReport.prioritized(
            listOf(
                AuditReport.Finding(AuditReport.Severity.P2, "b", "e", "J"),
                AuditReport.Finding(AuditReport.Severity.P0, "a", "e", "J"),
            ),
        )
        assertThat(sorted.first().severity).isEqualTo(AuditReport.Severity.P0)
        assertThat(AuditReport.table(listOf("A"), emptyList())).contains("| — |")
    }
}
