package dev.endlesssea.core.net

import java.net.InetAddress
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps

/**
 * §9 « Paramètres → Réseau → DNS » : DNS système (défaut), DNS-over-HTTPS
 * Cloudflare ou Google, **avec repli automatique** sur le résolveur système —
 * un DoH en panne ne casse jamais la connexion.
 *
 * Appliqué à la prochaine création du client HTTP (redémarrage de l'app).
 */
object EsNet {

    /** system | cloudflare | google | quad9 | adguard | mullvad | custom. */
    @JvmField
    @Volatile
    var dnsMode: String = "system"

    /** URL DoH utilisée seulement quand [dnsMode] vaut "custom". */
    @JvmField
    @Volatile
    var customDohUrl: String = ""

    /** §es-117 : hors-ligne strict (voir [StrictOffline]). Défaut : inactif. */
    @JvmField
    @Volatile
    var strictOffline: Boolean = false

    /** User-Agent personnalisé global (vide = User-Agent par défaut). */
    @JvmField
    @Volatile
    var customUserAgent: String = ""

    /** Proxy global : "none" | "http" | "socks". */
    @JvmField
    @Volatile
    var proxyType: String = "none"

    @JvmField
    @Volatile
    var proxyHost: String = ""

    @JvmField
    @Volatile
    var proxyPort: Int = 8080

    @JvmField
    @Volatile
    var proxyUser: String = ""

    @JvmField
    @Volatile
    var proxyPassword: String = ""

    /** Résolveur pour le mode choisi ; null = garder le DNS système (défaut OkHttp). */
    val dns: Dns? get() = when (dnsMode) {
        "cloudflare" -> buildDoh("https://cloudflare-dns.com/dns-query", "1.1.1.1", "1.0.0.1")
        "google" -> buildDoh("https://dns.google/dns-query", "8.8.8.8", "8.8.4.4")
        "quad9" -> buildDoh("https://dns.quad9.net/dns-query", "9.9.9.9", "149.112.112.112")
        "adguard" -> buildDoh("https://dns.adguard-dns.com/dns-query", "94.140.14.14", "94.140.15.15")
        "mullvad" -> buildDoh("https://dns.mullvad.net/dns-query", "194.242.2.2", "193.19.108.2")
        "custom" -> customDohUrl.takeIf { it.startsWith("https://") }?.let { buildDoh(it, "1.1.1.1", "8.8.8.8") }
        else -> null
    }

    private fun buildDoh(url: String, vararg bootstrapIps: String): Dns {
        val bootstrap = bootstrapIps.mapNotNull { ip ->
            runCatching { InetAddress.getByName(ip) }.getOrNull()
        }
        val plain = OkHttpClient.Builder().build() // sans DNS personnalisé (évite la boucle)
        val doh = DnsOverHttps.Builder()
            .client(plain)
            .url(url.toHttpUrl())
            .bootstrapDnsHosts(bootstrap)
            .resolvePrivateAddresses(false)
            .build()
        // Repli : si DoH échoue → DNS système. Jamais de connexion cassée.
        return object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                runCatching { doh.lookup(hostname) }
                    .getOrElse { Dns.SYSTEM.lookup(hostname) }
        }
    }

    // ------------------------------------------------- §taille-avant-téléchargement

    private val probeClient: OkHttpClient by lazy {
        HttpClients.baseBuilder()
            .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    private fun request(url: String, headers: Map<String, String>) =
        okhttp3.Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }

    /** Taille annoncée pour un fichier direct ; Range GET d'abord, HEAD en repli. */
    fun contentLength(url: String, headers: Map<String, String> = emptyMap()): Long? =
        HttpSizeProbe(probeClient).contentLength(url, headers)

    /** Corps texte d'une URL (playlists HLS), ou null en cas d'échec. */
    fun text(url: String, headers: Map<String, String> = emptyMap()): String? = runCatching {
        probeClient.newCall(request(url, headers).get().build()).execute().use { res ->
            if (res.isSuccessful) res.body?.string() else null
        }
    }.getOrNull()
}
