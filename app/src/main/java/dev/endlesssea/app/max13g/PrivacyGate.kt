package dev.endlesssea.app.max13g

import android.content.Context

/**
 * Tranche 15 F : point d'application unique des décisions vie privée
 * (incognito, notifications, récents, délai de verrouillage) aux
 * endroits qui écrivent ou affichent. Avant, [IncognitoPolicy] et
 * consorts existaient sans aucun appelant : le panneau promettait un
 * incognito qui n'empêchait aucune écriture.
 */
object PrivacyGate {

    fun privacy(context: Context, profileId: String): ProfilePrivacy =
        ProfilePrivacyStore(context).privacy(profileId)

    fun shouldRecordHistory(
        context: Context,
        profileId: String,
        adultContent: Boolean,
        recordHistoryEnabled: Boolean,
    ): Boolean = IncognitoPolicy.shouldRecordHistory(
        privacy(context, profileId).incognito,
        adultContent,
        recordHistoryEnabled,
    )

    fun shouldRecordSearch(context: Context, profileId: String): Boolean =
        IncognitoPolicy.shouldRecordSearch(privacy(context, profileId).incognito)

    fun shouldSyncTracker(
        context: Context,
        profileId: String,
        adultContent: Boolean,
    ): Boolean = IncognitoPolicy.shouldSyncTracker(
        privacy(context, profileId).incognito,
        adultContent,
    )

    fun notificationPrivacy(context: Context, profileId: String): NotificationPrivacy =
        privacy(context, profileId).notificationPrivacy

    fun hideInRecents(context: Context, profileId: String): Boolean =
        privacy(context, profileId).hideInRecents

    fun lockDelay(context: Context, profileId: String): LockDelay =
        privacy(context, profileId).lockDelay

    fun biometricUnlock(context: Context, profileId: String): Boolean =
        privacy(context, profileId).biometricUnlock
}
