package dev.endlesssea.player.shaders

import java.io.File

/**
 * Shaders `.glsl` importés par l'utilisateur.
 *
 * ## Pourquoi c'est la pièce qui manquait vraiment
 *
 * L'audit d'image avait conclu que notre chaîne OpenGL couvrait déjà le
 * deband, le tone mapping, le gamut, Anime4K et la netteté, et qu'il ne
 * restait que deux manques face à mpv : les filtres libavfilter, et les
 * **shaders `.glsl` fournis par l'utilisateur**.
 *
 * Le premier manque relève du décodage. Le second est le plus important
 * des deux, parce qu'il change la nature de ce qu'on livre : tant que la
 * liste des traitements est figée dans l'application, chaque nouveau
 * besoin demande une mise à jour. Avec l'import, l'écosystème entier des
 * shaders mpv devient utilisable — et cet écosystème est très vaste.
 *
 * C'est aussi le seul sens dans lequel « plus puissant que mpv » veut dire
 * quelque chose : même langage de shaders, même format de fichier, mais
 * dans un lecteur qui garde son interface, ses gestes et son égaliseur.
 *
 * ## Ce que le stockage doit garantir
 *
 * Un shader importé est du code exécuté sur le GPU. Il ne peut ni lire un
 * fichier ni accéder au réseau — GLSL n'en a pas les moyens — mais il peut
 * parfaitement figer l'appareil s'il demande trop. Les garde-fous sont
 * donc le nombre de passes (traité par [MpvShaderPlan]) et la taille du
 * fichier, traitée ici.
 */
class UserShaderStore(private val directory: File) {

    data class Imported(
        val id: String,
        val fileName: String,
        val label: String,
        val passes: Int,
        val warnings: List<String>,
        val sizeBytes: Long,
    ) {
        /** Un shader sans passe exploitable ne sert à rien, mais on le garde
         *  visible avec son avertissement plutôt que de le rejeter sans
         *  explication : l'utilisateur doit savoir pourquoi son fichier ne
         *  fait rien. */
        val usable: Boolean get() = passes > 0
    }

    companion object {
        /**
         * Un shader mpv dépasse rarement 100 Ko ; les plus gros réseaux
         * convolutifs publiés tournent autour de 300 Ko. Au-delà d'un
         * mégaoctet, le fichier n'est pas un shader.
         */
        const val MAX_BYTES = 1_024 * 1_024L

        /** Extensions utilisées par l'écosystème mpv. */
        val EXTENSIONS = listOf("glsl", "hook")

        /**
         * Rend un nom de fichier sûr.
         *
         * Le nom vient d'un sélecteur de fichiers, donc de l'extérieur. Il
         * doit être réduit à un nom simple avant d'être concaténé à un
         * chemin, sinon «../../ » sortirait du dossier.
         */
        fun safeName(raw: String): String {
            val base = raw.substringAfterLast('/').substringAfterLast('\\')
            val cleaned = base.map { c ->
                if (c.isLetterOrDigit() || c == '.' || c == '-' || c == '_') c else '_'
            }.joinToString("")
            val trimmed = cleaned.trim('.', '_').take(96)
            return trimmed.ifBlank { "shader.glsl" }
        }

        /** Un nom sans extension connue en reçoit une. */
        fun withExtension(name: String): String =
            if (EXTENSIONS.any { name.endsWith(".$it", ignoreCase = true) }) name else "$name.glsl"
    }

    init {
        runCatching { directory.mkdirs() }
    }

    /** Résultat d'un import, pour pouvoir expliquer un refus. */
    sealed interface ImportResult {
        data class Ok(val entry: Imported) : ImportResult
        data class Rejected(val reason: String) : ImportResult
    }

    /**
     * Enregistre un shader.
     *
     * Le contenu est **analysé avant d'être écrit**. Un fichier que le
     * parseur ne comprend pas ne doit pas se retrouver dans la liste des
     * shaders disponibles : il y figurerait comme actif tout en ne faisant
     * rien, ce qui est précisément le genre de silence qu'on cherche à
     * supprimer.
     */
    fun import(fileName: String, content: String): ImportResult {
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty()) return ImportResult.Rejected("le fichier est vide")
        if (bytes.size > MAX_BYTES) {
            return ImportResult.Rejected(
                "le fichier fait ${bytes.size / 1024} Ko, au-delà de la limite de ${MAX_BYTES / 1024} Ko",
            )
        }
        val name = withExtension(safeName(fileName))
        val program = MpvUserShader.parse(name, content)
        if (program.passes.isEmpty()) {
            return ImportResult.Rejected(
                "aucune passe exploitable : un shader mpv doit définir au moins une " +
                    "fonction « vec4 hook() » précédée d'une directive //!HOOK",
            )
        }
        val target = File(directory, name)
        return runCatching {
            // Écriture atomique : un crash en pleine écriture ne doit pas
            // laisser un shader tronqué à la place de l'ancien.
            val tmp = File(directory, "$name.part")
            tmp.writeText(content)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            ImportResult.Ok(
                Imported(
                    id = "user:$name",
                    fileName = name,
                    label = program.label,
                    passes = program.passes.size,
                    warnings = program.warnings,
                    sizeBytes = bytes.size.toLong(),
                ),
            )
        }.getOrElse { ImportResult.Rejected("écriture impossible : ${it.message ?: "erreur disque"}") }
    }

    /** Shaders déjà importés, triés par nom pour un ordre stable. */
    fun list(): List<Imported> {
        val files = directory.listFiles()?.filter { f ->
            f.isFile && EXTENSIONS.any { f.name.endsWith(".$it", ignoreCase = true) }
        }.orEmpty()
        return files.sortedBy { it.name.lowercase() }.mapNotNull { f ->
            // Un fichier déposé hors import (sync, restauration) peut
            // dépasser la limite : ne jamais le charger entier en mémoire.
            if (f.length() > MAX_BYTES) {
                return@mapNotNull Imported(
                    id = "user:${f.name}",
                    fileName = f.name,
                    label = f.name,
                    passes = 0,
                    warnings = listOf(
                        "fichier trop gros (${f.length() / 1024} Ko, " +
                            "limite ${MAX_BYTES / 1024} Ko) : non chargé",
                    ),
                    sizeBytes = f.length(),
                )
            }
            val text = runCatching { f.readText() }.getOrNull() ?: return@mapNotNull null
            val program = MpvUserShader.parse(f.name, text)
            Imported(
                id = "user:${f.name}",
                fileName = f.name,
                label = program.label,
                passes = program.passes.size,
                warnings = program.warnings,
                sizeBytes = f.length(),
            )
        }
    }

    /** Source d'un shader importé, ou null s'il a disparu. */
    fun read(id: String): String? {
        val name = id.removePrefix("user:")
        if (name != safeName(name)) return null
        val file = File(directory, name)
        if (!file.isFile || file.length() > MAX_BYTES) return null
        return runCatching { file.readText() }.getOrNull()
    }

    fun delete(id: String): Boolean {
        val name = id.removePrefix("user:")
        if (name != safeName(name)) return false
        return runCatching { File(directory, name).delete() }.getOrDefault(false)
    }
}
