package dev.endlesssea.app.branding

import androidx.annotation.DrawableRes
import dev.endlesssea.app.R

/** Stable IDs are preferences. Alias class names stay stable across updates and debug/release. */
data class AppLogo(val id: String, val label: String, @DrawableRes val drawable: Int, val aliasClass: String)

object AppLogos {
    const val DEFAULT_ID = "wave"
    val retiredAliases = listOf("dev.endlesssea.app.launcher.Classic")
    val all = listOf(
        AppLogo("wave", "Vague", R.drawable.logo_wave, "dev.endlesssea.app.launcher.BlueWhite"),
        AppLogo("blue", "Bleu", R.drawable.logo_blue, "dev.endlesssea.app.launcher.Glacier"),
        AppLogo("neon", "Néon", R.drawable.logo_neon, "dev.endlesssea.app.launcher.Cyan"),
        AppLogo("gold", "Or", R.drawable.logo_gold, "dev.endlesssea.app.launcher.Ocean"),
        AppLogo("ice", "Glace", R.drawable.logo_ice, "dev.endlesssea.app.launcher.Silver"),
        AppLogo("night", "Nuit", R.drawable.logo_night, "dev.endlesssea.app.launcher.Ember"),
        AppLogo("abyss", "Abysse", R.drawable.logo_abyss, "dev.endlesssea.app.launcher.Adventure"),
    )
    fun resolve(id: String?): AppLogo = all.firstOrNull { it.id == id } ?: all.first()
}

object ActiveAppLogo {
    val currentId = kotlinx.coroutines.flow.MutableStateFlow(AppLogos.DEFAULT_ID)
}
