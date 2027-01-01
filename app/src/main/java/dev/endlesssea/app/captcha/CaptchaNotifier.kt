package dev.endlesssea.app.captcha

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.endlesssea.extensions.api.captcha.CaptchaContract
import dev.endlesssea.extensions.api.error.SourceException
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest

/**
 * §captcha (ES-009) — logique pure des notifications de défi : identifiants,
 * regroupement, état persisté, visibilité. Sans Android, pour être testée
 * en JVM ordinaire ; l'exécution vit dans [CaptchaNotifier].
 *
 * Décisions :
 *  - un identifiant **par hôte** (dérivé d'un hachage, sondage en cas de
 *    collision) : deux défis simultanés donnent deux notifications
 *    groupées, un même hôte qui rééchoue met la sienne à jour au lieu
 *    d'écraser celle d'un autre ou d'empiler des doublons ;
 *  - l'état persisté ne contient **ni nom d'hôte, ni URL, ni en-têtes**:
 *    seulement l'identifiant, le hachage de l'hôte, le drapeau adulte et
 *    l'horodatage. Il survit à la mort du processus pour reconstruire le
 *    résumé du groupe, sans créer un historique de sites visités ;
 *  - source adulte **ou inconnue**: visibilité secrète et aucun nom
 *    d'hôte. Le défi ne transporte pas l'identifiant de la source, donc
 *    quand aucun rapprochement hôte → extension n'est possible, on choisit
 *    le côté discret plutôt que de risquer d'afficher un hôte adulte sur
 *    l'écran verrouillé.
 */
object CaptchaNotificationLogic {

    const val GROUP_KEY = "dev.endlesssea.app.captcha.GROUP"

    /** Résumé du groupe ; distinct de tout identifiant d'enfant. */
    const val SUMMARY_ID = 0x0C9FFF

    /** Plage des identifiants d'enfants, loin de l'ancien id unique 0x0CAF. */
    const val ID_BASE = 0x0CA000
    const val ID_RANGE = 0x1000

    /** Au-delà, les plus anciens défis en attente sont abandonnés. */
    const val MAX_ENTRIES = 32

    /** Un défi en attente de résolution, tel que persisté. */
    data class Entry(
        val notificationId: Int,
        val hostKey: String,
        val sourceIsNsfw: Boolean,
        val createdAtMs: Long,
    )

    /** Ce qu'on sait d'une source installée pour décider de la visibilité. */
    data class SourceDescriptor(val sourceUrl: String?, val sourceIsNsfw: Boolean)

    data class UpsertResult(
        val entries: List<Entry>,
        val entry: Entry,
        val evicted: List<Entry>,
    )

    data class Summary(val count: Int, val visibility: Int, val text: String)

    /** Hôte normalisé d'une URL, ou null si illisible / sans point. */
    fun hostOf(url: String?): String? {
        val host = runCatching { URI(url?.trim().orEmpty()).host }.getOrNull()
        return CaptchaMuteList.normalizeHost(host)
    }

