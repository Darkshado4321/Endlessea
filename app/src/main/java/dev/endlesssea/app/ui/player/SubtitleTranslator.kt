package dev.endlesssea.app.ui.player

import dev.endlesssea.core.util.Formats

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class SubtitleTranslationProvider(val id: String, val label: String) {
    GOOGLE_FREE("google", "Google Traduction (gratuit, sans clé)"),
    GEMINI("gemini", "Gemini (clé API personnelle)"),
    OPENAI("openai", "OpenAI (clé API personnelle)"),
    DEEPL("deepl", "DeepL (clé API personnelle)");

    companion object {
        fun of(id: String?): SubtitleTranslationProvider = entries.firstOrNull { it.id == id } ?: GOOGLE_FREE
    }
}

/**
 * Subtitle translator supporting Google Translate free endpoint and optional BYOK Gemini/OpenAI/DeepL,
 * caching translated `.srt` files locally to avoid repeated network calls.
 */
object SubtitleTranslator {

    private val client by lazy {
        dev.endlesssea.core.net.HttpClients.baseBuilder()
            .callTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    suspend fun translateToCache(
        context: Context,
        sourceUri: String,
        targetLangIso2: String,
        provider: SubtitleTranslationProvider = SubtitleTranslationProvider.GOOGLE_FREE,
        apiKey: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = when {
                sourceUri.startsWith("http://", true) || sourceUri.startsWith("https://", true) -> {
                    val req = Request.Builder().url(sourceUri).build()
                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) error("Téléchargement impossible (${res.code})")
                        res.body?.bytes() ?: error("Sous-titre vide")
                    }
                }
                else -> {
                    val u = Uri.parse(sourceUri)
                    if (u.scheme == "content") {
                        context.contentResolver.openInputStream(u)?.use { it.readBytes() }
                    } else {
                        File(u.path ?: sourceUri).takeIf { it.isFile }?.readBytes()
                    } ?: error("Fichier illisible")
                }
            }

            val decoded = dev.endlesssea.core.subtitle.SubtitleEncodingDetector.decode(rawBytes).text
            val srt = if (decoded.contains("[Script Info]", true) || decoded.contains("Dialogue:", true)) {
                dev.endlesssea.core.subtitle.AssDialogue.toSrt(decoded) ?: decoded
            } else {
                decoded
            }

            val cacheKey = sha256("${sourceUri}|$targetLangIso2|${provider.id}|${srt.length}")
            val dir = File(context.cacheDir, "subs_translated").apply { mkdirs() }
            val cachedFile = File(dir, "$cacheKey.srt")
            if (cachedFile.isFile && cachedFile.length() > 0) {
                return@runCatching Uri.fromFile(cachedFile).toString()
            }

            val cues = parseSrtBlocks(srt)
            if (cues.isEmpty()) error("Aucune réplique SRT reconnue")

