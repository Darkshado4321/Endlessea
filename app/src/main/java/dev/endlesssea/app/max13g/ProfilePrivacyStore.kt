package dev.endlesssea.app.max13g

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * §max13g — réglages vie privée par profil, magasin dédié `es_privacy_g`
 * (même patron que `ProfileExtrasStore`: aucune migration Room, aucun
 * secret — ni PIN, ni jeton, ni phrase de passe). Tout est opt-in :
 * l'absence d'entrée vaut les défauts sûrs, donc les profils existants ne
 * changent pas de comportement. Export/import revalidés : un fichier
 * artisanal ne peut ni lever une limite enfant ni activer un secret.
 */
data class ProfilePrivacy(
    val incognito: IncognitoSettings = IncognitoSettings(),
    val notificationPrivacy: NotificationPrivacy = NotificationPrivacy.FULL,
    val lockDelay: LockDelay = LockDelay.IMMEDIATE,
    /** Masquer l'aperçu dans les applications récentes pour ce profil. */
    val hideInRecents: Boolean = false,
    /** Déverrouillage biométrique opt-in (tranche 15 F). */
    val biometricUnlock: Boolean = false,
    /** Limites enfant ; null si le profil n'est pas un profil enfant. */
    val childLimits: ChildLimits? = null,
) {
    fun toJson(): String {
        val o = JSONObject()
        o.put("incognitoGlobal", incognito.global)
        o.put("incognitoAdult", incognito.forAdultContent.name)
        o.put("skipHistory", incognito.skipHistory)
        o.put("skipSearch", incognito.skipSearchHistory)
        o.put("skipTracker", incognito.skipTrackerSync)
        o.put("skipReco", incognito.skipRecommendations)
        o.put("notifPrivacy", notificationPrivacy.name)
        o.put("lockDelay", lockDelay.name)
        o.put("hideRecents", hideInRecents)
        o.put("biometric", biometricUnlock)
        childLimits?.let { c ->
            val cj = JSONObject()
            c.maxAgeRating?.let { cj.put("maxAge", it) }
            cj.put("blocked", JSONArray(c.blockedMediaIds.toList()))
            c.dailyBudgetMinutes?.let { cj.put("budgetMin", it) }
            c.allowedFromMinute?.let { cj.put("fromMin", it) }
            c.allowedUntilMinute?.let { cj.put("untilMin", it) }
            cj.put("exitCode", c.exitRequiresAdultCode)
            cj.put("settingsLocked", c.settingsLocked)
            cj.put("extensionsLocked", c.extensionsLocked)
            cj.put("downloadsLocked", c.downloadsLocked)
            cj.put("searchLocked", c.freeSearchLocked)
            cj.put("autoplay", c.autoplayNext)
            cj.put("hideUnrated", c.hideUnrated)
            o.put("child", cj)
        }
        return o.toString()
    }

    companion object {
        fun fromJson(raw: String?): ProfilePrivacy {
            if (raw.isNullOrBlank()) return ProfilePrivacy()
            return runCatching {
                val o = JSONObject(raw)
                val child = o.optJSONObject("child")?.let { cj ->
                    val blocked = cj.optJSONArray("blocked")
                    ChildLimits(
                        maxAgeRating = if (cj.has("maxAge")) cj.optInt("maxAge") else 12,
                        blockedMediaIds = buildSet {
                            if (blocked != null) {
                                for (i in 0 until blocked.length()) {
                                    blocked.optString(i).takeIf { it.isNotBlank() }
                                        ?.let { add(it) }
                                }
                            }
                        },
                        dailyBudgetMinutes =
                            if (cj.has("budgetMin")) cj.optInt("budgetMin") else null,
                        allowedFromMinute =
                            if (cj.has("fromMin")) cj.optInt("fromMin") else null,
                        allowedUntilMinute =
                            if (cj.has("untilMin")) cj.optInt("untilMin") else null,
                        exitRequiresAdultCode = cj.optBoolean("exitCode", true),
                        settingsLocked = cj.optBoolean("settingsLocked", true),
                        extensionsLocked = cj.optBoolean("extensionsLocked", true),
                        downloadsLocked = cj.optBoolean("downloadsLocked", true),
                        freeSearchLocked = cj.optBoolean("searchLocked", false),
                        autoplayNext = cj.optBoolean("autoplay", false),
                        hideUnrated = cj.optBoolean("hideUnrated", true),
                    ).sanitize()
                }
                ProfilePrivacy(
                    incognito = IncognitoSettings(
                        global = o.optBoolean("incognitoGlobal", false),
                        forAdultContent = runCatching {
                            TriState.valueOf(o.optString("incognitoAdult", "AUTO"))
                        }.getOrDefault(TriState.AUTO),
                        skipHistory = o.optBoolean("skipHistory", true),
                        skipSearchHistory = o.optBoolean("skipSearch", true),
                        skipTrackerSync = o.optBoolean("skipTracker", true),
                        skipRecommendations = o.optBoolean("skipReco", true),
                    ),
                    notificationPrivacy = runCatching {
                        NotificationPrivacy.valueOf(o.optString("notifPrivacy", "FULL"))
                    }.getOrDefault(NotificationPrivacy.FULL),
                    lockDelay = runCatching {
                        LockDelay.valueOf(o.optString("lockDelay", "IMMEDIATE"))
                    }.getOrDefault(LockDelay.IMMEDIATE),
                    hideInRecents = o.optBoolean("hideRecents", false),
                    biometricUnlock = o.optBoolean("biometric", false),
                    childLimits = child,
                )
            }.getOrDefault(ProfilePrivacy())
        }
    }
}

class ProfilePrivacyStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun privacy(profileId: String): ProfilePrivacy =
        ProfilePrivacy.fromJson(prefs.getString(profileId, null))

    fun setPrivacy(profileId: String, privacy: ProfilePrivacy) {
        prefs.edit().putString(profileId, privacy.toJson()).apply()
    }

    fun clearProfile(profileId: String) {
        prefs.edit().remove(profileId).apply()
    }

    /** Compteurs d'échec PIN persistés (survivent au redémarrage). */
    fun pinGuard(scope: String): PinGuardState =
        PinGuardState.parse(prefs.getString(GUARD_PREFIX + scope, null))

    fun setPinGuard(scope: String, state: PinGuardState) {
        prefs.edit().putString(GUARD_PREFIX + scope, state.serialize()).apply()
    }

    fun exportEntries(): Map<String, String> =
        prefs.all.entries
            .filter { !it.key.startsWith(GUARD_PREFIX) }
            .mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
            .toMap()

    fun importEntries(entries: Map<String, String>, merge: Boolean) {
        val edit = prefs.edit()
        if (!merge) edit.clear()
        entries.forEach { (k, v) ->
            if (k.isNotBlank() && k.length <= 200 && v.length <= 20_000 &&
                !k.startsWith(GUARD_PREFIX)
            ) {
                edit.putString(k, ProfilePrivacy.fromJson(v).toJson())
            }
        }
        edit.apply()
    }

    companion object {
        const val FILE = "es_privacy_g"
        private const val GUARD_PREFIX = "guard:"
    }
}
