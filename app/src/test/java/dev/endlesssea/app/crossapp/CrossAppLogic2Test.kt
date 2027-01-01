package dev.endlesssea.app.crossapp

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §chantier K (suite) — tests purs écrits, **non lancés** (sans
 * compilation) ; à exécuter par le parent.
 */
class CrossAppLogic2Test {

    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    // ---- Nouveautés ----

    @Test
    fun `inbox snooze reappears and mark all is undoable`() {
        val items = listOf(
            InboxItem("a", "t1", "Série A", "S01E02", now - day),
            InboxItem("b", "t2", "Série B", "S01E01", now - 2 * day),
            InboxItem("c", "t3", "Série C", null, now, pinned = true),
        )
        val snoozed = items.map {
            if (it.id == "a") InboxTriage.snooze(it, now + day) else it
        }
        assertThat(InboxTriage.visible(snoozed, now).map { it.id })
            .containsExactly("b", "c")
        assertThat(InboxTriage.visible(snoozed, now + day).map { it.id })
            .containsExactly("a", "b", "c")
        val (marked, touched) = InboxTriage.markAll(
            items, setOf("a", "b", "c"), InboxState.IGNORED,
        )
        assertThat(touched).containsExactly("a", "b") // épinglé protégé
        assertThat(InboxTriage.unmarkAll(marked, touched).count {
            it.state == InboxState.UNREAD
        }).isEqualTo(3)
        assertThat(InboxTriage.badgeLabel(150)).isEqualTo("99+")
    }

    // ---- Préférences par titre ----

    @Test
    fun `title preferences resolve with provenance`() {
        val global = GlobalPlaybackDefaults(playbackSpeed = 1.25f, autoSkipIntro = true)
        val own = TitlePreferences("t1", playbackSpeed = 1.5f, subtitleOffsetMs = 800L)
        val effective = TitlePreferencesResolver.resolve(own, global)
        assertThat(effective.playbackSpeed).isEqualTo(1.5f)
        assertThat(effective.autoSkipIntro).isTrue()
        assertThat(effective.overridden).containsExactly("vitesse", "décalage des sous-titres")
        val fromGlobal = TitlePreferencesResolver.resolve(null, global)
        assertThat(fromGlobal.speedLabelFr()).contains("global")
        assertThat(TitlePreferences("t2").isAllGlobal()).isTrue()
    }

    // ---- Veille douce ----

    @Test
    fun `sleep fade curve and extension`() {
        val plan = SleepFadePlan(triggerAtMs = now + 60_000L, fadeDurationMs = 60_000L)
        assertThat(plan.fadeFactor(now)).isEqualTo(1f)
        val mid = plan.fadeFactor(now + 30_000L)
        assertThat(mid).isWithin(0.01f).of(0.5f)
        assertThat(plan.fadeFactor(now + 60_000L)).isEqualTo(0f)
        val extended = plan.extend(now + 50_000L, extraMs = 600_000L)
        assertThat(extended.triggerAtMs).isEqualTo(now + 660_000L)
    }

    @Test
    fun `shake detector needs two peaks and cools down`() {
        val detector = ShakeDetector()
        assertThat(detector.onSample(30f, 0f, 0f, atMs = 0L)).isFalse()
        assertThat(detector.onSample(30f, 0f, 0f, atMs = 50L)).isFalse() // même pic
        assertThat(detector.onSample(30f, 0f, 0f, atMs = 300L)).isTrue()
        assertThat(detector.onSample(30f, 0f, 0f, atMs = 600L)).isFalse() // anti-rebond
        assertThat(detector.onSample(0f, 0f, 9.8f, atMs = 5_000L)).isFalse() // repos
    }

    // ---- Rappels ----

    @Test
    fun `quiet hours push reminder to morning`() {
        val quiet = QuietHours(enabled = true, startMinute = 22 * 60, endMinute = 8 * 60)
        assertThat(quiet.contains(23 * 60)).isTrue()
        assertThat(quiet.contains(12 * 60)).isFalse()
        assertThat(quiet.minutesUntilEnd(23 * 60)).isEqualTo(9 * 60)
        val reminder = WatchReminder(
            "r1", ReminderKind.NEW_EPISODE, "t1", "Nouvel épisode", fireAtMs = now,
        )
        val effective = ReminderPlanner.effectiveFireAtMs(reminder, quiet) { 23 * 60 }
        assertThat(effective).isEqualTo(now + 9 * 3_600_000L)
        val repeated = reminder.copy(repeatUntilWatched = true, maxRepeats = 2)
        val after = ReminderPlanner.afterShown(repeated, now, watched = false)
        assertThat(after.done).isFalse()
        assertThat(ReminderPlanner.afterShown(repeated, now, watched = true).done).isTrue()
    }

    // ---- Fichiers locaux ----

    @Test
    fun `natural sort puts episode 2 before 10`() {
        val entries = listOf(
            LocalFileEntry("1", "Épisode 10.mkv", "/s", 10L, 0L),
            LocalFileEntry("2", "Épisode 2.mkv", "/s", 10L, 0L),
            LocalFileEntry("3", ".caché.mkv", "/s", 10L, 0L),
        )
        val sorted = LocalFilesOrganizer.sort(entries, LocalSortOptions())
        assertThat(sorted.map { it.id }).containsExactly("2", "1", "3").inOrder()
        assertThat(LocalFilesOrganizer.breadcrumb("/Séries/Frieren"))
            .containsExactly("Séries" to "/Séries", "Frieren" to "/Séries/Frieren")
    }

