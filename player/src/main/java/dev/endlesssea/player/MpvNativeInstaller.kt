package dev.endlesssea.player

import android.content.Context
import android.os.Build
import dev.endlesssea.core.diag.EsLog

import dev.endlesssea.core.util.Formats
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Télécharge à la demande les bibliothèques natives du lecteur avancé
 * (libmpv + FFmpeg), au lieu de les embarquer dans l'APK.
 *
 * Pourquoi : embarquées, elles ajoutaient 88,9 Mo — 20,7 Mo répétés pour
 * quatre architectures, alors qu'un appareil n'en utilise qu'une. L'APK
 * passait de 11,7 à 105 Mo pour une fonction dont la plupart des lectures
 * n'ont pas besoin, Media3 suffisant au cas courant.
 *
 * Le téléchargement ne porte que sur l'architecture de l'appareil, est
 * vérifié par empreinte SHA-256, et s'installe dans le stockage privé de
 * l'application. Tant qu'il n'a pas eu lieu, tout fonctionne : le lecteur
 * retombe sur Media3. C'est un supplément, jamais un prérequis.
 */
object MpvNativeInstaller {

    /** Ordre de chargement imposé par les dépendances entre bibliothèques. */
    private val LOAD_ORDER = listOf(
        "libavutil.so",
        "libswresample.so",
        "libswscale.so",
        "libpostproc.so",
        "libavcodec.so",
        "libavformat.so",
        "libavfilter.so",
        "libavdevice.so",
        "libmpv.so",
    )

    /**
     * Archives publiées, une par architecture, avec leur empreinte.
     *
     * L'empreinte n'est pas une formalité : ce sont des bibliothèques natives
     * exécutées avec tous les droits de l'application. Un téléchargement non
     * vérifié serait une porte d'entrée directe. En cas d'écart, l'archive est
     * supprimée et l'installation échoue — jamais de chargement « au cas où ».
     */
    data class Archive(val url: String, val sha256: String, val sizeBytes: Long)

    /**
     * Publiees avec l'application (tag `mpv-natives-0.5.1`). Ne jamais
     * supprimer cette release : les versions installees s'y referent.
     */
    @Volatile
    var archives: Map<String, Archive> = mapOf(
            "arm64-v8a" to MpvNativeInstaller.Archive(
                url = "https://github.com/Darkshado4321/Endlessea/releases/download/mpv-natives-0.5.1/mpv-arm64-v8a.zip",
                sha256 = "9651711397c712275620078d3ea213b8f335264c981b9790708e0b264a0f642d",
                sizeBytes = 10307586L,
            ),
            "armeabi-v7a" to MpvNativeInstaller.Archive(
                url = "https://github.com/Darkshado4321/Endlessea/releases/download/mpv-natives-0.5.1/mpv-armeabi-v7a.zip",
                sha256 = "506e2c1318c10bf6167f9d5ee53499038aa4e560de73eeba63510cca324bf812",
                sizeBytes = 9970668L,
            ),
            "x86" to MpvNativeInstaller.Archive(
                url = "https://github.com/Darkshado4321/Endlessea/releases/download/mpv-natives-0.5.1/mpv-x86.zip",
                sha256 = "523761942a1aa7b0dc48c367e47891f09c1d99206d9829610e1af47cad5b2051",
                sizeBytes = 10997132L,
            ),
            "x86_64" to MpvNativeInstaller.Archive(
                url = "https://github.com/Darkshado4321/Endlessea/releases/download/mpv-natives-0.5.1/mpv-x86_64.zip",
                sha256 = "0ec6af3757d5092837b6ea147405040a1d04c8ddc0e5ef3874ba1a277675069e",
                sizeBytes = 11317854L,
            ),
    )

    /** Architecture retenue : la première que l'appareil déclare supporter. */
    fun deviceAbi(): String? = Build.SUPPORTED_ABIS.firstOrNull { archives.containsKey(it) }
        ?: Build.SUPPORTED_ABIS.firstOrNull()

    fun installDir(context: Context): File =
        File(File(context.filesDir, "mpv"), deviceAbi().orEmpty())

    /** Vrai quand toutes les bibliothèques attendues sont présentes sur le disque. */
    fun isInstalled(context: Context): Boolean {
        val dir = installDir(context)
        val installed = LOAD_ORDER.all { File(dir, it).length() > 0 }
        // Chantier G : l'état runtime démarrait à « natifs absents » et
        // n'était corrigé que par une tentative d'initialisation — qui
        // n'a aucun appelant. Un utilisateur ayant téléchargé les natifs
        // lisait donc « non installées ». On ne marque que le positif
        // ici : l'absence peut être transitoire (extraction en cours),
        // la désinstallation et l'échec de chargement marquent le négatif.
        if (installed) MpvRuntimeStatus.markNativesPresent(true)
        return installed
    }

    /** Taille annoncée du téléchargement, pour l'afficher avant de le lancer. */
    fun downloadSizeBytes(): Long = archives[deviceAbi()]?.sizeBytes ?: 0L

    fun isSupported(): Boolean = archives.containsKey(deviceAbi())

