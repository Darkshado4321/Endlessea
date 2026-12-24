package dev.endlesssea.app.profiles

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.ui.library.LibraryPrefs
import dev.endlesssea.data.db.LibraryDao
import dev.endlesssea.data.db.ProfileDao
import dev.endlesssea.data.db.ProfileEntity
import dev.endlesssea.data.db.SearchHistoryDao
import dev.endlesssea.data.db.SkipDao
import dev.endlesssea.data.db.WatchHistoryDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * §profils — profil = espace complet (ES-140/141, tranche 4).
 *
 * Cloisonné par profil : bibliothèque, historique/progression, recherches,
 * boutons de saut (Room), document d'interface et fond (tranche 2), accent,
 * PIN, NSFW, tris/vues/verrous de bibliothèque ([LibraryPrefs]) et attributs
 * d'espace ([ProfileExtras]: enfant, visibilité des téléchargements,
 * onglet de départ). Partagé et signalé comme tel : les fichiers
 * téléchargés (pas de profileId en table), les catégories personnalisées
 * globales et les comptes de suivi — l'interface le dit au lieu de simuler
 * un cloisonnement absent.
 *
 * Suppression = cascade explicite sans orphelins (voir [delete]) ; plafond
 * [ProfilePolicy.MAX_PROFILES]; profil par défaut protégé.
 */

