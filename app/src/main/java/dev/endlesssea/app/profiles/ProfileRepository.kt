package dev.endlesssea.app.profiles

import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.data.db.ProfileDao
import dev.endlesssea.data.db.ProfileEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * §profils — étape 2 : liste des profils et profil actif.
 *
 * À cette étape le profil actif n'est **pas encore** utilisé pour filtrer les
 * données : il est seulement connu, observable et modifiable. Le filtrage des
 * requêtes arrive ensuite, d'un bloc, pour éviter un cloisonnement partiel —
 * un cloisonnement appliqué à certaines tables seulement est pire que pas de
 * cloisonnement du tout, parce qu'il donne l'illusion d'une séparation.
 */
@Singleton
class ProfileRepository @Inject constructor(
    private val dao: ProfileDao,
    private val prefs: AppPrefs,
) {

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

    suspend fun create(name: String, avatarUri: String? = null, accentColor: Long? = null): ProfileEntity {
        val cleaned = name.trim().ifEmpty { "Profil" }
        val profile = ProfileEntity(
            id = UUID.randomUUID().toString(),
            name = cleaned,
            avatarUri = avatarUri,
            accentColor = accentColor,
            position = dao.count(),
        )
        dao.upsert(profile)
        return profile
    }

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
        dao.upsert(existing.copy(nsfwAllowed = allowed))
    }

    /** Supprime un profil ; le profil par défaut est protégé côté requête SQL. */
    suspend fun delete(id: String) {
        dao.delete(id)
        if (prefs.activeProfileId.value == id) {
            prefs.setActiveProfileId(ProfileEntity.DEFAULT_ID)
        }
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
        return ProfilePin.verify(pin, profile.pinHash, profile.pinSalt)
    }
}
