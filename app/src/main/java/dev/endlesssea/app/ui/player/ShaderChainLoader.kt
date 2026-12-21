package dev.endlesssea.app.ui.player

import android.content.Context
import dev.endlesssea.player.shaders.ShaderLibrary
import dev.endlesssea.player.shaders.UserShaderStore
import java.io.File

/**
 * Charge le code GLSL des shaders choisis, depuis les assets pour ceux
 * livrés avec l'application et depuis le dossier d'import pour les autres.
 *
 * Pourquoi un objet dédié plutôt qu'une lecture à la volée : un asset se
 * lit sur le disque, et le faire depuis le fil GL à chaque reconfiguration
 * provoquerait une saccade visible au changement de réglage. Les sources
 * sont donc lues ici, en amont, et transmises au moteur sous forme de
 * chaînes déjà en mémoire.
 */
object ShaderChainLoader {

    /** Dossier des shaders importés, sous les fichiers privés de l'application. */
    fun userDirectory(context: Context): File = File(context.filesDir, "shaders")

    fun store(context: Context) = UserShaderStore(userDirectory(context))

    /**
     * Rend les couples (nom, code GLSL) dans l'ordre d'exécution.
     *
     * Un shader introuvable est **ignoré silencieusement ici** mais
     * disparaît de la liste renvoyée, donc du décompte de passes affiché à
     * l'écran. C'est voulu : l'interface compare ce qu'elle a demandé à ce
     * qui s'exécute, et c'est elle qui doit le dire, pas ce chargeur.
     */
    fun load(context: Context, ids: List<String>): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val userStore by lazy { store(context) }

        // Les shaders livrés passent d'abord, dans l'ordre d'exécution
        // imposé par leur rôle ; les shaders importés suivent, dans l'ordre
        // où l'utilisateur les a rangés, puisque nous ne savons pas ce
        // qu'ils font.
        for (entry in ShaderLibrary.inExecutionOrder(ids)) {
            val path = entry.assetPath ?: continue
            val src = runCatching {
                context.assets.open(path).bufferedReader().use { it.readText() }
            }.getOrNull() ?: continue
            out += entry.id to src
        }
        for (id in ids) {
            if (!id.startsWith("user:")) continue
            val src = userStore.read(id) ?: continue
            out += id to src
        }
        return out
    }
}