/** Compte rendu de suppression en cascade (ou aperçu avant suppression). */
data class ProfileDeletionReport(
    val profileId: String,
    val libraryCount: Int,
    val historyCount: Int,
    val searchCount: Int,
    val skipButtonCount: Int,
) {
    val total: Int get() = libraryCount + historyCount + searchCount + skipButtonCount
}
@Singleton
class ProfileRepository @Inject constructor(
    private val dao: ProfileDao,
    private val prefs: AppPrefs,
    private val libraryDao: LibraryDao,
    private val historyDao: WatchHistoryDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val skipDao: SkipDao,
    @ApplicationContext context: Context,
) {
    private val extrasStore = ProfileExtrasStore(context)
    private val libraryPrefs = LibraryPrefs(context)
    // §max13g : réglages vie privée par profil (incognito, limites enfant).
    private val privacyStore =
        dev.endlesssea.app.max13g.ProfilePrivacyStore(context)

    /** Profils existants, triés comme ils s'affichent dans le sélecteur. */
    fun observeProfiles(): Flow<List<ProfileEntity>> = dao.observeAll()

    /**
     * Profil actif résolu : si l'identifiant mémorisé ne correspond plus à rien
     * (profil supprimé, sauvegarde restaurée), on retombe sur le profil par
     * défaut plutôt que de laisser l'application sans profil.
     */
    fun observeActiveProfile(): Flow<ProfileEntity?> =
        combine(dao.observeAll(), prefs.activeProfileId) { profiles, activeId ->
            profiles.firstOrNull { it.id == activeId }
                ?: profiles.firstOrNull { it.id == ProfileEntity.DEFAULT_ID }
                ?: profiles.firstOrNull()
        }

    fun observeActiveProfileId(): Flow<String> = observeActiveProfile().map { it?.id ?: ProfileEntity.DEFAULT_ID }

    /**
     * Garantit qu'au moins un profil existe. La migration crée « Moi », mais une
     * base neuve passe par Room sans migration : sans cet amorçage, une
     * installation propre n'aurait aucun profil.
     */
    suspend fun ensureSeeded() {
        if (dao.count() == 0) {
            dao.upsert(ProfileEntity(id = ProfileEntity.DEFAULT_ID, name = "Moi", position = 0))
        }
    }

    suspend fun profiles(): List<ProfileEntity> = dao.all()

    suspend fun profile(id: String): ProfileEntity? = dao.byId(id)

    /**
     * Crée un profil, ou rend null si le plafond est atteint (ES-141) :
     * l'appelant affiche le plafond au lieu d'échouer en silence.
     */
    suspend fun createOrNull(
        name: String,
        avatarUri: String? = null,
        accentColor: Long? = null,
        child: Boolean = false,
    ): ProfileEntity? {
        if (!ProfilePolicy.canCreate(dao.count())) return null
        val cleaned = name.trim().ifEmpty { "Profil" }
        val profile = ProfileEntity(
            id = UUID.randomUUID().toString(),
            name = cleaned,
            avatarUri = avatarUri,
            accentColor = accentColor,
            // Un profil enfant naît sans NSFW, quoi qu'on demande.
            nsfwAllowed = false,
            position = dao.count(),
        )
        dao.upsert(profile)
        extrasStore.setExtras(profile.id, ProfileExtras.forNewProfile(child))
        return profile
    }

    suspend fun create(name: String, avatarUri: String? = null, accentColor: Long? = null): ProfileEntity =
        createOrNull(name, avatarUri, accentColor)
            ?: error("Plafond de ${ProfilePolicy.MAX_PROFILES} profils atteint")

    /**
     * §tranche15-E — duplique un profil : accent, attributs d'espace et
     * vie privée suivent ; le code PIN, la bibliothèque et l'historique
     * ne sont pas copiés (un nouveau code se définit sur la copie).
     * Null si le plafond est atteint ou le profil inconnu.
     */
    suspend fun duplicate(id: String): ProfileEntity? {
        val source = dao.byId(id) ?: return null
        if (!ProfilePolicy.canCreate(dao.count())) return null
        val copy = ProfileEntity(
            id = UUID.randomUUID().toString(),
            name = source.name + " (copie)",
            avatarUri = source.avatarUri,
            accentColor = source.accentColor,
            pinHash = null,
            pinSalt = null,
            nsfwAllowed = source.nsfwAllowed && !extras(id).child,
            position = dao.count(),
        )
        dao.upsert(copy)
        extrasStore.setExtras(copy.id, extras(id))
        privacyStore.setPrivacy(copy.id, privacyStore.privacy(id))
        return copy
    }

    fun extras(profileId: String): ProfileExtras = extrasStore.extras(profileId)

    fun setExtras(profileId: String, extras: ProfileExtras) =
        extrasStore.setExtras(profileId, extras)

    /** NSFW effectif du profil (enfant = toujours faux). */
    suspend fun effectiveNsfwAllowed(profileId: String): Boolean =
        extras(profileId).effectiveNsfwAllowed(dao.byId(profileId)?.nsfwAllowed ?: false)

    suspend fun rename(id: String, name: String) {
        val existing = dao.byId(id) ?: return
        dao.upsert(existing.copy(name = name.trim().ifEmpty { existing.name }))
    }

    suspend fun setAvatar(id: String, avatarUri: String?) {
        val existing = dao.byId(id) ?: return
        dao.upsert(existing.copy(avatarUri = avatarUri))
    }

    suspend fun setAccentColor(id: String, color: Long?) {
        val existing = dao.byId(id) ?: return
        dao.upsert(existing.copy(accentColor = color))
    }

    suspend fun setNsfwAllowed(id: String, allowed: Boolean) {
        val existing = dao.byId(id) ?: return
        // Enfant : le NSFW reste faux même si un appelant le demande.
        val effective = allowed && !extras(id).child
        dao.upsert(existing.copy(nsfwAllowed = effective))
    }

    /** Aperçu des données cloisonnées qui partiront avec le profil. */
    suspend fun deletionPreview(id: String): ProfileDeletionReport =
        ProfileDeletionReport(
            profileId = id,
            libraryCount = libraryDao.all(id).size,
            historyCount = historyDao.all(id).size,
            searchCount = searchHistoryDao.all(id).size,
            skipButtonCount = skipDao.allButtons().count { it.profileId == id },
        )

    /**
     * Supprime un profil et, en cascade, toutes ses données cloisonnées :
     * bibliothèque, historique, recherches, boutons de saut, préférences de
     * bibliothèque et attributs d'espace. Aucun orphelin ; les fichiers
     * téléchargés (partagés) et les fiches média (cache partagé) ne sont pas
     * touchés. Le profil par défaut est protégé (null rendu, rien supprimé).
     */
    suspend fun delete(id: String): ProfileDeletionReport? {
        if (id == ProfileEntity.DEFAULT_ID) return null
        if (dao.byId(id) == null) return null
        val report = deletionPreview(id)
        libraryDao.deleteAll(id)
        historyDao.deleteAll(id)
        searchHistoryDao.clearAll(id)
        skipDao.allButtons().filter { it.profileId == id }
            .forEach { skipDao.deleteButton(id, it.id) }
        libraryPrefs.clearProfile(id)
        extrasStore.clearProfile(id)
        privacyStore.clearProfile(id)
        prefs.clearHomeSectionPrefsForProfile(id)
        dao.delete(id)
        if (prefs.activeProfileId.value == id) {
            prefs.setActiveProfileId(ProfileEntity.DEFAULT_ID)
        }
        return report
    }

    fun setActive(id: String) = prefs.setActiveProfileId(id)

    // ------------------------------------------------------------------ code

    /** Définit ou remplace le code. Renvoie faux si le code est refusé. */
    suspend fun setPin(id: String, pin: String): Boolean {
        if (!ProfilePin.isAcceptable(pin)) return false
        val hashed = ProfilePin.create(pin)
        dao.setPin(id, hashed.hash, hashed.salt)
        return true
    }

    suspend fun clearPin(id: String) = dao.setPin(id, null, null)

    suspend fun hasPin(id: String): Boolean = dao.byId(id)?.pinHash?.isNotEmpty() == true

    suspend fun checkPin(id: String, pin: String): Boolean {
        val profile = dao.byId(id) ?: return false
        val ok = ProfilePin.verify(pin, profile.pinHash, profile.pinSalt)
        // §max13g : migration transparente 120k → 600k au premier succès,
        // sans invalider le code existant ni demander de ressaisie.
        if (ok && ProfilePin.needsUpgrade(profile.pinHash)) {
            val hashed = ProfilePin.create(pin)
            dao.setPin(id, hashed.hash, hashed.salt)
        }
        return ok
    }
}
