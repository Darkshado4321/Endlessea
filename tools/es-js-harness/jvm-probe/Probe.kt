import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.define
import com.dokar.quickjs.binding.function
import com.dokar.quickjs.binding.asyncFunction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Reproduit EXACTEMENT le protocole de JsProviderEngine avec le MEME moteur
// (io.github.dokar3:quickjs-kt 1.0.0-alpha13, binaire natif de l'aar).
fun esc(s: String): String = buildString {
    append('"')
    for (c in s) when (c) {
        '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n")
        '\r' -> append("\\r"); '\t' -> append("\\t")
        else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
    }
    append('"')
}

fun elJson(el: Element): String {
    val attrs = el.attributes().joinToString(",") { esc(it.key) + ":" + esc(it.value) }
    val href = el.absUrl("href").ifBlank { el.attr("href") }
    val src = el.absUrl("src").ifBlank { el.absUrl("data-src") }.ifBlank { el.attr("src") }
    return "{\"tag\":${esc(el.tagName())},\"text\":${esc(el.text())},\"ownText\":${esc(el.ownText())}," +
        "\"html\":${esc(el.outerHtml())},\"innerHtml\":${esc(el.html())},\"href\":${esc(href)}," +
        "\"src\":${esc(src)},\"attrs\":{$attrs}}"
}

