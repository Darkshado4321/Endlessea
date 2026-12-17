package dev.endlesssea.core.profiles

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Profil utilisateur indépendant : préférences, extensions autorisées et restriction NSFW propres.
 */
data class UserProfile(
    val id: String,
    val name: String,
    val allowNsfw: Boolean = false,
    val enabledExtensions: Set<String> = emptySet(),
    val themeId: String = "cinema",
    val pinProtected: Boolean = false,
)

class UserProfileManager(
    defaultProfileName: String = "Principal",
) {
    private val defaultProfile = UserProfile(
        id = "default",
        name = defaultProfileName,
        allowNsfw = false,
    )

    private val _profiles = MutableStateFlow(listOf(defaultProfile))
    val profiles: StateFlow<List<UserProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow(defaultProfile.id)
    val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

    fun activeProfile(): UserProfile =
        _profiles.value.firstOrNull { it.id == _activeProfileId.value } ?: _profiles.value.first()

    fun createProfile(name: String, allowNsfw: Boolean = false, themeId: String = "cinema"): UserProfile {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Le nom du profil ne peut pas être vide." }
        val profile = UserProfile(
            id = UUID.randomUUID().toString(),
            name = clean,
            allowNsfw = allowNsfw,
            themeId = themeId,
        )
        _profiles.value = _profiles.value + profile
        return profile
    }

    fun switchProfile(profileId: String): Boolean {
        if (_profiles.value.none { it.id == profileId }) return false
        _activeProfileId.value = profileId
        return true
    }

    fun updateProfile(profileId: String, transform: (UserProfile) -> UserProfile) {
        _profiles.value = _profiles.value.map {
            if (it.id == profileId) transform(it) else it
        }
    }

    fun deleteProfile(profileId: String): Boolean {
        if (profileId == defaultProfile.id || _profiles.value.size <= 1) return false
        _profiles.value = _profiles.value.filterNot { it.id == profileId }
        if (_activeProfileId.value == profileId) {
            _activeProfileId.value = _profiles.value.first().id
        }
        return true
    }
}
