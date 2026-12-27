package dev.endlesssea.app.max13g

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.MessageDigest
import java.security.SecureRandom

/** §max13g — tests purs vie privée / sauvegarde / sync / profils. */
class Max13gPrivacyTest {

    // ------------------------------------------------------------ PinGuard
    @Test
    fun pinGuardDelaysExponentiallyAndNeverForever() {
        var state = PinGuardState()
        val now = 1_000_000L
        repeat(PinGuard.FREE_ATTEMPTS) { state = PinGuard.onFailure(state, now) }
        assertTrue(PinGuard.canAttempt(state, now))
        state = PinGuard.onFailure(state, now)
        assertFalse(PinGuard.canAttempt(state, now))
        assertTrue(PinGuard.canAttempt(state, now + PinGuard.BASE_DELAY_MS))
        repeat(30) { state = PinGuard.onFailure(state, now) }
        assertTrue(PinGuard.remainingLockMs(state, now) <= PinGuard.MAX_DELAY_MS)
        assertEquals(PinGuardState(), PinGuard.onSuccess())
    }

    @Test
    fun pinGuardStateSurvivesSerialization() {
        val state = PinGuardState(7, 123_456L)
        assertEquals(state, PinGuardState.parse(state.serialize()))
        assertEquals(PinGuardState(), PinGuardState.parse("garbage"))
        assertEquals(PinGuardState(), PinGuardState.parse(null))
    }

    @Test
    fun weakPinsAreRefused() {
        listOf("1234", "0000", "1212", "1998", "123456", "4321", "1111")
            .forEach { assertTrue(it, WeakPin.isWeak(it)) }
        listOf("4821", "739201", "5814").forEach {
            assertFalse(it, WeakPin.isWeak(it))
        }
    }