    /**
     * Charge les bibliothèques installées. Rend faux si l'une manque ou refuse
     * de se charger — l'appelant doit alors rester sur Media3.
     */
    @Synchronized
    fun loadInstalled(context: Context): Boolean {
        if (!isInstalled(context)) return false
        val dir = installDir(context)
        return runCatching {
            for (name in LOAD_ORDER) System.load(File(dir, name).absolutePath)
            MpvRuntimeStatus.markNativesPresent(true)
            true
        }.getOrElse { err ->
            EsLog.e(
                "Player", "MpvInstaller", "Chargement natif refusé",
                err.javaClass.simpleName, recoverable = true,
            )
            // Présents mais illisibles : pas « absents » (voir statut).
            MpvRuntimeStatus.markNativesUnloadable()
            false
        }
    }

    /**
     * Télécharge et installe l'archive de l'architecture courante.
     * [onProgress] reçoit une fraction entre 0 et 1, ou -1 quand la taille
     * totale est inconnue.
     */
    suspend fun install(
        context: Context,
        http: OkHttpClient,
        onProgress: (Float) -> Unit = {},
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val abi = deviceAbi()
        val archive = archives[abi]
            ?: return@withContext Result.failure(
                IllegalStateException("Aucune archive pour l'architecture $abi"),
            )
        val dir = installDir(context).apply { mkdirs() }
        // Plafond dur : la taille annoncée est connue et vérifiée par
        // empreinte ; un serveur qui envoie davantage ne doit pas pouvoir
        // remplir le stockage avant que le SHA-256 ne tranche.
        val maxDownloadBytes = archive.sizeBytes + 65_536L
        // Fichier temporaire : une archive partielle ne doit jamais être prise
        // pour une installation valide si le téléchargement est interrompu.
        val tmp = File(dir, "download.part")
        runCatching {
            http.newCall(Request.Builder().url(archive.url).build()).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val body = res.body ?: error("réponse vide")
                val total = body.contentLength().takeIf { it > 0 } ?: archive.sizeBytes
                tmp.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    body.byteStream().use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            done += n
                            if (done > maxDownloadBytes) {
                                error("archive plus grosse qu'annoncé")
                            }
                            out.write(buf, 0, n)
                            onProgress(
                                if (total > 0) {
                                    (done.toFloat() / total).coerceIn(0f, 1f)
                                } else -1f,
                            )
                        }
                    }
                }
            }

            val digest = MessageDigest.getInstance("SHA-256")
            tmp.inputStream().use { input ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
            }
            val got = Formats.toHexLower(digest.digest())
            if (!got.equals(archive.sha256, ignoreCase = true)) {
                tmp.delete()
                error("empreinte invalide")
            }

            // Extraction en zone de transit : écraser directement les.so
            // en place laissait une installation à moitié remplacée si
            // l'extraction échouait en cours de route (et un moteur déjà
            // chargé pouvait relire un fichier tronqué). L'ancien jeu
            // reste intact tant que le nouveau n'est pas complet.
            val staging = File(dir, ".staging").apply {
                deleteRecursively()
                mkdirs()
            }
            try {
                var extractedBytes = 0L
                ZipInputStream(tmp.inputStream()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = File(entry.name).name
                        // On n'extrait que les noms attendus : une archive ne doit
                        // pas pouvoir déposer un fichier arbitraire, ni remonter
                        // hors du dossier avec un nom contenant «../ ».
                        if (entry.isDirectory || name !in LOAD_ORDER) {
                            zip.closeEntry(); continue
                        }
                        File(staging, name).outputStream().use { out ->
                            val buf = ByteArray(1 shl 16)
                            while (true) {
                                val n = zip.read(buf)
                                if (n <= 0) break
                                extractedBytes += n
                                if (extractedBytes > MAX_EXTRACTED_BYTES) {
                                    error("archive décompressée trop grosse")
                                }
                                out.write(buf, 0, n)
                            }
                        }
                        zip.closeEntry()
                    }
                }
                if (!LOAD_ORDER.all { File(staging, it).length() > 0 }) {
                    error("archive incomplète")
                }
                for (name in LOAD_ORDER) {
                    val from = File(staging, name)
                    val to = File(dir, name)
                    if (!from.renameTo(to)) {
                        from.copyTo(to, overwrite = true)
                        from.delete()
                    }
                }
            } finally {
                staging.deleteRecursively()
            }
            tmp.delete()
            if (!isInstalled(context)) error("archive incomplète")
            MpvRuntimeStatus.markNativesPresent(true)
            Unit
        }.onFailure { err ->
            tmp.delete()
            EsLog.e(
                "Player", "MpvInstaller", "Installation du lecteur avancé échouée",
                err.message ?: err.javaClass.simpleName, recoverable = true,
            )
        }
    }

    /** Supprime les bibliothèques installées (libérer de la place). */
    fun uninstall(context: Context): Boolean {
        val removed = installDir(context).deleteRecursively()
        // Les réglages d'image ne doivent plus se dire actifs après
        // suppression des natifs (les.so déjà chargés dans le processus
        // le restent jusqu'au redémarrage, mais rien ne doit promettre
        // un moteur qui ne pourra plus démarrer).
        if (removed || !isInstalled(context)) {
            MpvRuntimeStatus.markNativesPresent(false)
        }
        return removed
    }

    /** Taille décompressée maximale acceptée (jeu complet ~30 Mo). */
    private const val MAX_EXTRACTED_BYTES = 96L * 1_024 * 1_024
}
