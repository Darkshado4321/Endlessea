package dev.endlesssea.app.i18n

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Langue d'interface. Le français reste la source : une phrase absente du
 * dictionnaire s'affiche en français plutôt que de casser l'écran.
 */
object AppLanguage {
    val options: List<Pair<String, String>> = listOf(
        "fr" to "Français",
        "en" to "English",
        "es" to "Español",
        "pt" to "Português",
        "de" to "Deutsch",
        "it" to "Italiano",
        "ja" to "日本語",
        "ar" to "العربية",
    )
    val codes: Set<String> = options.map { it.first }.toSet()

    fun suggested(): String {
        val lang = java.util.Locale.getDefault().language.lowercase()
        return if (lang in codes) lang else "en"
    }

    fun metadataTag(code: String): String = when (code) {
        "en" -> "en-US"
        "es" -> "es-ES"
        "pt" -> "pt-BR"
        "de" -> "de-DE"
        "it" -> "it-IT"
        "ja" -> "ja-JP"
        "ar" -> "ar-SA"
        else -> "fr-FR"
    }
}

object AppText {
    private val language = MutableStateFlow("fr")
    val languageFlow: StateFlow<String> = language

    fun setLanguage(code: String) {
        language.value = code.takeIf { it in AppLanguage.codes } ?: "fr"
    }

    fun tr(french: String): String {
        val lang = language.value
        if (french.isEmpty()) return french
        if (lang == "fr") {
            // Pluriels « (s) » accordés quand le nombre est dans la phrase.
            return TransversalTextLogic.resolvePlurals(french, english = false)
        }
        exact(french, lang)?.let {
            return TransversalTextLogic.resolvePlurals(it, english = true)
        }
        // Phrases interpolées t("… $x …") : gabarits § (tranche 15 F).
        TransversalTextLogic.applyTemplate(french, transversalTemplates)?.let {
            return TransversalTextLogic.resolvePlurals(it, english = true)
        }
        // Compteur concaténé dans la phrase : « 3 résultat(s)… », « … (3) ».
        TransversalTextLogic.splitLeadingCount(french)?.let { (count, rest) ->
            exact(rest, lang)?.let { translated ->
                return TransversalTextLogic.resolvePlurals(
                    "$count $translated",
                    english = true,
                )
            }
        }
        TransversalTextLogic.splitTrailingCount(french)?.let { (base, count) ->
            exact(base, lang)?.let { translated -> return "$translated ($count)" }
        }
        return TransversalTextLogic.resolvePlurals(french, english = false)
    }

    private fun exact(french: String, lang: String): String? =
        phrases[french]?.get(lang) ?: phrases[french]?.get("en")
            ?: settingsPhrases[french]?.get(lang) ?: settingsPhrases[french]?.get("en")
}

@Composable
fun t(french: String): String {
    // Lecture du flux pour recomposer au changement de langue ; tr()
    // applique aussi l'accord des pluriels « (s) » en français.
    @Suppress("UNUSED_VARIABLE")
    val lang by AppText.languageFlow.collectAsStateWithLifecycle()
    return AppText.tr(french)
}


@Composable
fun LanguageSettingsRow(selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Langue de l'application"), style = MaterialTheme.typography.titleMedium)
        Text(
            t("Titres, synopsis et boutons suivent cette langue."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.options.forEach { (code, label) ->
                FilterChip(
                    selected = selected == code || (selected.isBlank() && code == AppLanguage.suggested()),
                    onClick = { onSelect(code) },
                    label = { Text(label) },
                )
            }
        }
    }
}