            val translatedTexts = translateBatches(cues.map { it.second }, targetLangIso2, provider, apiKey)
            val rebuilt = buildString {
                cues.forEachIndexed { idx, (timing, original) ->
                    append(idx + 1).append('\n')
                    append(timing).append('\n')
                    append(translatedTexts.getOrElse(idx) { original }.trim()).append("\n\n")
                }
            }
            cachedFile.writeText(rebuilt, Charsets.UTF_8)
            Uri.fromFile(cachedFile).toString()
        }
    }

    private fun parseSrtBlocks(srt: String): List<Pair<String, String>> {
        val timeRegex = Regex("""(\d{1,2}:)?\d{2}:\d{2}[.,]\d{3}\s*-->\s*(\d{1,2}:)?\d{2}:\d{2}[.,]\d{3}""")
        val lines = srt.lines()
        val out = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i < lines.size) {
            if (timeRegex.containsMatchIn(lines[i])) {
                val timing = lines[i].trim()
                i++
                val body = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank()) {
                    body += lines[i].replace(Regex("<[^>]+>"), "").trim()
                    i++
                }
                if (body.isNotEmpty()) out += timing to body.joinToString("\n")
            }
            i++
        }
        return out
    }

    private fun translateBatches(
        lines: List<String>,
        targetLang: String,
        provider: SubtitleTranslationProvider,
        apiKey: String,
    ): List<String> {
        val out = MutableList(lines.size) { lines[it] }
        val chunkSize = when (provider) {
            SubtitleTranslationProvider.GOOGLE_FREE -> 25
            else -> 40
        }
        for (start in lines.indices step chunkSize) {
            val end = minOf(start + chunkSize, lines.size)
            val chunk = lines.subList(start, end)
            val translated = when {
                provider == SubtitleTranslationProvider.DEEPL && apiKey.isNotBlank() ->
                    translateDeepL(chunk, targetLang, apiKey)
                provider == SubtitleTranslationProvider.OPENAI && apiKey.isNotBlank() ->
                    translateOpenAi(chunk, targetLang, apiKey)
                provider == SubtitleTranslationProvider.GEMINI && apiKey.isNotBlank() ->
                    translateGemini(chunk, targetLang, apiKey)
                else -> translateGoogleFree(chunk, targetLang)
            }
            if (translated.size == chunk.size) {
                for (i in chunk.indices) out[start + i] = translated[i]
            } else {
                chunk.forEachIndexed { idx, single ->
                    out[start + idx] = translateGoogleFree(listOf(single), targetLang).firstOrNull() ?: single
                }
            }
        }
        return out
    }

    private fun translateGoogleFree(lines: List<String>, targetLang: String): List<String> {
        val sep = "\n§§§\n"
        val joined = lines.joinToString(sep)
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=" +
            URLEncoder.encode(targetLang, "UTF-8") + "&dt=t&q=" + URLEncoder.encode(joined, "UTF-8")
        val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        val body = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("Google Translate HTTP ${res.code}")
            res.body?.string().orEmpty()
        }
        val arr = JSONArray(body).optJSONArray(0) ?: return lines
        val combined = buildString {
            for (i in 0 until arr.length()) {
                append(arr.optJSONArray(i)?.optString(0).orEmpty())
            }
        }
        return combined.split(Regex("""\s*§§§\s*"""))
    }

    private fun translateDeepL(lines: List<String>, targetLang: String, key: String): List<String> {
        val base = if (key.endsWith(":fx")) "https://api-free.deepl.com/v2/translate" else "https://api.deepl.com/v2/translate"
        val payload = JSONObject()
            .put("text", JSONArray(lines))
            .put("target_lang", targetLang.uppercase())
            .toString()
        val req = Request.Builder().url(base)
            .header("Authorization", "DeepL-Auth-Key ${key.trim()}")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        val body = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("DeepL HTTP ${res.code}")
            res.body?.string().orEmpty()
        }
        val arr = JSONObject(body).optJSONArray("translations") ?: return lines
        return (0 until arr.length()).map { arr.getJSONObject(it).optString("text") }
    }

    private fun translateOpenAi(lines: List<String>, targetLang: String, key: String): List<String> {
        val prompt = "Translate each numbered subtitle line to ISO language '$targetLang'. Return JSON array of strings matching input count (${lines.size}):\n" +
            JSONArray(lines).toString()
        val payload = JSONObject()
            .put("model", "gpt-4o-mini")
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .toString()
        val req = Request.Builder().url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer ${key.trim()}")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        val body = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("OpenAI HTTP ${res.code}")
            res.body?.string().orEmpty()
        }
        val content = JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        val jsonArrStr = content.substringAfter("[").let { "[$it" }.substringBeforeLast("]") + "]"
        val arr = JSONArray(jsonArrStr)
        return (0 until arr.length()).map { arr.optString(it) }
    }

    private fun translateGemini(lines: List<String>, targetLang: String, key: String): List<String> {
        val prompt = "Translate these ${lines.size} subtitle strings into '$targetLang'. Return ONLY a JSON array of ${lines.size} strings.\n" +
            JSONArray(lines).toString()
        val payload = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))),
        ).toString()
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${key.trim()}")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        val body = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("Gemini HTTP ${res.code}")
            res.body?.string().orEmpty()
        }
        val text = JSONObject(body).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        val jsonArrStr = text.substringAfter("[").let { "[$it" }.substringBeforeLast("]") + "]"
        val arr = JSONArray(jsonArrStr)
        return (0 until arr.length()).map { arr.optString(it) }
    }

    private fun sha256(s: String): String =
        Formats.toHexLower(MessageDigest.getInstance("SHA-256").digest(s.toByteArray())).take(24)
}