    @Test
    fun appLockHashV2AndLegacyMigration() {
        val stored = AppLockHash.create("4821")
        assertTrue(stored.startsWith("v2:"))
        assertTrue(AppLockHash.verify("4821", stored))
        assertFalse(AppLockHash.verify("4822", stored))
        assertFalse(AppLockHash.needsUpgrade(stored))
        // Ancien format SHA-256 non salé : vérifiable une fois, à migrer.
        val legacy = MessageDigest.getInstance("SHA-256")
            .digest("endless-sea-lock:4821".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(AppLockHash.verify("4821", legacy))
        assertTrue(AppLockHash.needsUpgrade(legacy))
        assertFalse(AppLockHash.verify("4821", "nimporte"))
        assertFalse(AppLockHash.verify("", stored))
    }

    // -------------------------------------------------------- enveloppe v3
    @Test
    fun envelopeRoundTripAndTamperDetection() {
        val plain = """{"library":[1,2,3]}"""
        val sealed = BackupEnvelopeV3.encrypt(plain, "phrase longue de test !")
        assertTrue(BackupEnvelopeV3.isV3(sealed))
        assertFalse(sealed.contains("library"))
        assertEquals(plain, BackupEnvelopeV3.decrypt(sealed, "phrase longue de test !"))
        // Espace final = autre phrase (plus de trim silencieux).
        try {
            BackupEnvelopeV3.decrypt(sealed, "phrase longue de test ! ")
            fail("aurait dû échouer")
        } catch (expected: IllegalArgumentException) {
            // attendu
        }
        // En-tête altéré (itérations abaissées) : AAD casse l'authentification.
        val tampered = sealed.replace(
            "iterations=${BackupEnvelopeV3.ITERATIONS}", "iterations=100000",
        )
        try {
            BackupEnvelopeV3.decrypt(tampered, "phrase longue de test !")
            fail("aurait dû échouer")
        } catch (expected: IllegalArgumentException) {
            // attendu
        }
    }

    @Test
    fun passphraseStrengthAndRecoveryCode() {
        assertEquals(
            PassphraseStrength.Level.TOO_WEAK,
            PassphraseStrength.assess("123456").level,
        )
        assertEquals(
            PassphraseStrength.Level.STRONG,
            PassphraseStrength.assess("correct cheval batterie agrafe 42 !").level,
        )
        val code = RecoveryCode.generate(SecureRandom(byteArrayOf(1, 2, 3)))
        assertTrue(RecoveryCode.isValid(code))
        assertTrue(RecoveryCode.isValid(code.lowercase().replace("-", " ")))
        val replacement = if (code.last() == 'A') 'B' else 'A'
        assertFalse(RecoveryCode.isValid(code.dropLast(1) + replacement))
        assertNotEquals(code, RecoveryCode.generate())
    }

    // ------------------------------------------------------------ expurgation
    @Test
    fun redactorMasksSecrets() {
        val dirty = """
            Authorization: Bearer abcdefgh12345678
            GET https://source.example/v.mp4?token=SECRET123&x=1
            user lea@example.com path /storage/emulated/0/Movies/x.mkv
            {"api_key":"K123","title":"visible"}
            nas 192.168.1.42:8096 jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signaturepart
        """.trimIndent()
        val clean = Redactor.redact(dirty)
        listOf("SECRET123", "lea@example.com", "192.168.1.42", "K123", "abcdefgh12345678")
            .forEach { assertFalse(it, clean.contains(it)) }
        assertTrue(clean.contains("visible"))
    }

    // ------------------------------------------------------------ décisions
    @Test
    fun incognitoDecisions() {
        val auto = IncognitoSettings()
        assertTrue(IncognitoPolicy.shouldRecordHistory(auto, adultContent = false, true))
        assertFalse(IncognitoPolicy.shouldRecordHistory(auto, adultContent = true, true))
        val global = IncognitoSettings(global = true)
        assertFalse(IncognitoPolicy.shouldRecordHistory(global, false, true))
        assertFalse(IncognitoPolicy.shouldRecordSearch(global))
        assertFalse(IncognitoPolicy.shouldSyncTracker(global, false))
        val off = IncognitoSettings(forAdultContent = TriState.OFF)
        assertTrue(IncognitoPolicy.shouldRecordHistory(off, adultContent = true, true))
    }

    @Test
    fun childLimitsDecisions() {
        val limits = ChildLimits(maxAgeRating = 12, dailyBudgetMinutes = 60)
        assertEquals(
            ChildBlockReason.AGE_RATING,
            ChildPolicy.mediaDecision(limits, 16, adultContent = false, "m1"),
        )
        assertEquals(
            ChildBlockReason.UNRATED,
            ChildPolicy.mediaDecision(limits, null, adultContent = false, "m1"),
        )
        assertEquals(
            ChildBlockReason.NONE,
            ChildPolicy.mediaDecision(limits, 7, adultContent = false, "m1"),
        )
        assertEquals(
            ChildBlockReason.DAILY_BUDGET,
            ChildPolicy.timeDecision(limits, minuteOfDay = 600, watchedTodayMinutes = 60),
        )
        val night = ChildLimits(allowedFromMinute = 18 * 60, allowedUntilMinute = 60)
        assertEquals(
            ChildBlockReason.NONE,
            ChildPolicy.timeDecision(night, minuteOfDay = 30, watchedTodayMinutes = 0),
        )
        assertEquals(
            ChildBlockReason.OUTSIDE_HOURS,
            ChildPolicy.timeDecision(night, minuteOfDay = 600, watchedTodayMinutes = 0),
        )
        assertFalse(ChildPolicy.exitDecision(limits, targetHasPin = false, false))
        assertTrue(ChildPolicy.exitDecision(limits, targetHasPin = true, false))
    }

    @Test
    fun lockDelayDecisions() {
        assertTrue(
            LockPolicy.requiresUnlock(
                LockDelay.PROCESS_ONLY, processRestarted = true,
                lastClosedMs = 0, nowMs = 10, alreadyUnlockedThisProcess = false,
            ),
        )
        assertFalse(
            LockPolicy.requiresUnlock(
                LockDelay.FIVE_MINUTES, processRestarted = false,
                lastClosedMs = 0, nowMs = 60_000, alreadyUnlockedThisProcess = true,
            ),
        )
        assertTrue(
            LockPolicy.requiresUnlock(
                LockDelay.FIVE_MINUTES, processRestarted = false,
                lastClosedMs = 0, nowMs = 6 * 60_000, alreadyUnlockedThisProcess = true,
            ),
        )
    }

    // ------------------------------------------------------------ conflits
    @Test
    fun syncConflictsArePresentedNotSilentlyResolved() {
        fun item(id: String, fp: String?) = SyncItem(id, "library", id, fp)
        val base = listOf(item("a", "1"), item("b", "1"), item("c", "1"))
        val local = listOf(item("a", "2"), item("b", "1"), item("d", "1"))
        val remote = listOf(item("a", "3"), item("b", "2"), item("c", "2"))
        val conflicts = SyncConflictPlanner.plan(base, local, remote)
        val byId = conflicts.associateBy { it.id }
        assertEquals(ConflictKind.BOTH_CHANGED, byId["a"]?.conflict)
        assertEquals(ResolutionChoice.MERGE, byId["a"]?.suggested)
        assertEquals(ConflictKind.REMOTE_CHANGED, byId["b"]?.conflict)
        assertEquals(ConflictKind.DELETE_VS_EDIT, byId["c"]?.conflict)
        assertEquals(ConflictKind.LOCAL_ONLY_NEW, byId["d"]?.conflict)
        assertFalse(SyncConflictPlanner.isSafeToAutoApply(conflicts))
    }

    @Test
    fun backupSelectionNeverExportsSecretsInPlaintext() {
        val plain = BackupSelection(includeSecrets = true, encrypted = false)
        assertFalse(BackupSection.SECRETS in plain.effectiveSections())
        assertTrue(plain.secretsRefusedReasonFr() != null)
        val sealed = BackupSelection(includeSecrets = true, encrypted = true)
        assertTrue(BackupSection.SECRETS in sealed.effectiveSections())
        assertFalse(
            BackupDestinationPolicy.plaintextAllowed(
                BackupDestination.PUBLIC_DOCUMENTS,
            ),
        )
        assertTrue(
            BackupDestinationPolicy.warningFr(
                BackupDestination.PUBLIC_DOCUMENTS, encrypted = false,
            ) != null,
        )
    }

    @Test
    fun secretClassifierIsDenyByDefault() {
        assertTrue(SecretKeyClassifier.isSecretKey("webdav_password"))
        assertTrue(SecretKeyClassifier.isSecretKey("future_service_token"))
        assertTrue(SecretKeyClassifier.isSecretKey("app_lock_hash"))
        assertFalse(SecretKeyClassifier.isSecretKey("theme_mode"))
        assertFalse(SecretKeyClassifier.isSecretKey("author_sort"))
    }

    @Test
    fun restorePreviewCountsWithoutWriting() {
        fun item(id: String, fp: String) = SyncItem(id, "library", id, fp)
        val preview = RestorePlanner.preview(
            current = listOf(item("a", "1"), item("b", "1")),
            incoming = listOf(item("a", "1"), item("b", "2"), item("c", "1")),
            sectionsPresent = setOf(BackupSection.LIBRARY),
            checksumOk = true,
        )
        assertEquals(1, preview.added)
        assertEquals(1, preview.changed)
        assertEquals(1, preview.identical)
        assertEquals(0, preview.removedOnReplace)
        val sum = RestorePlanner.checksum("abc")
        assertTrue(RestorePlanner.verifyChecksum("abc", sum))
        assertFalse(RestorePlanner.verifyChecksum("abd", sum))
    }
}
