package dev.endlesssea.data.backup

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.data.db.ProfileEntity
import org.json.JSONObject
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * §backup (ES-010/011/012) — logique pure, sans Android ni Room :
 * validation de type à l'import, exclusion des secrets, aller-retour
 * de sérialisation des sections profils/thème, rétrocompatibilité
 * du décodage des préférences 2.0.29.
 *
 * Le rejet « sans effet » complet (aucune écriture) est garanti par
 * construction : parseJsonBundle valide tout avant la transaction
 * Room et les callbacks préférences/thème ; ces tests couvrent la
 * partie décisionnelle de cette validation.
 */
class BackupValidationAndSecretsTest {

    // ------------------------------------------------ validation de type

    @Test
    fun validatePrefs_rejectsWrongTypeForKnownKeys() {
        // Le cas ClassCastException au démarrage : theme_mode en chaîne.
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("theme_mode" to "sombre"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("record_history" to 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("accent" to true))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("bar_tabs" to "home,explore"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("speed" to "rapide"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("theme_mode" to null))
        }
    }

    @Test
    fun validatePrefs_acceptsExactTypesAndSafeWidening() {
        val validated = BackupPrefTypeValidator.validatePrefs(
            mapOf(
                "theme_mode" to 2,
                "record_history" to true,
                "accent" to "bleu",
                "bar_tabs" to setOf("home", "library"),
                "speed" to 1, // int -> float, anciennes sauvegardes
                "active_profile_id" to "default",
                "tracker_client_anilist" to "client-id", // clé dynamique
                "section_skin_home" to "classic", // clé dynamique
                "future_unknown_key" to "valeur", // clé inconnue, type valide
            ),
        )
        assertThat(validated["theme_mode"]).isEqualTo(2)
        assertThat(validated["speed"]).isEqualTo(1f)
        assertThat(validated["bar_tabs"]).isEqualTo(setOf("home", "library"))
    }

    @Test
    fun validatePrefs_rejectsInvalidUnknownValues() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("future_key" to listOf("a")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("future_key" to setOf(1, 2)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validatePrefs(mapOf("speed" to Float.NaN))
        }
    }

    @Test
    fun validateThemeEntries_strictKeysAndTypes() {
        val ok = BackupPrefTypeValidator.validateThemeEntries(
            mapOf(
                "theme_mode" to 3,
                "dynamic_color" to true,
                "accent_key" to "palette",
                "custom_accent_argb" to 0xFF112233L,
                "custom_themes_json" to "[]",
                "imported_theme_json" to "",
            ),
        )
        assertThat(ok["accent_key"]).isEqualTo("palette")

        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validateThemeEntries(mapOf("theme_mode" to "amoled"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupPrefTypeValidator.validateThemeEntries(mapOf("cle_inconnue" to 1))
        }
    }

    // ------------------------------------------------ décodage strict

    @Test
    fun decodePrefs_typedFormatRoundTrip() {
        val original = mapOf<String, Any?>(
            "theme_mode" to 2,
            "record_history" to false,
            "accent" to "bleu",
            "speed" to 1.5f,
            "bar_tabs" to setOf("home", "search"),
            "un_long" to 123456789012L,
        )
        val decoded = BackupJsonCodec.decodePrefs(BackupJsonCodec.encodePrefs(original))
        assertThat(decoded).containsExactlyEntriesIn(original)
    }

    @Test
    fun decodePrefs_legacyUntypedFormatStillReadable() {
        // Format historique/artisanal accepté avant la v3.
        val legacy = JSONObject(
            """{"theme_mode":2,"record_history":true,"accent":"bleu","speed":1.5,"bar_tabs":["home"]}""",
        )
        val decoded = BackupPrefTypeValidator.validatePrefs(BackupJsonCodec.decodePrefs(legacy))
        assertThat(decoded["theme_mode"]).isEqualTo(2)
        assertThat(decoded["speed"]).isEqualTo(1.5f)
        assertThat(decoded["bar_tabs"]).isEqualTo(setOf("home"))
    }

    @Test
    fun decodePrefs_rejectsMismatchedTypedValues() {
        // t annonce bool, v est une chaîne : avant, optBoolean donnait false en silence.
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.decodePrefs(JSONObject("""{"record_history":{"t":"bool","v":"oui"}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.decodePrefs(JSONObject("""{"theme_mode":{"t":"int","v":"2"}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.decodePrefs(JSONObject("""{"theme_mode":{"t":"inconnu","v":2}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.decodePrefs(JSONObject("""{"theme_mode":{"v":2}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.decodePrefs(JSONObject("""{"bar_tabs":{"t":"set","v":["home",42]}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.decodePrefs(JSONObject("""{"theme_mode":null}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.decodePrefs(JSONObject("""{"theme_mode":{"imbrique":true}}"""))
        }
    }

    @Test
    fun decodeExtensionSettings_rejectsNonStringValues() {
        val ok = BackupJsonCodec.decodeExtensionSettings(JSONObject("""{"ext.fr":{"mirror":"cdn2"}}"""))
        assertThat(ok["ext.fr"]?.get("mirror")).isEqualTo("cdn2")
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.decodeExtensionSettings(JSONObject("""{"ext.fr":{"mirror":42}}"""))
        }
    }

    // ------------------------------------------------ secrets

    @Test
    fun secretPolicy_recognizesKnownAndFutureSecrets() {
        for (key in listOf(
            "tracker_client_anilist", "tracker_client_mal",
            "jimaku_key", "anime_schedule_token", "app_lock_hash",
            "wyzie_api_key", "os_v1_api_key", "subdl_api_key",
            "subsource_api_key", "betaseries_api_key", "sub_translate_api_key",
            "jellyfin_key",
            "future_service_api_key", "future_token", "future_password",
            "webdav_password_vault", "future_lock_hash",
        )) {
            assertThat(BackupSecretPolicy.isSecretPrefKey(key)).isTrue()
        }
        for (key in listOf(
            "theme_mode", "accent", "active_profile_id", "default_tracker_service",
            "tracker_auto_mark", "metadata_language", "dns_custom_url",
        )) {
            assertThat(BackupSecretPolicy.isSecretPrefKey(key)).isFalse()
        }
    }

    @Test
    fun stripSecretPrefs_removesSecretsAndNamesThem() {
        val (cleaned, excluded) = BackupSecretPolicy.stripSecretPrefs(
            mapOf(
                "theme_mode" to 2,
                "tracker_client_anilist" to "secret-id",
                "jimaku_key" to "secret-key",
            ),
        )
        assertThat(cleaned.keys).containsExactly("theme_mode")
        assertThat(excluded).containsExactly("jimaku_key", "tracker_client_anilist")
    }

    @Test
    fun stripSecretExtensionSettings_filtersPerKey() {
        val (cleaned, excluded) = BackupSecretPolicy.stripSecretExtensionSettings(
            mapOf("ext.fr" to mapOf("mirror" to "cdn2", "api_token" to "secret")),
        )
        assertThat(cleaned["ext.fr"]).containsExactly("mirror", "cdn2")
        assertThat(excluded).containsExactly("ext.fr/api_token")
    }

    @Test
    fun stripProfilePin_removesHashAndSaltOnly() {
        val profile = ProfileEntity(
            id = "enfant", name = "Enfant", pinHash = "hash", pinSalt = "sel",
            nsfwAllowed = false, createdAt = 42L, position = 1,
        )
        val stripped = BackupSecretPolicy.stripProfilePin(profile)
        assertThat(stripped.pinHash).isNull()
        assertThat(stripped.pinSalt).isNull()
        assertThat(stripped.name).isEqualTo("Enfant")
        assertThat(stripped.createdAt).isEqualTo(42L)
    }

    // ------------------------------------------------ profils

    @Test
    fun profiles_roundTripSerialization() {
        val profiles = listOf(
            ProfileEntity(id = "default", name = "Principal", createdAt = 1L, position = 0),
            ProfileEntity(
                id = "enfant", name = "Enfant", avatarUri = "content://avatar",
                accentColor = 0xFF00FF00L, pinHash = "hash", pinSalt = "sel",
                nsfwAllowed = true, createdAt = 2L, position = 1,
            ),
        )
        val root = JSONObject().put(
            "profiles",
            org.json.JSONArray(profiles.map(BackupJsonCodec::profileToJson)),
        )
        assertThat(BackupJsonCodec.parseProfiles(root)).containsExactlyElementsIn(profiles).inOrder()
    }

    @Test
    fun profiles_absentSectionIsEmpty_notAnError() {
        // Sauvegarde 2.0.29 : pas de section profiles.
        assertThat(BackupJsonCodec.parseProfiles(JSONObject())).isEmpty()
    }

    @Test
    fun profiles_rejectInvalidTypesAndIncompletePin() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.parseProfiles(JSONObject("""{"profiles":[{"id":"x","name":42}]}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.parseProfiles(JSONObject("""{"profiles":[{"id":"","name":"X"}]}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.parseProfiles(
                JSONObject("""{"profiles":[{"id":"x","name":"X","pinHash":"hash"}]}"""),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.parseProfiles(
                JSONObject(
                    """{"profiles":[{"id":"x","name":"X"},{"id":"x","name":"Y"}]}""",
                ),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.parseProfiles(JSONObject("""{"profiles":["pas-un-objet"]}"""))
        }
    }

    @Test
    fun resolveActiveProfileId_fallsBackToDefaultWhenUnknown() {
        assertThat(
            BackupPrefTypeValidator.resolveActiveProfileId("enfant", setOf("default", "enfant")),
        ).isEqualTo("enfant")
        assertThat(
            BackupPrefTypeValidator.resolveActiveProfileId("disparu", setOf("default")),
        ).isEqualTo(ProfileEntity.DEFAULT_ID)
        assertThat(
            BackupPrefTypeValidator.resolveActiveProfileId(null, setOf("default")),
        ).isEqualTo(ProfileEntity.DEFAULT_ID)
    }

    @Test
    fun validatePrefs_player3AndP6KeysHaveRegisteredTypes() {
        // Tranches 3-6 : ces clés passaient comme « inconnues » (type
        // SharedPreferences quelconque accepté). Elles sont désormais
        // au registre : le bon type passe, le mauvais est refusé.
        val ok = BackupPrefTypeValidator.validatePrefs(
            mapOf(
                "player3_theme_override" to "pro",
                "player3_gesture_preset" to "tiers",
                "player3_tools_pos_set" to true,
                "player3_secondary_sub_bottom" to false,
                "player3_watched_threshold" to 85,
                "player3_still_watching" to 3,
                "player3_secondary_sub_delay_ms" to 250L,
                "es_p6_library" to "{}",
                "es_p6_profiles" to "{}",
                "dl_auto_background" to true,
                "dl_strict_offline" to false,
                "home_section_prefs_enfant" to "{}",
            ),
        )
        assertThat(ok).hasSize(12)
        for ((key, wrong) in listOf(
            "player3_watched_threshold" to "85",
            "player3_tools_pos_set" to "oui",
            "player3_secondary_sub_delay_ms" to "250",
            "es_p6_library" to 42,
            "dl_strict_offline" to 1,
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                BackupPrefTypeValidator.validatePrefs(mapOf(key to wrong))
            }
        }
    }
}
