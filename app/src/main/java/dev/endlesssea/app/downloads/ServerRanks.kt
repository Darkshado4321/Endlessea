package dev.endlesssea.app.downloads

import org.json.JSONObject

data class ServerRank(
    val languages: List<String> = ServerRanks.DEFAULT_LANGUAGES,
    val qualities: List<String> = ServerRanks.DEFAULT_QUALITIES,
)

object ServerRanks {
    val DEFAULT_LANGUAGES = listOf("VF", "VOSTFR", "MULTI", "VO", "OTHER")
    val DEFAULT_QUALITIES = listOf("Q4K", "Q1440", "Q1080", "Q720", "Q480", "Q360", "UNKNOWN")

    fun split(stored: List<String>, detected: List<String>): Pair<List<String>, List<String>> {
        val video = (stored.filter { saved -> detected.any { it.equals(saved, true) } } +
            detected.filter { found -> stored.none { it.equals(found, true) } })
            .distinctBy { it.lowercase() }
        val remembered = stored.filter { saved -> detected.none { it.equals(saved, true) } }
        return video to remembered
    }

    fun move(order: List<String>, item: String, delta: Int): List<String> {
        val cur = order.toMutableList()
        val from = cur.indexOfFirst { it.equals(item, true) }
        val to = from + delta
        if (from < 0 || to !in cur.indices) return order
        cur.add(to, cur.removeAt(from))
        return cur
    }

    fun encode(ranks: Map<String, ServerRank>): String {
        val root = JSONObject()
        ranks.forEach { (server, rank) ->
            root.put(server, JSONObject().put("languages", org.json.JSONArray(rank.languages)).put("qualities", org.json.JSONArray(rank.qualities)))
        }
        return root.toString()
    }

    fun decode(raw: String?): Map<String, ServerRank> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            buildMap {
                root.keys().forEach { key ->
                    val item = root.optJSONObject(key) ?: return@forEach
                    put(key, ServerRank(strings(item, "languages", DEFAULT_LANGUAGES), strings(item, "qualities", DEFAULT_QUALITIES)))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun strings(item: JSONObject, key: String, fallback: List<String>): List<String> {
        val array = item.optJSONArray(key) ?: return fallback
        val values = coalesceTokens((0 until array.length()).mapNotNull { array.optString(it).takeIf { value -> value.isNotBlank() } })
        return (values + fallback.filter { known -> values.none { it.equals(known, true) } }).distinct()
    }

    /** A stored "MULTI" split into letters must stay one word, never m/u/l/t/i. */
    fun coalesceTokens(values: List<String>): List<String> {
        if (values.isEmpty() || values.any { it.length != 1 }) return values
        val word = values.joinToString("").uppercase()
        return if (word in setOf("VOSTFR", "VOSTEN", "MULTI", "VFQ", "VF", "VO", "OTHER")) listOf(word) else values
    }
}
