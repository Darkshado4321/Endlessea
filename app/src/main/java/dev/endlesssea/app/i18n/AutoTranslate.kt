package dev.endlesssea.app.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder

/**
 * Traduction automatique des textes qui ne viennent PAS de l'application :
 * synopsis et descriptions d'episodes servis par les extensions.
 *
 * A ne pas confondre avec [AppText] / `t(...)`, qui traduit l'interface a
 * partir d'un dictionnaire livre dans l'APK. Ici le texte est inconnu a la
 * compilation : beaucoup de sources ne publient leur synopsis qu'en anglais
 * (ou en japonais, en espagnol...), quelle que soit la langue de l'utilisateur.
 *
 * Choix de conception :
 *  - La cible est TOUJOURS la langue choisie dans l'application
 *    ([AppText.languageFlow]), jamais une langue codee en dur. Les huit
 *    langues de [AppLanguage.options] sont concernees de la meme facon.
 *  - La langue source est detectee par le service ; quand elle est deja la
 *    langue cible, le texte d'origine est rendu tel quel, sans retouche.
 *  - Desactive par defaut : c'est un appel reseau vers un tiers, l'utilisateur
 *    doit pouvoir le refuser. Le reglage vit dans « Interface ».
 *  - L'original reste accessible d'un appui : une traduction automatique se
 *    trompe, et un synopsis mal traduit ne doit jamais effacer le vrai texte.
 */
object AutoTranslate {

    /**
     * Client dedie, bati sur le meme socle que le reste de l'application
     * (agent, DNS, proxy, pool TLS). On evite ainsi de plomber une
     * dependance Hilt jusque dans un composable d'affichage.
     */
    private val http: okhttp3.OkHttpClient by lazy {
        dev.endlesssea.core.net.HttpClients.baseBuilder().build()
    }

    /** Au-dela, on ne traduit pas : ce n'est plus un synopsis. */
    private const val MAX_CHARS = 4_000

    /** Les URL trop longues sont refusees par le service : on decoupe. */
    private const val CHUNK_CHARS = 1_200

    private val cache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > 200
    }

    private fun key(text: String, target: String) = target + "\u0000" + text.hashCode()

    /**
     * Rend le texte traduit, ou null quand il n'y a rien a faire (texte deja
     * dans la bonne langue) ou que la traduction a echoue. Un echec n'est
     * jamais remonte en erreur : on garde simplement l'original.
     */
    suspend fun translate(
        text: String,
        target: String,
    ): String? = withContext(Dispatchers.IO) {
        val source = text.trim()
        if (source.isEmpty() || source.length > MAX_CHARS) return@withContext null
        if (target !in AppLanguage.codes) return@withContext null

        synchronized(cache) { cache[key(source, target)] }?.let { return@withContext it }

        val chunks = splitForUrl(source)
        val out = StringBuilder()
        var detected: String? = null

        for (chunk in chunks) {
            val url = "https://translate.googleapis.com/translate_a/single" +
                "?client=gtx&sl=auto&tl=" + target + "&dt=t&q=" +
                URLEncoder.encode(chunk, "UTF-8")
            val body = runCatching {
                http.newCall(Request.Builder().url(url).build()).execute().use { res ->
                    if (!res.isSuccessful) null else res.body?.string()
                }
            }.getOrNull() ?: return@withContext null

            val parsed = runCatching { parse(body) }.getOrNull() ?: return@withContext null
            if (detected == null) detected = parsed.second
            out.append(parsed.first)
        }

        // Le service a reconnu la langue de l'utilisateur : ne rien changer.
        if (detected != null && detected.equals(target, ignoreCase = true)) {
            return@withContext null
        }
        val result = out.toString().trim().ifBlank { return@withContext null }
        if (result == source) return@withContext null
        synchronized(cache) { cache[key(source, target)] = result }
        result
    }

    /**
     * Reponse de la forme `[[["traduit","original",...],...],null,"en",...]`.
     * Le deuxieme membre du couple est la langue SOURCE detectee.
     */
    private fun parse(body: String): Pair<String, String?> {
        val root = JSONArray(body)
        val segments = root.optJSONArray(0) ?: return "" to null
        val sb = StringBuilder()
        for (i in 0 until segments.length()) {
            sb.append(segments.optJSONArray(i)?.optString(0).orEmpty())
        }
        return sb.toString() to root.optString(2, "").ifBlank { null }
    }

    /** Decoupe aux fins de phrase pour ne pas trancher au milieu d'un mot. */
    private fun splitForUrl(text: String): List<String> {
        if (text.length <= CHUNK_CHARS) return listOf(text)
        val out = mutableListOf<String>()
        var rest = text
        while (rest.length > CHUNK_CHARS) {
            val window = rest.substring(0, CHUNK_CHARS)
            val cut = maxOf(
                window.lastIndexOf(". "),
                maxOf(window.lastIndexOf("! "), window.lastIndexOf("? ")),
            ).let { if (it > CHUNK_CHARS / 2) it + 1 else CHUNK_CHARS }
            out += rest.substring(0, cut)
            rest = rest.substring(cut)
        }
        if (rest.isNotBlank()) out += rest
        return out
    }
}

/** Ce que l'interface affiche pour un texte donne. */
data class TranslatedText(
    val shown: String,
    /** Une traduction est disponible et affichee. */
    val translated: Boolean,
    /** Traduction en cours. */
    val loading: Boolean,
    val original: String,
)

/**
 * Traduit [text] vers la langue de l'application, si le reglage est actif.
 * Rend toujours quelque chose d'affichable : en cas d'echec ou pendant
 * l'attente, c'est l'original.
 */
@Composable
fun rememberAutoTranslated(
    text: String?,
    enabled: Boolean,
): TranslatedText {
    val source = text.orEmpty()
    val language by AppText.languageFlow.collectAsStateWithLifecycle()
    var result by remember(source, language) { mutableStateOf<String?>(null) }
    var loading by remember(source, language) { mutableStateOf(false) }

    LaunchedEffect(source, language, enabled) {
        result = null
        if (!enabled || source.isBlank()) return@LaunchedEffect
        loading = true
        result = AutoTranslate.translate(source, language)
        loading = false
    }

    val shown = result ?: source
    return TranslatedText(
        shown = shown,
        translated = result != null,
        loading = loading,
        original = source,
    )
}
