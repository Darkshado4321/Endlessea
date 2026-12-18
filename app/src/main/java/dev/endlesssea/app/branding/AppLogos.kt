package dev.endlesssea.app.branding

import androidx.annotation.DrawableRes
import dev.endlesssea.app.R

/** Stable IDs are preferences. Alias class names stay stable across updates and debug/release. */
data class AppLogo(val id: String, val label: String, @DrawableRes val drawable: Int, val aliasClass: String)

object AppLogos {
    const val DEFAULT_ID = "es_pellicule"
    val retiredAliases = listOf(
        "dev.endlesssea.app.launcher.Classic",
        "dev.endlesssea.app.launcher.BlueWhite",
        "dev.endlesssea.app.launcher.Glacier",
        "dev.endlesssea.app.launcher.Cyan",
        "dev.endlesssea.app.launcher.Ocean",
        "dev.endlesssea.app.launcher.Silver",
        "dev.endlesssea.app.launcher.Ember",
        "dev.endlesssea.app.launcher.Adventure",
    )
    val all = listOf(

        AppLogo("es_gemini", "ES", R.drawable.logo_es_gemini, "dev.endlesssea.app.launcher.EsGemini"),        AppLogo("es_mono", "ES Mono", R.drawable.logo_es_mono, "dev.endlesssea.app.launcher.EsMono"),
        AppLogo("es_pellicule", "ES Pellicule", R.drawable.logo_es_pellicule, "dev.endlesssea.app.launcher.EsPellicule"),
        AppLogo("es_eau", "ES Eau", R.drawable.logo_es_eau, "dev.endlesssea.app.launcher.EsEau"),
        AppLogo("es_feu", "ES Feu", R.drawable.logo_es_feu, "dev.endlesssea.app.launcher.EsFeu"),
        AppLogo("es_glace", "ES Glace", R.drawable.logo_es_glace, "dev.endlesssea.app.launcher.EsGlace"),
        AppLogo("es_galaxie", "ES Galaxie", R.drawable.logo_es_galaxie, "dev.endlesssea.app.launcher.EsGalaxie"),
        AppLogo("es_eclair", "ES Éclair", R.drawable.logo_es_eclair, "dev.endlesssea.app.launcher.EsEclair"),
    )
    fun resolve(id: String?): AppLogo = all.firstOrNull { it.id == id } ?: all.first { it.id == DEFAULT_ID }
}

object ActiveAppLogo {
    val currentId = kotlinx.coroutines.flow.MutableStateFlow(AppLogos.DEFAULT_ID)
}
