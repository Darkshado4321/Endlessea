package dev.endlesssea.extensions.loader

/** Environnement global léger injecté par l'app (langue audio préférée). */
object AppEnv {
    /** "auto" ou un code de langue. "all" est transmis comme "auto". Visible via `app.pref_lang`. */
    @JvmField
    @Volatile
    var preferredAudioLang: String = "auto"

    @JvmField
    @Volatile
    var showNsfw: Boolean = false
}
