package dev.endlesssea.data.collections

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class UserCollection(
    val id: String,
    val name: String,
    val description: String = "",
    val canonicalMediaKeys: List<String> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Dépôt en mémoire (prêt à être relié à Room/DataStore) gérant les collections
 * personnalisées et les favoris persistants de la bibliothèque locale.
 */
class CollectionRepository {
    private val _collections = MutableStateFlow<List<UserCollection>>(emptyList())
    val collections: StateFlow<List<UserCollection>> = _collections.asStateFlow()

    private val _favorites = MutableStateFlow<Set<String>>(emptySet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    fun createCollection(name: String, description: String = ""): UserCollection {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Le nom de la collection ne peut pas être vide." }
        val col = UserCollection(
            id = UUID.randomUUID().toString(),
            name = clean,
            description = description.trim(),
        )
        _collections.value = _collections.value + col
        return col
    }

    fun renameCollection(id: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        _collections.value = _collections.value.map {
            if (it.id == id) it.copy(name = clean) else it
        }
    }

    fun deleteCollection(id: String) {
        _collections.value = _collections.value.filterNot { it.id == id }
    }

    fun addItem(collectionId: String, canonicalMediaKey: String) {
        _collections.value = _collections.value.map { col ->
            if (col.id == collectionId && canonicalMediaKey !in col.canonicalMediaKeys) {
                col.copy(canonicalMediaKeys = col.canonicalMediaKeys + canonicalMediaKey)
            } else {
                col
            }
        }
    }

    fun removeItem(collectionId: String, canonicalMediaKey: String) {
        _collections.value = _collections.value.map { col ->
            if (col.id == collectionId) {
                col.copy(canonicalMediaKeys = col.canonicalMediaKeys - canonicalMediaKey)
            } else {
                col
            }
        }
    }

    fun toggleFavorite(canonicalMediaKey: String): Boolean {
        val current = _favorites.value
        val added = canonicalMediaKey !in current
        _favorites.value = if (added) current + canonicalMediaKey else current - canonicalMediaKey
        return added
    }

    fun isFavorite(canonicalMediaKey: String): Boolean = canonicalMediaKey in _favorites.value
}
