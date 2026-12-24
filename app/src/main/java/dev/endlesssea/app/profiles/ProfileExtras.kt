package dev.endlesssea.app.profiles

import android.content.Context
import org.json.JSONObject

/**
 * §p6-profils (ES-140/141) — attributs d'espace de profil qui n'ont pas de
 * colonne Room (aucune migration dans ce chantier : le schéma et ses
 * migrations vivent hors périmètre). Magasin dédié `es_profiles_p6`,
 * inclus dans la sauvegarde via les clés préfixées `es_p6_` du
 * coordinateur. Aucun secret : ni PIN (haché en Room), ni jeton.
 *
 * Ce que le profil cloisonne déjà ailleurs et qui n'est pas dupliqué ici :
 * bibliothèque, historique, recherches, boutons de saut (Room, par
 * profileId), document d'interface et fond personnalisé (par profil,
 * tranche 2), accent et PIN et NSFW (entité profil).
 */
data class ProfileExtras(
    /** Profil enfant : NSFW verrouillé à faux, téléchargements masqués par défaut. */
    val child: Boolean = false,
    /**
     * Téléchargements : les fichiers ne portent pas de profileId (table
     * partagée, chantier téléchargements hors périmètre). Le profil choisit
     * donc une visibilité d'affichage, signalée comme telle :
     * [DownloadsVisibility.SHARED] (partagés, signalés), [SIGNALED] (visibles
     * avec mention « partagés entre profils »), [HIDDEN] (masqués dans la
     * bibliothèque de ce profil ; les fichiers ne sont pas supprimés).
     */
    val downloadsVisibility: String = DownloadsVisibility.SIGNALED,
    /** Onglet d'ouverture de la bibliothèque pour ce profil : ALL/FAV/LOCAL. */
    val startTab: String = "ALL",
) {
    /** NSFW effectif : un profil enfant ne peut jamais l'activer. */
    fun effectiveNsfwAllowed(entityNsfwAllowed: Boolean): Boolean =
        entityNsfwAllowed && !child

    fun downloadsVisible(): Boolean = downloadsVisibility != DownloadsVisibility.HIDDEN

    fun toJson(): String = JSONObject()
        .put("child", child)
        .put("downloads", downloadsVisibility)
        .put("startTab", startTab)
        .toString()

    companion object {
        fun fromJson(raw: String?): ProfileExtras {
            if (raw.isNullOrBlank()) return ProfileExtras()
            return runCatching {
                val o = JSONObject(raw)
                ProfileExtras(
                    child = o.optBoolean("child", false),
                    downloadsVisibility = DownloadsVisibility.normalize(
                        o.optString("downloads", DownloadsVisibility.SIGNALED),
                    ),
                    startTab = o.optString("startTab", "ALL")
                        .takeIf { it in setOf("ALL", "FAV", "LOCAL") } ?: "ALL",
                )
            }.getOrDefault(ProfileExtras())
        }

        /** Valeurs par défaut à la création selon le type de profil. */
        fun forNewProfile(child: Boolean): ProfileExtras =
            if (child) {
                ProfileExtras(
                    child = true,
                    downloadsVisibility = DownloadsVisibility.HIDDEN,
                )
            } else {
                ProfileExtras()
            }
    }
}

object DownloadsVisibility {
    const val SHARED = "shared"
    const val SIGNALED = "signaled"
    const val HIDDEN = "hidden"

    fun normalize(raw: String?): String = when (raw?.trim()?.lowercase()) {
        SHARED -> SHARED
        HIDDEN -> HIDDEN
        else -> SIGNALED
    }

    fun label(id: String): String = when (normalize(id)) {
        SHARED -> "Partagés"
        HIDDEN -> "Masqués dans ce profil"
        else -> "Partagés, signalés"
    }
}

/** Règles pures des profils (plafond, enfant), testables sans Android. */
object ProfilePolicy {
    /** Plafond explicite (ES-141) : au-delà, la création est refusée avec message. */
    const val MAX_PROFILES = 8

    fun canCreate(currentCount: Int): Boolean = currentCount < MAX_PROFILES

    /**
     * Un profil enfant ne peut ni activer le NSFW, ni rendre les
     * téléchargements visibles, ni se retirer le statut enfant sans le PIN
     * du profil (s'il en a un) — la vérification du PIN est faite par
     * l'appelant, cette fonction ne décide que de la règle.
     */
    fun childRestrictionApplies(extras: ProfileExtras): Boolean = extras.child

    fun sanitizeForChild(extras: ProfileExtras): ProfileExtras =
        if (!extras.child) {
            extras
        } else {
            extras.copy(downloadsVisibility = DownloadsVisibility.HIDDEN)
        }
}

class ProfileExtrasStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun extras(profileId: String): ProfileExtras =
        ProfileExtras.fromJson(prefs.getString(profileId, null))

    fun setExtras(profileId: String, extras: ProfileExtras) {
        prefs.edit()
            .putString(profileId, ProfilePolicy.sanitizeForChild(extras).toJson())
            .apply()
    }

    fun clearProfile(profileId: String) {
        prefs.edit().remove(profileId).apply()
    }

    fun exportEntries(): Map<String, String> =
        prefs.all.entries.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

    fun importEntries(entries: Map<String, String>, merge: Boolean) {
        val edit = prefs.edit()
        if (!merge) edit.clear()
        entries.forEach { (k, v) ->
            if (k.isNotBlank() && k.length <= 200 && v.length <= 5_000) {
                // Revalide/normalise : un fichier artisanal ne peut pas
                // créer un enfant aux téléchargements visibles.
                edit.putString(
                    k,
                    ProfilePolicy.sanitizeForChild(ProfileExtras.fromJson(v)).toJson(),
                )
            }
        }
        edit.apply()
    }

    companion object {
        const val FILE = "es_profiles_p6"
    }
}