    /**
     * Clé stable d'un hôte : hachage SHA-256 hexadécimal. Deux défis du
     * même hôte partagent la clé (et donc la notification) ; la clé
     * persistée ne permet pas de relire le nom de l'hôte.
     */
    fun hostKey(host: String?, pageUrl: String): String {
        val basis = CaptchaMuteList.normalizeHost(host)
            ?: pageUrl.trim().lowercase()
        val digest = MessageDigest.getInstance("SHA-256").digest(basis.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Identifiant déterministe pour [hostKey], en sondant (+1, avec
     * rebouclage dans la plage) si l'identifiant naturel est déjà pris
     * par un autre hôte ou par le résumé.
     */
    fun notificationId(hostKey: String, takenIds: Set<Int>): Int {
        val seed = hostKey.take(8).toLongOrNull(16) ?: hostKey.hashCode().toLong()
        var offset = ((seed % ID_RANGE) + ID_RANGE) % ID_RANGE
        repeat(ID_RANGE) {
            val candidate = ID_BASE + offset.toInt()
            if (candidate != SUMMARY_ID && candidate !in takenIds) return candidate
            offset = (offset + 1) % ID_RANGE
        }
        // Plage pleine (ne peut arriver qu'avec MAX_ENTRIES << ID_RANGE
        // si l'appelant passe des ids étrangers) : repli sur la base.
        return ID_BASE
    }

    /**
     * Ajoute ou met à jour le défi de cet hôte.
     *
     * Le drapeau adulte est **monotone** pour une entrée en attente : une
     * fois secrète, une notification ne redevient pas visible sur l'écran
     * verrouillé parce qu'un rapprochement ultérieur conclurait autrement.
     */
    fun upsert(
        entries: List<Entry>,
        hostKey: String,
        sourceIsNsfw: Boolean,
        nowMs: Long,
    ): UpsertResult {
        val existing = entries.firstOrNull { it.hostKey == hostKey }
        val entry = if (existing != null) {
            existing.copy(sourceIsNsfw = existing.sourceIsNsfw || sourceIsNsfw)
        } else {
            Entry(
                notificationId = notificationId(hostKey, entries.map { it.notificationId }.toSet()),
                hostKey = hostKey,
                sourceIsNsfw = sourceIsNsfw,
                createdAtMs = nowMs,
            )
        }
        val merged = (entries.filterNot { it.hostKey == hostKey } + entry)
            .sortedBy { it.createdAtMs }
        // Évinction des plus anciennes, jamais celle qu'on vient de
        // traiter (une mise à jour garde son horodatage d'origine).
        val excess = merged.size - MAX_ENTRIES
        val evicted = if (excess > 0) {
            merged.filterNot { it.hostKey == hostKey }.take(excess)
        } else {
            emptyList()
        }
        val kept = merged.filterNot { candidate -> evicted.any { it.hostKey == candidate.hostKey } }
        return UpsertResult(entries = kept, entry = entry, evicted = evicted)
    }

    /**
     * Retire une notification écartée par l'utilisateur. Écarter le
     * résumé écarte tout le groupe : l'état suit.
     */
    fun remove(entries: List<Entry>, notificationId: Int): List<Entry> =
        if (notificationId == SUMMARY_ID) emptyList()
        else entries.filterNot { it.notificationId == notificationId }

    /**
     * Réconcilie l'état persisté avec les notifications réellement
     * présentes (écartées pendant que le processus était mort, tapées,
     * ou permission révoquée entre-temps).
     */
    fun retainActive(entries: List<Entry>, activeNotificationIds: Set<Int>): List<Entry> =
        entries.filter { it.notificationId in activeNotificationIds }

    /** Visibilité écran verrouillé d'un enfant. */
    fun childVisibility(sourceIsNsfw: Boolean): Int =
        CaptchaPolicy.lockScreenVisibility(sourceIsNsfw)

    /** Texte d'un enfant : jamais de nom d'hôte pour une source adulte. */
    fun childText(host: String?, sourceIsNsfw: Boolean): String =
        CaptchaPolicy.notificationText(if (sourceIsNsfw) null else host, sourceIsNsfw)

    /**
     * Résumé du groupe, posté seulement à partir de deux défis (avec un
     * seul, le résumé ferait doublon). Texte générique sans hôte ; secret
     * dès qu'un enfant l'est.
     */
    fun summaryFor(entries: List<Entry>): Summary? {
        if (entries.size < 2) return null
        val anyNsfw = entries.any { it.sourceIsNsfw }
        return Summary(
            count = entries.size,
            visibility = CaptchaPolicy.lockScreenVisibility(anyNsfw),
            text = "${entries.size} vérifications demandées",
        )
    }

    /** Vrai si [challengeHost] relève du site déclaré par [sourceUrl]. */
    fun hostMatches(challengeHost: String?, sourceUrl: String?): Boolean {
        val host = CaptchaMuteList.normalizeHost(challengeHost) ?: return false
        val declared = hostOf(sourceUrl) ?: return false
        // Frontière de point des deux côtés : « cdn.site.test » relève de
        // « site.test », mais « monsite.test » n'en relève pas.
        return host == declared || host.endsWith(".$declared") || declared.endsWith(".$host")
    }

    /**
     * La source de ce défi est-elle adulte ?
     *
     * Vrai si une source installée couvrant l'hôte est adulte. Faux
     * seulement si une source couvrant l'hôte est connue non adulte.
     * Inconnu (hôte illisible, aucune source déclarée pour cet hôte,
     * registre injoignable) : vrai, par discrétion — voir l'en-tête.
     */
    fun sourceIsNsfw(challengeHost: String?, sources: List<SourceDescriptor>): Boolean {
        val matching = sources.filter { hostMatches(challengeHost, it.sourceUrl) }
        if (matching.isEmpty()) return true
        return matching.any { it.sourceIsNsfw }
    }

    /** Sérialisation persistée : une ligne `id|adulte|créé|cléHôte` par entrée. */
    fun encode(entries: List<Entry>): String =
        entries.sortedBy { it.createdAtMs }.joinToString("\n") { entry ->
            "${entry.notificationId}|${if (entry.sourceIsNsfw) 1 else 0}|${entry.createdAtMs}|${entry.hostKey}"
        }

    /** Relecture tolérante : lignes corrompues ignorées, doublons écartés. */
    fun decode(raw: String?): List<Entry> {
        if (raw.isNullOrBlank()) return emptyList()
        val seenIds = mutableSetOf<Int>()
        val seenKeys = mutableSetOf<String>()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.trim().split('|')
            if (parts.size != 4) return@mapNotNull null
            val id = parts[0].toIntOrNull() ?: return@mapNotNull null
            val nsfw = when (parts[1]) {
                "0" -> false
                "1" -> true
                else -> return@mapNotNull null
            }
            val createdAt = parts[2].toLongOrNull()?.takeIf { it > 0L } ?: return@mapNotNull null
            val key = parts[3].takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
                ?: return@mapNotNull null
            if (id !in ID_BASE until ID_BASE + ID_RANGE) return@mapNotNull null
            if (!seenIds.add(id) || !seenKeys.add(key)) return@mapNotNull null
            Entry(notificationId = id, hostKey = key, sourceIsNsfw = nsfw, createdAtMs = createdAt)
        }.sortedBy { it.createdAtMs }.toList().takeLast(MAX_ENTRIES)
    }
}

/**
 * §captcha — prévient d'un défi **sans** voler le premier plan.
 *
 * Réglages discrets, chacun pour une raison précise :
 *  - `IMPORTANCE_LOW`: pas de son, pas de vibration. Un défi anti-bot
 *    n'est pas un événement qui mérite de faire sonner le téléphone.
 *  - `setOnlyAlertOnce`: une source qui échoue en boucle ne doit pas
 *    produire une alerte par tentative.
 *  - une notification **par hôte**, regroupées sous un résumé générique :
 *    deux défis simultanés coexistent au lieu de s'écraser (l'ancien
 *    identifiant unique le faisait).
 *  - visibilité réduite sur l'écran verrouillé, secrète et sans nom
 *    d'hôte pour les sources adultes ou inconnues.
 *  - `setDeleteIntent`: écarter une notification retire son entrée de
 *    l'état persisté et met le résumé à jour. Le récepteur est enregistré
 *    dynamiquement (pas d'entrée manifeste dans ce périmètre) ; si le
 *    processus est mort au moment de l'écartement, la réconciliation avec
 *    les notifications actives, au prochain démarrage ou défi, purge
 *    l'entrée périmée.
 *  - toucher la notification ouvre la page de vérification — c'est le
 *    chemin de retour, l'utilisateur garde la main.
 */
object CaptchaNotifier {

