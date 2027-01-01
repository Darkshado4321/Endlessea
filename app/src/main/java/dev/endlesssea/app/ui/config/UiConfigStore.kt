package dev.endlesssea.app.ui.config

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.uiConfigDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "endless_sea_ui_datastore",
)

/**
 * §es-020 — magasin dedie du document d'interface
 * (`endless_sea_ui_datastore`, distinct du DataStore theme et des
 * SharedPreferences legacy). Ne stocke que le document serialise et sa
 * version de schema ; la resolution et la migration sont pures
 * ([UiConfigResolver]).
 *
 * Une lecture illisible rend `null`: l'appelant remigre depuis les cles
 * legacy, qui restent intactes — jamais de reinitialisation silencieuse
 * des choix de l'utilisateur.
 *
 * Tranche 2, presets par profil : un document par `profileId`
 * ([UiProfileKeys]). `null` ou `"default"` = cle historique globale (le
 * document global existant devient celui du profil par defaut, sans
 * deplacement) ; tout autre profil a sa cle derivee. Aucun profil =
 * comportement tranche 1 exact.
 */
@Singleton
class UiConfigStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.uiConfigDataStore)

    /** Document du profil demande (`null`/`"default"` = global). */
    suspend fun load(profileId: String? = null): UiProfileDocument? {
        val prefs = dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()
        return UiProfileDocumentCodec.decode(
            prefs[stringPreferencesKey(UiProfileKeys.documentKey(profileId))],
        )
    }

    suspend fun save(document: UiProfileDocument, profileId: String? = null) {
        val json = UiProfileDocumentCodec.encode(document)
        // Garde-fou taille : un document demesure (charge opaque geante)
        // ne doit pas etre persiste tel quel ; l'etat legacy reste la
        // source et la prochaine migration repartira de lui.
        if (json.toByteArray(Charsets.UTF_8).size > UiProfileDocument.MAX_SERIALIZED_BYTES) return
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey(UiProfileKeys.documentKey(profileId))] = json
            prefs[intPreferencesKey(UiProfileKeys.schemaKey(profileId))] =
                document.schemaVersion
        }
    }
}
