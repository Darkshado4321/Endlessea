package dev.endlesssea.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * §profils — un profil d'utilisation de l'appareil.
 *
 * Étape 1 : la table existe et est manipulable, mais aucune autre table n'est
 * encore rattachée à un profil. Le cloisonnement des données personnelles
 * (bibliothèque, historique, recherches, téléchargements, comptes de suivi)
 * fait l'objet d'une étape suivante, décrite dans `docs/CONCEPTION-PROFILS.md`.
 *
 * Le code PIN n'est **pas** une clé de chiffrement : il ne protège que l'entrée
 * dans le profil depuis l'application. Il est stocké haché, jamais en clair.
 */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Image choisie par l'utilisateur ; null = pastille de couleur avec l'initiale. */
    val avatarUri: String? = null,
    /** Teinte propre au profil (ARGB) ; null = couleur d'accent globale. */
    val accentColor: Long? = null,
    /** Empreinte PBKDF2 du code ; null = profil sans code. */
    val pinHash: String? = null,
    /** Sel du PBKDF2, encodé en base64 ; null quand il n'y a pas de code. */
    val pinSalt: String? = null,
    /** Les contenus adultes suivent le profil, pas l'appareil. */
    val nsfwAllowed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Ordre d'affichage dans le sélecteur. */
    val position: Int = 0,
) {
    companion object {
        /** Profil créé par la migration et porteur de toutes les données existantes. */
        const val DEFAULT_ID = "default"
    }
}

@Dao
interface ProfileDao {

    @Query("SELECT * FROM profiles ORDER BY position ASC, createdAt ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY position ASC, createdAt ASC")
    suspend fun all(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun byId(id: String): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int

    @Upsert suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id AND id != 'default'")
    suspend fun delete(id: String)

    @Query("UPDATE profiles SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("UPDATE profiles SET pinHash = :hash, pinSalt = :salt WHERE id = :id")
    suspend fun setPin(id: String, hash: String?, salt: String?)
}
