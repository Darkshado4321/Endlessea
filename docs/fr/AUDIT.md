# Audit Endless Sea — Phase 1 (stabilisation) + Phase 2 (fondations)

> Audit historique. Pour les corrections actuelles de reprise locale, métadonnées, scan et sauvegarde, consulter [Fiabilité et sauvegardes](../maintenance/reliability-and-backups.md). Ne pas assimiler les conclusions de cette archive à des tests appareil récents.


*Dernière révision : 2026-10-05 — post v0.8.0.*

Légende : ✅ terminé · 🟡 partiel · 🔴 cassé/absent.

## COMPOSANTS — Phase 1

### 1. Compilation — ✅
- Modules : app, core, data, downloader, extensions-api, extensions-loader, player.
- CI GitHub Actions : `assembleDebug` vert sur v0.8.0 (commit 7c2c642).
- Risque : build local non exécuté dans l'environnement agent (Gradle lourd) ; CI = seule source de vérité.

### 2. Crash de mise à jour (§5/§16) — ✅ (v0.8.0)
- `AppUpdateInstaller` : destination `ExternalFilesDir` (plus de permission stockage),
  garde `canRequestPackageInstalls` → écran de réglage système, runCatching → Toast +
  repli navigateur. Permission `REQUEST_INSTALL_PACKAGES` ajoutée.
- Non vérifié : installation réelle sur appareil physique Android 8 (pas d'appareil
  dans l'environnement). Flow validé en revue de code + CI uniquement.

### 3. WebView (§3) — ✅ (v2)
- Fait : barre de progression, état timeout explicite (25 s) + Réessayer, détection DOM page blanche, restauration d'état sur rotation (`onSaveInstanceState` / `configChanges`), récupération `onRenderProcessGone`, dialogue SSL explicite, `destroy` en `onDestroy`, back interne, cookies synchronisés via `CookieManager`, sémaphore anti-chevauchement sur `HeadlessStreamSniffer`.

### 4. Images des extensions (§4) — ✅
- `EsImages` (ImageLoader global : OkHttp durci + cache + crossfade), URL purgée anti-`javascript:`, `SafeAsyncImage` (placeholder + erreur), icônes des dépôts/extensions/IPTV (`tvg-logo`).

### 5. Téléchargements « 36 Ko » (§6) — ✅
- Garde taille minimale + refus explicite FR + journal `EsLog` + tableau de bord temps réel + jauge de stockage SAF/SD + bascule serveur alternatif.

### 6. Gestion des erreurs (§7) — ✅ (v2)
- `EsLog` (journal persistant + niveaux `i`/`w`/`e`) + écran 🩺 Diagnostic complet (rafraîchir/copier/exporter/effacer) + traces étendues aux moteurs d'extraction (`.js`, `.json`, `.esx`), effets audio/lecteur et WebView CAPTCHA.

### 7. Compatibilité Android 8 / API 26 — ✅
- `minSdk 26`, encoche gérée `ALWAYS` (API 30+) / `SHORT_EDGES` (API 28–29), signatures via `GET_SIGNING_CERTIFICATES` (API 28+), matrices émulateur CI API 26 / 29 / 34.

### 8. DNS (§9) — ✅
- DoH Cloudflare/Google/Quad9/AdGuard/Mullvad/Personnalisé + repli silencieux ; réglage dans Réseau & DNS.

## COMPOSANTS — Phase 2 (consolidée en v2)

### 9. Modèle Media & Sauvegardes — ✅
- `CrossSourceBackupMerger` : rapprochement inter-sources via `titleKey` normalisé + année + type lors de la fusion JSON v2.
- Coffre `SecureTokenVault` (`AndroidKeyStore` AES-256-GCM) pour tous les jetons OAuth2 / API, plus chiffrement portable PBKDF2 + AES-256-GCM optionnel sur les exports JSON v2.
- Suppression de `.fallbackToDestructiveMigration()` sur la base Room.

### 10-14. Métadonnées / trackers / lecteur / réseau — ✅
- Trackers multi-services (AniList, MAL, Shikimori, Simkl, Kitsu, Trakt, TMDB) + IPTV (UDP/RTP/RTSP, XMLTV, Xtream Codes) + Torrent (MSE/PE, uTP, PEX).
- Lecteur avec backend natif `libmpv` + `libass-android`, deband GPU, séparation Audio Tracks / Égaliseur, synchro live Audio/Sous-titres et flou GPU `RenderEffect` (Android 12+).

## État de validation
- Tests unitaires JVM & Robolectric étendus à tous les modules (`core`, `data`, `player`, `downloader`, `extensions-loader`, `app`) + matrice CI émulateur API 26 / 29 / 34.
