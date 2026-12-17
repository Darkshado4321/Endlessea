# 03 — Technology Choices & Justification

> 🇫🇷 **Résumé** : choix techniques justifiés (point 4 du cahier des charges) : Kotlin 2.1 + Compose Material 3, Hilt, Room, OkHttp, Media3/ExoPlayer, Coil, WorkManager, kotlinx.serialization. `minSdk 26 / target 35`. Catalogue de versions unique dans `gradle/libs.versions.toml`.

| Area | Choice | Version | Why (justification) |
|---|---|---|---|
| Language | **Kotlin** | 2.1.0 | Ecosystem standard on Android; coroutines/Flow are the backbone of the engines. |
| UI toolkit | **Jetpack Compose + Material 3** | BOM 2024.12.01 | Modern, declarative, fast on low-end (no XML inflation); Material 3 dynamic theming (light/dark spec §24); TV-compatible focus model later. |
| Architecture | **MVVM + UDF, multi-module** | — | Proven by une bibliothèque locale/une bibliothèque locale; module isolation = replaceability (spec §25). |
| DI | **Hilt** | 2.52 | Standard, compile-time safe, works with ViewModels + WorkManager. |
| DB | **Room** (+ Flow) | 2.6.1 | Offline-first library/history/downloads; offline-first persistence; kapt→KSP. |
| Settings | **DataStore Preferences** | 1.1.1 | Typed, async, replaces SharedPreferences. |
| HTTP | **OkHttp** | 4.12.0 | Range downloads, interceptors (cookies, retries, logging), per-extension clients; battle-tested by every reference project. |
| HTML parsing (extensions) | **jsoup** | 1.18.1 | The de-facto scraper toolkit for extensions. |
| JSON | **kotlinx.serialization** | 1.7.3 | Reflection-free, small, KSP-generated — fast on low-end; used for manifests, repo index, DTOs. |
| Player | **Media3 / ExoPlayer + optional `libmpv`** | 1.5.1 / mpv 0.1.9 | Media3 for low RAM & hardware compatibility; `libmpv` + `libass-android` native bridge via `PlayerEngine` for advanced ASS/SSA styling and GPU deband/tone-mapping. |
| Images | **Coil** | 2.7.0 | Coroutine-native, small, memory/disk cache; used everywhere for posters, banners and IPTV `tvg-logo`. |
| Background work | **Foreground Service (+ WorkManager)** | WM 2.10.0 | Downloads need a user-visible FG service (`dataSync`); WorkManager handles periodic update checks, source health & rotating JSON v2 backups. |
| Desugaring | `coreLibraryDesugaring` | 2.1.4 | `java.time` on API 26+ (spec §15). |
| Rich subtitles | **libass-android + native libmpv** | integrated | Full ASS/SSA karaoke & custom styling inside the player alongside SRT/VTT/TTML. |
| Extension Runtimes | **`.esx` (Kotlin/DEX) + QuickJS (`1.1.3`) + JSON** | QJS 1.1.3 | Creators keep full freedom across compiled `.esx` plugins, sandboxed QuickJS `.js` providers, and declarative `.json` rules. |
| Build | **Gradle KTS + version catalog** | AGP 8.7.3 | `libs.versions.toml` = single source of truth; KSP (no kapt slowdowns); zero proprietary telemetry/analytics SDKs. |
| Tests | JUnit4, Truth, Robolectric, MockWebServer, Compose UI Test | see catalog | Full matrix across all modules + API 26/29/34 emulator CI matrix. |

## Explicitly rejected / postponed
- **Flutter/React Native**: the extension ecosystem lives in Kotlin/Java; native perf on low-end devices; single-platform focus (priorité Android).
- **Proprietary telemetry / analytics SDKs**: removed to keep a pure F-Droid-compatible FOSS build; all extension analytics remain opt-in and local-only.
- **SQLDelight**: Room wins on ecosystem familiarity and KSP tooling here; all migrations 1→10 are explicit with no destructive fallback.
- **`DownloadManager` system service**: too limited (no multi-connection, weak resume semantics, opaque progress) — we ship our own engine.