private val phrases: Map<String, Map<String, String>> = mapOf(
    "Accueil" to mapOf("en" to "Home", "es" to "Inicio", "pt" to "Início", "de" to "Start", "it" to "Home", "ja" to "ホーム", "ar" to "الرئيسية"),
    "Explorer" to mapOf("en" to "Explore", "es" to "Explorar", "pt" to "Explorar", "de" to "Entdecken", "it" to "Esplora", "ja" to "探す", "ar" to "استكشاف"),
    "Recherche" to mapOf("en" to "Search", "es" to "Buscar", "pt" to "Busca", "de" to "Suche", "it" to "Cerca", "ja" to "検索", "ar" to "بحث"),
    "Bibliothèque" to mapOf("en" to "Library", "es" to "Biblioteca", "pt" to "Biblioteca", "de" to "Bibliothek", "it" to "Libreria", "ja" to "ライブラリ", "ar" to "المكتبة"),
    "Téléchargements" to mapOf("en" to "Downloads", "es" to "Descargas", "pt" to "Downloads", "de" to "Downloads", "it" to "Download", "ja" to "ダウンロード", "ar" to "التنزيلات"),
    "Statistiques" to mapOf("en" to "Statistics", "es" to "Estadísticas", "pt" to "Estatísticas", "de" to "Statistik", "it" to "Statistiche", "ja" to "統計", "ar" to "إحصاءات"),
    "Paramètres" to mapOf("en" to "Settings", "es" to "Ajustes", "pt" to "Ajustes", "de" to "Einstellungen", "it" to "Impostazioni", "ja" to "設定", "ar" to "الإعدادات"),
    "Extensions" to mapOf("en" to "Extensions", "es" to "Extensiones", "pt" to "Extensões", "de" to "Erweiterungen", "it" to "Estensioni", "ja" to "拡張機能", "ar" to "الإضافات"),
    "Lire" to mapOf("en" to "Play", "es" to "Reproducir", "pt" to "Assistir", "de" to "Abspielen", "it" to "Riproduci", "ja" to "再生", "ar" to "تشغيل"),
    "Continuer" to mapOf("en" to "Continue", "es" to "Continuar", "pt" to "Continuar", "de" to "Fortsetzen", "it" to "Continua", "ja" to "続き", "ar" to "متابعة"),
    "Ép." to mapOf("en" to "Ep.", "es" to "Ep.", "pt" to "Ep.", "de" to "Ep.", "it" to "Ep.", "ja" to "話", "ar" to "حلقة"),
    "Vu" to mapOf("en" to "Watched", "es" to "Visto", "pt" to "Visto", "de" to "Gesehen", "it" to "Visto", "ja" to "視聴済み", "ar" to "شوهد"),
    "Hors ligne" to mapOf("en" to "Offline", "es" to "Sin conexión", "pt" to "Offline", "de" to "Offline", "it" to "Offline", "ja" to "オフライン", "ar" to "دون اتصال"),
    "Sélectionner" to mapOf("en" to "Select", "es" to "Seleccionar", "pt" to "Selecionar", "de" to "Auswählen", "it" to "Seleziona", "ja" to "選択", "ar" to "تحديد"),
    "Terminer" to mapOf("en" to "Done", "es" to "Listo", "pt" to "Concluir", "de" to "Fertig", "it" to "Fine", "ja" to "完了", "ar" to "تم"),
    "Partager la fiche" to mapOf("en" to "Share", "es" to "Compartir", "pt" to "Compartilhar", "de" to "Teilen", "it" to "Condividi", "ja" to "共有", "ar" to "مشاركة"),
    "Reprendre" to mapOf("en" to "Resume", "es" to "Reanudar", "pt" to "Retomar", "de" to "Fortsetzen", "it" to "Riprendi", "ja" to "再開", "ar" to "استئناف"),
    "Plus tard" to mapOf("en" to "Later", "es" to "Más tarde", "pt" to "Depois", "de" to "Später", "it" to "Più tardi", "ja" to "後で", "ar" to "لاحقاً"),
    "Reprendre la lecture ?" to mapOf("en" to "Resume playback?", "es" to "¿Reanudar la reproducción?", "pt" to "Retomar a reprodução?", "de" to "Wiedergabe fortsetzen?", "it" to "Riprendere la riproduzione?", "ja" to "再生を再開しますか？", "ar" to "استئناف التشغيل؟"),
    "Langue de l'application" to mapOf("en" to "App language", "es" to "Idioma de la aplicación", "pt" to "Idioma do aplicativo", "de" to "App-Sprache", "it" to "Lingua dell'app", "ja" to "アプリの言語", "ar" to "لغة التطبيق"),
    "Titres, synopsis et boutons suivent cette langue." to mapOf(
        "en" to "Titles, summaries and buttons follow this language.",
        "es" to "Títulos, sinopsis y botones siguen este idioma.",
        "pt" to "Títulos, sinopses e botões seguem este idioma.",
        "de" to "Titel, Zusammenfassungen und Schaltflächen folgen dieser Sprache.",
        "it" to "Titoli, trame e pulsanti seguono questa lingua.",
        "ja" to "タイトル、あらすじ、ボタンがこの言語になります。",
        "ar" to "العناوين والملخصات والأزرار تتبع هذه اللغة.",
    ),
    "Bienvenue" to mapOf("en" to "Welcome", "es" to "Bienvenido", "pt" to "Bem-vindo", "de" to "Willkommen", "it" to "Benvenuto", "ja" to "ようこそ", "ar" to "مرحباً"),
    "Choisis ta langue" to mapOf("en" to "Choose your language", "es" to "Elige tu idioma", "pt" to "Escolha seu idioma", "de" to "Sprache wählen", "it" to "Scegli la lingua", "ja" to "言語を選ぶ", "ar" to "اختر لغتك"),
    "Le catalogue d'extensions est déjà disponible. L'historique de lecture est activé." to mapOf(
        "en" to "The extension catalog is already available. Watch history is on.",
        "es" to "El catálogo de extensiones ya está disponible. El historial está activado.",
        "pt" to "O catálogo de extensões já está disponível. O histórico está ativado.",
        "de" to "Der Erweiterungskatalog ist schon da. Der Verlauf ist aktiv.",
        "it" to "Il catalogo estensioni è già disponibile. La cronologia è attiva.",
        "ja" to "拡張カタログは設定済みです。視聴履歴はオンです。",
        "ar" to "فهرس الإضافات جاهز. سجل المشاهدة مفعّل.",
    ),
    "Où enregistrer les vidéos ?" to mapOf("en" to "Where should videos be saved?", "es" to "¿Dónde guardar los vídeos?", "pt" to "Onde salvar os vídeos?", "de" to "Wo sollen Videos gespeichert werden?", "it" to "Dove salvare i video?", "ja" to "動画の保存先は？", "ar" to "أين تُحفظ الفيديوهات؟"),
    "Choisis un dossier, ou laisse EndlessSea utiliser Movies/EndlessSea. Tu pourras changer ça plus tard." to mapOf(
        "en" to "Pick a folder, or let EndlessSea use Movies/EndlessSea. You can change this later.",
        "es" to "Elige una carpeta, o deja que EndlessSea use Movies/EndlessSea. Podrás cambiarlo después.",
        "pt" to "Escolha uma pasta, ou deixe o EndlessSea usar Movies/EndlessSea. Dá para mudar depois.",
        "de" to "Wähle einen Ordner oder lass EndlessSea Movies/EndlessSea nutzen. Das lässt sich später ändern.",
        "it" to "Scegli una cartella, oppure lascia che EndlessSea usi Movies/EndlessSea. Potrai cambiarla dopo.",
        "ja" to "フォルダを選ぶか、Movies/EndlessSea のままにします。あとから変更できます。",
        "ar" to "اختر مجلداً، أو اترك EndlessSea يستخدم Movies/EndlessSea. يمكنك التغيير لاحقاً.",
    ),
    "Choisir un dossier" to mapOf("en" to "Choose a folder", "es" to "Elegir carpeta", "pt" to "Escolher pasta", "de" to "Ordner wählen", "it" to "Scegli cartella", "ja" to "フォルダを選ぶ", "ar" to "اختيار مجلد"),
    "Entrer" to mapOf("en" to "Enter", "es" to "Entrar", "pt" to "Entrar", "de" to "Los", "it" to "Entra", "ja" to "はじめる", "ar" to "ابدأ"),
    "Ma liste" to mapOf("en" to "My list", "es" to "Mi lista", "pt" to "Minha lista", "de" to "Meine Liste", "it" to "La mia lista", "ja" to "マイリスト", "ar" to "قائمتي"),
    "AniList" to mapOf("en" to "AniList", "es" to "AniList", "pt" to "AniList", "de" to "AniList", "it" to "AniList", "ja" to "AniList", "ar" to "AniList"),
    "Filtrer" to mapOf("en" to "Filter", "es" to "Filtrar", "pt" to "Filtrar", "de" to "Filtern", "it" to "Filtra", "ja" to "絞り込み", "ar" to "تصفية"),
    "Ajouter un dossier" to mapOf("en" to "Add a folder", "es" to "Añadir carpeta", "pt" to "Adicionar pasta", "de" to "Ordner hinzufügen", "it" to "Aggiungi cartella", "ja" to "フォルダを追加", "ar" to "إضافة مجلد"),
    "Aucun résultat" to mapOf("en" to "No results", "es" to "Sin resultados", "pt" to "Nenhum resultado", "de" to "Keine Ergebnisse", "it" to "Nessun risultato", "ja" to "結果なし", "ar" to "لا نتائج"),
    "Votre liste commence ici" to mapOf("en" to "Your list starts here", "es" to "Tu lista empieza aquí", "pt" to "Sua lista começa aqui", "de" to "Deine Liste beginnt hier", "it" to "La tua lista inizia qui", "ja" to "リストはここから", "ar" to "قائمتك تبدأ هنا"),
    "Vos vidéos, réunies par titre" to mapOf("en" to "Your videos, grouped by title", "es" to "Tus vídeos, agrupados por título", "pt" to "Seus vídeos, agrupados por título", "de" to "Deine Videos, nach Titel gruppiert", "it" to "I tuoi video, raggruppati per titolo", "ja" to "タイトルごとにまとめた動画", "ar" to "فيديوهاتك، مجمّعة حسب العنوان"),
    "Ouvrir la liste" to mapOf("en" to "Open the list", "es" to "Abrir la lista", "pt" to "Abrir a lista", "de" to "Liste öffnen", "it" to "Apri l'elenco", "ja" to "一覧を開く", "ar" to "فتح القائمة"),
    "Fermer" to mapOf("en" to "Close", "es" to "Cerrar", "pt" to "Fechar", "de" to "Schließen", "it" to "Chiudi", "ja" to "閉じる", "ar" to "إغلاق"),
    "Épisodes téléchargés" to mapOf("en" to "Downloaded episodes", "es" to "Episodios descargados", "pt" to "Episódios baixados", "de" to "Heruntergeladene Folgen", "it" to "Episodi scaricati", "ja" to "ダウンロード済みの話", "ar" to "حلقات منزّلة"),
    "Rechercher un réglage…" to mapOf("en" to "Search settings…", "es" to "Buscar un ajuste…", "pt" to "Buscar um ajuste…", "de" to "Einstellung suchen…", "it" to "Cerca un'impostazione…", "ja" to "設定を検索…", "ar" to "ابحث في الإعدادات…"),
    "Disponible hors ligne" to mapOf("en" to "Available offline", "es" to "Disponible sin conexión", "pt" to "Disponível offline", "de" to "Offline verfügbar", "it" to "Disponibile offline", "ja" to "オフラインで再生可能", "ar" to "متاح دون اتصال"),
    "Calendrier" to mapOf("en" to "Calendar", "es" to "Calendario", "pt" to "Calendário", "de" to "Kalender", "it" to "Calendario", "ja" to "カレンダー", "ar" to "التقويم"),
    "Programme" to mapOf("en" to "Schedule", "es" to "Programación", "pt" to "Programação", "de" to "Programm", "it" to "Programma", "ja" to "番組表", "ar" to "الجدول"),
    "Actualités" to mapOf("en" to "News", "es" to "Noticias", "pt" to "Notícias", "de" to "Nachrichten", "it" to "Notizie", "ja" to "ニュース", "ar" to "الأخبار"),
    "Cette semaine" to mapOf("en" to "This week", "es" to "Esta semana", "pt" to "Esta semana", "de" to "Diese Woche", "it" to "Questa settimana", "ja" to "今週", "ar" to "هذا الأسبوع"),
    "Tout" to mapOf("en" to "All", "es" to "Todo", "pt" to "Tudo", "de" to "Alle", "it" to "Tutti", "ja" to "すべて", "ar" to "الكل"),
    "Anime" to mapOf("en" to "Anime", "es" to "Anime", "pt" to "Anime", "de" to "Anime", "it" to "Anime", "ja" to "アニメ", "ar" to "أنمي"),
    "Séries" to mapOf("en" to "Series", "es" to "Series", "pt" to "Séries", "de" to "Serien", "it" to "Serie", "ja" to "シリーズ", "ar" to "مسلسلات"),
    "Films" to mapOf("en" to "Movies", "es" to "Películas", "pt" to "Filmes", "de" to "Filme", "it" to "Film", "ja" to "映画", "ar" to "أفلام"),
    "Chercher" to mapOf("en" to "Search", "es" to "Buscar", "pt" to "Buscar", "de" to "Suchen", "it" to "Cerca", "ja" to "検索", "ar" to "بحث"),
    "Lire ici" to mapOf("en" to "Read here", "es" to "Leer aquí", "pt" to "Ler aqui", "de" to "Hier lesen", "it" to "Leggi qui", "ja" to "ここで読む", "ar" to "اقرأ هنا"),
    "Lecture dans l'application" to mapOf("en" to "Playback stays in the app", "es" to "La lectura se queda en la app", "pt" to "A reprodução fica no app", "de" to "Wiedergabe in der App", "it" to "Riproduzione nell'app", "ja" to "アプリ内で再生", "ar" to "التشغيل داخل التطبيق"),
    "Dates réelles, sans compte obligatoire" to mapOf("en" to "Real dates, no account required", "es" to "Fechas reales, sin cuenta obligatoria", "pt" to "Datas reais, sem conta obrigatória", "de" to "Echte Daten, kein Konto nötig", "it" to "Date reali, nessun account obbligatorio", "ja" to "実際の日付。アカウント不要", "ar" to "تواريخ حقيقية، دون حساب إلزامي"),
    "Autour du titre" to mapOf("en" to "Around this title", "es" to "Alrededor del título", "pt" to "Em torno do título", "de" to "Rund um den Titel", "it" to "Intorno al titolo", "ja" to "作品の周辺", "ar" to "حول هذا العنوان"),
    "Opening" to mapOf("en" to "Opening", "es" to "Opening", "pt" to "Opening", "de" to "Opening", "it" to "Opening", "ja" to "オープニング", "ar" to "الافتتاحية"),
    "Ending" to mapOf("en" to "Ending", "es" to "Ending", "pt" to "Ending", "de" to "Ending", "it" to "Ending", "ja" to "エンディング", "ar" to "النهاية"),
    "Bande-annonce" to mapOf("en" to "Trailer", "es" to "Tráiler", "pt" to "Trailer", "de" to "Trailer", "it" to "Trailer", "ja" to "予告編", "ar" to "الإعلان"),
    "Lecteur intégré" to mapOf("en" to "In-app player", "es" to "Reproductor integrado", "pt" to "Player integrado", "de" to "Integrierter Player", "it" to "Lettore integrato", "ja" to "内蔵プレーヤー", "ar" to "مشغّل مدمج"),
    "Prochain épisode" to mapOf("en" to "Next episode", "es" to "Próximo episodio", "pt" to "Próximo episódio", "de" to "Nächste Folge", "it" to "Prossimo episodio", "ja" to "次の話", "ar" to "الحلقة التالية"),
    "Chargement des métadonnées…" to mapOf("en" to "Loading details…", "es" to "Cargando detalles…", "pt" to "Carregando detalhes…", "de" to "Details werden geladen…", "it" to "Caricamento dettagli…", "ja" to "情報を読み込み中…", "ar" to "جارٍ تحميل التفاصيل…"),
    "Tout télécharger" to mapOf("en" to "Download all", "es" to "Descargar todo", "pt" to "Baixar tudo", "de" to "Alles laden", "it" to "Scarica tutto", "ja" to "すべてダウンロード", "ar" to "تنزيل الكل"),
    "Choisir les serveurs" to mapOf("en" to "Choose servers", "es" to "Elegir servidores", "pt" to "Escolher servidores", "de" to "Server wählen", "it" to "Scegli i server", "ja" to "サーバーを選ぶ", "ar" to "اختيار الخوادم"),
    "Remplir l'intervalle" to mapOf("en" to "Fill the range", "es" to "Rellenar el intervalo", "pt" to "Preencher o intervalo", "de" to "Bereich füllen", "it" to "Riempi l'intervallo", "ja" to "範囲を埋める", "ar" to "ملء النطاق"),
    "Ajouter manuellement" to mapOf("en" to "Add manually", "es" to "Añadir a mano", "pt" to "Adicionar manualmente", "de" to "Manuell hinzufügen", "it" to "Aggiungi a mano", "ja" to "手動で追加", "ar" to "إضافة يدوية"),
    "Ce n'est pas le bon titre" to mapOf("en" to "This is the wrong title", "es" to "No es el título correcto", "pt" to "Não é o título certo", "de" to "Das ist der falsche Titel", "it" to "Non è il titolo giusto", "ja" to "違う作品です", "ar" to "هذا ليس العنوان الصحيح"),
    "Couleur d'accent" to mapOf("en" to "Accent color", "es" to "Color de acento", "pt" to "Cor de destaque", "de" to "Akzentfarbe", "it" to "Colore d'accento", "ja" to "アクセントカラー", "ar" to "لون التمييز"),
) + extraEnglishPhrases() + transversalEnglishPhrases()