fun main(args: Array<String>) = runBlocking {
    val script = File(args[0]).readText()
    val appel = if (args.size > 1) args[1] else "typeof getMainPage === 'function' ? await getMainPage(1, \"films\") : {}"
    val docs = HashMap<String, Document>()

    val qjs = QuickJs.create(Dispatchers.IO)
    qjs.define("console") {
        function<Unit>("log") { a -> println("   [console.log] " + a.joinToString(" ")) }
        function<Unit>("warn") { a -> println("   [console.warn] " + a.joinToString(" ")) }
        function<Unit>("error") { a -> println("   [console.error] " + a.joinToString(" ")) }
    }
    qjs.define("http") {
        asyncFunction("get") { a -> fetch(a[0].toString()) }
        asyncFunction("getFull") { a ->
            val (code, body) = fetchFull(a[0].toString())
            "{\"code\":$code,\"finalUrl\":${esc(a[0].toString())},\"headers\":{},\"body\":${esc(body)}}"
        }
        asyncFunction("post") { a -> fetch(a[0].toString()) }
        asyncFunction("postFull") { a -> "{\"code\":0,\"finalUrl\":\"\",\"headers\":{},\"body\":\"\"}" }
        asyncFunction("request") { a -> fetch(a.getOrNull(1).toString()) }
        function<String>("cookies") { "{}" }
    }
    qjs.define("html") {
        function<String>("parse") { a ->
            val raw = a.getOrNull(0)?.toString().orEmpty(); if (raw.isBlank()) return@function ""
            val h = "h" + docs.size; docs[h] = Jsoup.parse(raw, a.getOrNull(1)?.toString().orEmpty()); h
        }
        function<String>("selectDoc") { a ->
            val d = docs[a[0].toString()] ?: return@function "[]"
            "[" + d.select(a[1].toString()).joinToString(",") { elJson(it) } + "]"
        }
        function<String>("selectFirstDoc") { a ->
            val d = docs[a[0].toString()] ?: return@function "null"
            d.selectFirst(a[1].toString())?.let { elJson(it) } ?: "null"
        }
        function<String>("textDoc") { a -> docs[a[0].toString()]?.text().orEmpty() }
        function<String>("attrDoc") { a -> "" }
        function<String>("select") { a ->
            val raw = a.getOrNull(0)?.toString().orEmpty(); val css = a.getOrNull(1)?.toString().orEmpty()
            if (raw.isBlank() || css.isBlank()) return@function "[]"
            val d = Jsoup.parse(raw, a.getOrNull(2)?.toString().orEmpty())
            "[" + d.select(css).joinToString(",") { elJson(it) } + "]"
        }
        function<String>("selectFirst") { a ->
            val raw = a.getOrNull(0)?.toString().orEmpty(); val css = a.getOrNull(1)?.toString().orEmpty()
            if (raw.isBlank() || css.isBlank()) return@function "null"
            Jsoup.parse(raw, a.getOrNull(2)?.toString().orEmpty()).selectFirst(css)?.let { elJson(it) } ?: "null"
        }
        function<String>("text") { a -> Jsoup.parse(a.getOrNull(0)?.toString().orEmpty()).text() }
        function<String>("attr") { a -> "" }
        function<String>("absUrl") { a ->
            val b = a.getOrNull(0)?.toString().orEmpty(); val r = a.getOrNull(1)?.toString().orEmpty()
            if (r.startsWith("http")) r else runCatching { java.net.URI(b).resolve(r).toString() }.getOrDefault(r)
        }
    }
    qjs.define("crypto") {
        function<String>("btoa") { a -> java.util.Base64.getEncoder().encodeToString(a[0].toString().toByteArray()) }
        function<String>("atob") { a -> String(java.util.Base64.getDecoder().decode(a[0].toString())) }
        function<String>("urlEncode") { a -> java.net.URLEncoder.encode(a[0].toString(), "UTF-8") }
        function<String>("urlDecode") { a -> java.net.URLDecoder.decode(a[0].toString(), "UTF-8") }
        function<String>("b64UrlDecode") { a -> String(java.util.Base64.getUrlDecoder().decode(a[0].toString())) }
        function<String>("md5") { "" }; function<String>("sha256") { "" }
        function<String>("hmacSha256") { "" }; function<String>("aesCbcDecrypt") { "" }
        function<String>("aesGcmDecrypt") { "" }
    }
    qjs.define("extractors") {
        asyncFunction("resolve") { "[]" }
        asyncFunction("hosts") { "[]" }
    }

    val prelude = """
        globalThis.__settings = {};
        globalThis.setting = (k, defVal) => (globalThis.__settings && k in globalThis.__settings) ? globalThis.__settings[k] : defVal;
        globalThis.atob = (s) => crypto.atob(String(s ?? ""));
        globalThis.btoa = (s) => crypto.btoa(String(s ?? ""));
        globalThis.encodeUrl = (s) => crypto.urlEncode(String(s ?? ""));
        globalThis.decodeUrl = (s) => crypto.urlDecode(String(s ?? ""));
        globalThis.dom = (rawHtml, baseUrl = "") => {
          const handle = html.parse(String(rawHtml ?? ""), baseUrl);
          return {
            select: (css) => handle ? JSON.parse(html.selectDoc(handle, css)) : [],
            first: (css) => handle ? JSON.parse(html.selectFirstDoc(handle, css)) : null,
            text: (css = "") => handle ? html.textDoc(handle, css) : "",
            attr: (css, attrName) => handle ? html.attrDoc(handle, css, attrName) : "",
            absUrl: (rel) => html.absUrl(baseUrl, rel)
          };
        };
    """.trimIndent()

    try {
        qjs.evaluate<Any?>(prelude + "\n" + script)
        println("1. chargement du script : OK")
    } catch (t: Throwable) {
        println("1. chargement du script : ECHEC ${t.javaClass.simpleName}: ${t.message}"); qjs.close(); return@runBlocking
    }

    for (nom in listOf("categories", "getMainPage", "search", "load", "loadLinks")) {
        val t = qjs.evaluate<String?>("String(typeof globalThis.$nom)")
        println("2. typeof globalThis.$nom = $t")
    }

    val wrapped = "(async () => { const __r = ($appel); return JSON.stringify(__r ?? {}); })()"
    val t0 = System.currentTimeMillis()
    try {
        val raw = qjs.evaluate<String?>(wrapped)
        println("3. ACTUEL (${System.currentTimeMillis() - t0} ms) : " + (raw?.take(120) ?: "null"))
    } catch (t: Throwable) {
        println("3. ACTUEL ECHEC ${t.javaClass.simpleName}: ${t.message}")
    }

    // Correctif : on ne rend pas la promesse, on depose le resultat dans une
    // globale ; awaitAsyncJobs() a deja vide la file de promesses quand le
    // premier evaluate rend la main.
    val t1 = System.currentTimeMillis()
    try {
        qjs.evaluate<Any?>(
            "globalThis.__esErr = null; globalThis.__esOut = null;\n" +
            "(async () => { try { const __r = ($appel); globalThis.__esOut = JSON.stringify(__r ?? {}); }" +
            " catch (e) { globalThis.__esErr = String((e && e.message) || e); } })();"
        )
        val err = qjs.evaluate<String?>("globalThis.__esErr === null ? '' : String(globalThis.__esErr)")
        val out = qjs.evaluate<String?>("globalThis.__esOut === null ? '' : String(globalThis.__esOut)")
        val ms = System.currentTimeMillis() - t1
        if (!err.isNullOrBlank()) println("4. CORRIGE (${ms} ms) erreur de script : $err")
        else {
            println("4. CORRIGE (${ms} ms) : " + (out?.take(220) ?: "null"))
            println("   longueur = ${out?.length ?: 0}")
        }
    } catch (t: Throwable) {
        println("4. CORRIGE ECHEC ${t.javaClass.simpleName}: ${t.message}")
    }
    qjs.close()
}

fun fetch(url: String): String = fetchFull(url).second

// HttpURLConnection de la JVM echoue en parallele dans ce bac a sable
// (code 0) la ou OkHttp, cote application, tient tres bien la charge.
// On serialise donc les requetes de la sonde : seule la logique du script
// est en cause ici, pas le debit.
private val verrou = Object()

fun fetchFull(url: String): Pair<Int, String> = synchronized(verrou) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.instanceFollowRedirects = true
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36 EndlessSea/0.33")
    c.connectTimeout = 15000; c.readTimeout = 20000
    val code = runCatching { c.responseCode }.getOrDefault(0)
    val body = runCatching { (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText() }.getOrDefault("")
    return@synchronized code to body
}