    const val CHANNEL = "captcha"

    private const val PREFS = "captcha_notifications"
    private const val KEY_ENTRIES = "pending_entries"
    private const val ACTION_DISMISSED = "dev.endlesssea.app.CAPTCHA_NOTIFICATION_DISMISSED"
    private const val EXTRA_NOTIFICATION_ID = "dev.endlesssea.extra.CAPTCHA_NOTIFICATION_ID"

    /** Ancien identifiant unique (≤ 2.0.29) : annulé à la restauration. */
    private const val LEGACY_NOTIFICATION_ID = 0x0CAF

    private val lock = Any()

    @Volatile
    private var dismissReceiverRegistered = false

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            if (intent?.action != ACTION_DISMISSED) return
            val id = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
            if (id > 0) onDismissed(context, id)
        }
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Vérifications anti-robot", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                lockscreenVisibility = CaptchaPolicy.VISIBILITY_PRIVATE
                description = "Signale qu'une source demande une vérification"
            },
        )
    }

    /**
     * À appeler au démarrage : canal, récepteur d'écartement, purge de
     * l'ancienne notification unique et réconciliation de l'état persisté
     * avec les notifications encore présentes.
     */
    fun restore(context: Context) {
        val appContext = context.applicationContext ?: context
        ensureChannel(appContext)
        registerDismissReceiver(appContext)
        synchronized(lock) {
            runCatching {
                NotificationManagerCompat.from(appContext).cancel(LEGACY_NOTIFICATION_ID)
            }
            val entries = reconcileLocked(appContext, load(appContext))
            save(appContext, entries)
            updateSummaryLocked(appContext, entries)
        }
    }

    fun notify(context: Context, challenge: SourceException.CaptchaRequired, sourceIsNsfw: Boolean = false) {
        val appContext = context.applicationContext ?: context
        ensureChannel(appContext)
        registerDismissReceiver(appContext)
        synchronized(lock) {
            // Sans permission, rien n'est posté ni persisté : un état sans
            // notification produirait un résumé fantôme plus tard, et
            // l'URL/les en-têtes ne sont volontairement pas conservés.
            if (!canPost(appContext)) {
                save(appContext, emptyList())
                runCatching { NotificationManagerCompat.from(appContext).cancel(CaptchaNotificationLogic.SUMMARY_ID) }
                return
            }
            val host = CaptchaNotificationLogic.hostOf(challenge.pageUrl)
            val hostKey = CaptchaNotificationLogic.hostKey(host, challenge.pageUrl)
            val current = reconcileLocked(appContext, load(appContext))
            val result = CaptchaNotificationLogic.upsert(
                entries = current,
                hostKey = hostKey,
                sourceIsNsfw = sourceIsNsfw,
                nowMs = System.currentTimeMillis(),
            )
            save(appContext, result.entries)
            result.evicted.forEach { evicted ->
                runCatching { NotificationManagerCompat.from(appContext).cancel(evicted.notificationId) }
            }

            val entry = result.entry
            val intent = Intent().apply {
                setClassName("dev.endlesssea.app", "dev.endlesssea.extensions.loader.captcha.CaptchaActivity")
                putExtra(CaptchaContract.EXTRA_PAGE_URL, challenge.pageUrl)
                putExtra(CaptchaContract.EXTRA_HEADERS_JSON, JSONObject(challenge.headers).toString())
                // Le data distingue les PendingIntent d'hôtes différents,
                // en plus du requestCode = identifiant de notification.
                data = android.net.Uri.parse("endlesssea://captcha/${entry.notificationId}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pending = PendingIntent.getActivity(
                appContext,
                entry.notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Vérification demandée")
                .setContentText(CaptchaNotificationLogic.childText(host, entry.sourceIsNsfw))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setGroup(CaptchaNotificationLogic.GROUP_KEY)
                .setVisibility(CaptchaNotificationLogic.childVisibility(entry.sourceIsNsfw))
                .setContentIntent(pending)
                .setDeleteIntent(deletePendingIntent(appContext, entry.notificationId))
                .build()

            runCatching {
                NotificationManagerCompat.from(appContext).notify(entry.notificationId, notification)
            }
            updateSummaryLocked(appContext, result.entries)
        }
    }

    /** Écartement par l'utilisateur (swipe / tout effacer / résumé). */
    internal fun onDismissed(context: Context, notificationId: Int) {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            val entries = CaptchaNotificationLogic.remove(load(appContext), notificationId)
            save(appContext, entries)
            updateSummaryLocked(appContext, entries)
        }
    }

    private fun registerDismissReceiver(context: Context) {
        if (dismissReceiverRegistered) return
        synchronized(lock) {
            if (dismissReceiverRegistered) return
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    dismissReceiver,
                    IntentFilter(ACTION_DISMISSED),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                dismissReceiverRegistered = true
            }
        }
    }

    private fun deletePendingIntent(context: Context, notificationId: Int): PendingIntent {
        // Action propre à l'app, limitée à son paquet : le récepteur
        // dynamique non exporté la reçoit, aucune autre app ne peut
        // l'émettre à notre place de façon utile.
        val intent = Intent(ACTION_DISMISSED)
            .setPackage(context.packageName)
            .putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        return PendingIntent.getBroadcast(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Poste ou annule le résumé selon l'état. Appelé sous [lock]. */
    private fun updateSummaryLocked(context: Context, entries: List<CaptchaNotificationLogic.Entry>) {
        val summary = CaptchaNotificationLogic.summaryFor(entries)
        if (summary == null || !canPost(context)) {
            runCatching { NotificationManagerCompat.from(context).cancel(CaptchaNotificationLogic.SUMMARY_ID) }
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Vérifications demandées")
            .setContentText(summary.text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            // Pas d'autoCancel ni d'intent de contenu : toucher le résumé
            // déplie le groupe, l'écarter écarte tout le groupe.
            .setGroup(CaptchaNotificationLogic.GROUP_KEY)
            .setGroupSummary(true)
            .setVisibility(summary.visibility)
            .setDeleteIntent(deletePendingIntent(context, CaptchaNotificationLogic.SUMMARY_ID))
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(CaptchaNotificationLogic.SUMMARY_ID, notification)
        }
    }

    /**
     * Ne garde que les entrées dont la notification est encore là.
     * Appelé sous [lock]. Si le gestionnaire est injoignable, l'état est
     * conservé tel quel plutôt que purgé à l'aveugle.
     */
    private fun reconcileLocked(
        context: Context,
        entries: List<CaptchaNotificationLogic.Entry>,
    ): List<CaptchaNotificationLogic.Entry> {
        if (entries.isEmpty()) return entries
        val manager = context.getSystemService(NotificationManager::class.java) ?: return entries
        val activeIds = runCatching {
            manager.activeNotifications.map { it.id }.toSet()
        }.getOrNull() ?: return entries
        return CaptchaNotificationLogic.retainActive(entries, activeIds)
    }

    private fun canPost(context: Context): Boolean {
        // POST_NOTIFICATIONS n'existe qu'à partir d'Android 13 ; le
        // vérifier avant rendait la notification impossible sur API < 33.
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun load(context: Context): List<CaptchaNotificationLogic.Entry> =
        CaptchaNotificationLogic.decode(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ENTRIES, null),
        )

    private fun save(context: Context, entries: List<CaptchaNotificationLogic.Entry>) {
        // commit plutôt qu'apply : l'état doit survivre à une mort du
        // processus juste après le post de la notification. Le contenu
        // (hachages, drapeaux, horodatages) ne contient aucun hôte ni URL.
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_ENTRIES, CaptchaNotificationLogic.encode(entries))
                .commit()
        }
    }
}