    @Test
    fun `duplicates confirmed vs probable and rename collisions`() {
        val entries = listOf(
            LocalFileEntry("a", "ep1.mkv", "/s", 100L, 1L, contentHash = "h1"),
            LocalFileEntry("b", "ep1 (copie).mkv", "/s", 100L, 2L, contentHash = "h1"),
            LocalFileEntry("c", "ep2.mkv", "/s", 200L, 1L, durationMs = 1000L),
            LocalFileEntry("d", "ep2 bis.mkv", "/s", 200L, 2L, durationMs = 1000L),
        )
        val groups = LocalFilesOrganizer.findDuplicates(entries)
        assertThat(groups).hasSize(2)
        assertThat(groups.count { it.confirmedByHash }).isEqualTo(1)
        val previews = LocalFilesOrganizer.renamePreview(
            entries.take(2), "{titre} {n}",
            values = mapOf("a" to mapOf("titre" to "Frieren"), "b" to mapOf("titre" to "Frieren")),
        )
        assertThat(previews.map { it.newName })
            .containsExactly("Frieren 01.mkv", "Frieren 02.mkv").inOrder()
        assertThat(previews.none { it.collision }).isTrue()
    }

    // ---- Sauvegardes ----

    @Test
    fun `gfs retention keeps daily weekly monthly representatives`() {
        val snapshots = (0 until 40).map { i ->
            BackupSnapshot("s$i", now - i * day, 100L, mapOf("biblio" to "abc"))
        }
        val (kept, dropped) = BackupRetention.plan(
            snapshots,
            RetentionPolicy(keepDaily = 7, keepWeekly = 4, keepMonthly = 2),
            dayKey = { "d${(now - it) / day}" },
            weekKey = { "w${(now - it) / (7 * day)}" },
            monthKey = { "m${(now - it) / (30 * day)}" },
        )
        assertThat(kept.map { it.id }).contains("s0")
        assertThat(kept.size).isLessThan(snapshots.size)
        assertThat(kept.size + dropped.size).isEqualTo(snapshots.size)
        assertThat(BackupRetention.isStale(snapshots, now)).isFalse()
        assertThat(BackupRetention.isStale(emptyList(), now)).isTrue()
    }

    @Test
    fun `backup verify and restore diff are honest`() {
        val snapshot = BackupSnapshot(
            "s1", now, 100L,
            mapOf("biblio" to "aaa", "historique" to "bbb", "réglages" to "ccc"),
        )
        val report = BackupVerifier.verify(
            snapshot,
            mapOf("biblio" to "aaa", "historique" to "XXX"),
        )
        assertThat(report.restorable).isTrue()
        assertThat(report.states["historique"]).isEqualTo(SectionVerifyState.CORRUPTED)
        assertThat(report.states["réglages"]).isEqualTo(SectionVerifyState.MISSING)
        val diff = BackupVerifier.restoreDiff(
            snapshot,
            mapOf("biblio" to "aaa", "historique" to "zzz", "local" to "ddd"),
        )
        assertThat(diff.unchanged).containsExactly("biblio")
        assertThat(diff.changed).containsExactly("historique")
        assertThat(diff.added).containsExactly("réglages")
        assertThat(diff.keptLocalOnly).containsExactly("local")
    }

    // ---- Accessibilité ----

    @Test
    fun `contrast ratio and scrim`() {
        val ratio = ContrastChecker.contrastRatio(0xFFFFFFFF.toInt(), 0xFF000000.toInt())
        assertThat(ratio).isWithin(0.1).of(21.0)
        assertThat(ContrastChecker.grade(ratio)).isEqualTo(ContrastChecker.ContrastGrade.AAA)
        assertThat(ContrastChecker.scrimOpacityForText(0xFF000000.toInt())).isEqualTo(0f)
        assertThat(ContrastChecker.scrimOpacityForText(0xFFFFFFFF.toInt()))
            .isGreaterThan(0.3f)
        val profile = AccessibilityProfile(reduceMotion = true, largerTouchTargets = true)
        assertThat(profile.animationDurationMs(300)).isEqualTo(0)
        assertThat(profile.minTouchTargetDp()).isEqualTo(56)
    }

    // ---- Notes et souvenirs ----

    @Test
    fun `notes search trash export`() {
        val notes = listOf(
            TitleNote("n1", "t1", text = "Théorie sur le démon", tags = setOf("théorie"),
                pinned = true, createdAtMs = now, updatedAtMs = now),
            TitleNote("n2", "t1", text = "Revoir la scène", atPositionMs = 754_000L,
                createdAtMs = now, updatedAtMs = now - day),
        )
        assertThat(TitleNotes.search(notes, "demon")).hasSize(1)
        assertThat(TitleNotes.active(notes).first().id).isEqualTo("n1")
        val trashed = notes.map { if (it.id == "n1") TitleNotes.trash(it, now) else it }
        assertThat(TitleNotes.active(trashed)).hasSize(1)
        val markdown = TitleNotes.exportMarkdown(notes, { "Frieren" }) { "12:34" }
        assertThat(markdown).contains("## Frieren")
        assertThat(markdown).contains("[12:34]")
    }

    @Test
    fun `memories on this day and forgotten`() {
        val events = listOf(
            WatchMemoryEvent("t1", "Frieren", "S01E05", now - 365 * day),
            WatchMemoryEvent("t2", "Vinland", "S01E03", now - 200 * day),
        )
        val memories = WatchMemories.build(
            events, now,
            dayOfYear = { ((it / day) % 365).toInt() },
            yearOf = { 2026 - ((now - it) / (365 * day)).toInt() },
        )
        assertThat(memories.map { it.kind }).contains(MemoryKind.ON_THIS_DAY)
        assertThat(memories.map { it.kind }).contains(MemoryKind.FORGOTTEN)
    }
}
