// @manifest {"id":"dev.endlesssea.ext.coflix","name":"Coflix","version":17,"versionName":"2.1.0","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES","ANIME"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films, series et animes en VF et VOSTFR depuis Coflix, en lecture directe MP4","en":"Movies, series and anime in French from Coflix, direct MP4 playback"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/coflix.png","sourceUrl":"https://coflix.cards"}

// =====================================================================
// Coflix — portage en script de CoflixExtension.kt
//
// Pourquoi cette source en pilote : ses liens de lecture sont des MP4
// DIRECTS construits par l'extension elle-meme. Elle ne depend donc
// PAS du pont `extractors`, ce qui permet de valider le moteur de
// script sans dependre d'une extension compilee tierce.
//
// Correspondance avec la version Kotlin :
//   SiteMirrors.resolve  -> ES.mirrors.resolve
//   HttpHelper.get/postJson -> ES.http.get / ES.http.postJson
//   Jsoup.parse + select -> ES.doc(...).select(...)
//   MiniJson             -> JSON natif
//   HexCodec             -> ES.hex
// =====================================================================

const MIRRORS = [
  "https://coflix.cards",
  "https://coflix.pro",
  "https://coflix.bio",
  "https://coflix.cx",
];

let baseUrl = MIRRORS[0];

async function ensureBase() {
  baseUrl = await ES.mirrors.resolve("coflix", MIRRORS, "m-card");
  return baseUrl;
}

function hostOf() {
  return baseUrl.replace(/^https?:\/\//, "").replace(/\/+$/, "");
}

const YEAR_RE = /\b(19\d{2}|20\d{2})\b/;
const VIDEO_SRC_RE = /<video[^>]+src="([^"]+)"/;
const SEASON_LINK_RE = /\/saison\/(\d+)(?:["/])/;

// ---------------------------------------------------------------------
// Catalogue
// ---------------------------------------------------------------------
const COFLIX_CATALOGS = [
    { key: "films", title: "Films" },
    { key: "series", title: "Séries" },
    { key: "animes", title: "Animes" },
    { key: "films-action", title: "Films — Action" },
    { key: "films-comedie", title: "Films — Comédie" },
    { key: "films-horreur", title: "Films — Horreur" },
    { key: "films-francais", title: "Films français" },
    { key: "series-action", title: "Séries — Action" },
  ];

async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return COFLIX_CATALOGS.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

const CATEGORY_PATHS = {
  films: "/films",
  main: "/films",
  "": "/films",
  series: "/series",
  animes: "/films/anime",
  "films-action": "/films/action",
  "films-comedie": "/films/comique",
  "films-horreur": "/films/horreur",
  "films-francais": "/films/francais",
  "series-action": "/series/action",
};

async function getMainPage(page, category) {
  await ensureBase();
  // Le site rend tout le catalogue d'une section en une seule page
  // (300+ cartes) : il n'y a plus de pagination serveur.
  if (page > 1) return { items: [], page: page, hasNextPage: false };

  const path = CATEGORY_PATHS[category] || "/films";
  // getOrChallenge, pas get : coflix est derriere Cloudflare et un 403
  // rendu en silence donnait un catalogue vide sans le moindre message.
  const body = await ES.http.getOrChallenge(baseUrl + path, baseUrl + "/");
  return { items: parseCards(body), page: 1, hasNextPage: false };
}

function parseCards(body) {
  const seen = new Set();
  const out = [];
  const d = ES.doc(body, baseUrl);

  for (const card of d.select("a.m-card, a[class*=m-card]")) {
    const href = (card.attr("href") || "").trim().split("?")[0];
    if (!href) continue;

    const isSeries = href.indexOf("/series/") >= 0;
    if (!isSeries && href.indexOf("/films/") < 0) continue;

    const full = href.startsWith("http") ? href : baseUrl + href;
    if (seen.has(full)) continue;
    seen.add(full);

    // La 1re <span> du bloc texte porte le titre propre ; l'attribut
    // alt vaut « <titre> Streaming VF », on le nettoie en secours.
    let title = (card.first(".m-card__media span")?.text || "").trim();
    if (!title) {
      const img = card.first("img");
      title = (img?.attr("alt") || "")
        .replace(/\s+streaming\s+(vf|vostfr|gratuit).*$/i, "")
        .trim();
    }
    if (!title) continue;

    const img = card.first("img");
    const posterRaw = (img?.attr("src") || "").trim();
    const poster = posterRaw.startsWith("http") ? posterRaw : null;

    const meta = (card.attr("data-meta") || "").trim();
    const year = ES.intOf(ES.firstMatch(YEAR_RE, meta), null);

    const noteRaw = (card.first(".m-card__media b")?.text || "").trim().replace(",", ".");
    const note = parseFloat(noteRaw);

    out.push({
      id: full,
      title: title,
      url: full,
      posterUrl: poster,
      type: isSeries ? "SERIES" : "MOVIE",
      year: year,
      rating: Number.isFinite(note) && note > 0 ? note : null,
    });
  }
  return out;
}

// ---------------------------------------------------------------------
// Recherche — POST JSON sur /search-route
// ---------------------------------------------------------------------
async function search(query, page, filters) {
  await ensureBase();
  const q = String(query || "").trim();
  if (!q) return await getMainPage(page, "films");
  if (page > 1) return { items: [], page: page, hasNextPage: false };

  let body = "";
  try {
    body = await ES.http.postJson(
      baseUrl + "/search-route",
      { host: hostOf(), locale: "fr", searchTerm: q },
      baseUrl + "/",
      { Origin: baseUrl }
    );
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("recherche coflix en echec : " + e);
    return { items: [], page: 1, hasNextPage: false };
  }

  let root;
  try {
    root = JSON.parse(body);
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("reponse de recherche illisible");
    return { items: [], page: 1, hasNextPage: false };
  }

  const items = [];
  for (const m of root.data || []) {
    const slug = String(m.slug || "").trim();
    const title = String(m.title || "").trim();
    if (!slug || !title) continue;

    const isSeries = String(m.type || "").toLowerCase() === "serie";
    const url = baseUrl + "/" + (isSeries ? "series" : "films") + "/" + slug;
    const posterPath = String(m.poster_path || "").trim();
    const poster = posterPath.startsWith("/")
      ? "https://image.tmdb.org/t/p/w342" + posterPath
      : null;
    const year = ES.intOf(String(m.release_date || "").substring(0, 4), null);
    const note = typeof m.vote_average === "number" ? m.vote_average : null;
    const tmdb = typeof m.tmdb_id === "number" ? m.tmdb_id : null;

    items.push({
      id: url,
      title: title,
      url: tmdb != null ? url + "#tmdb=" + tmdb : url,
      posterUrl: poster,
      type: isSeries ? "SERIES" : "MOVIE",
      year: year,
      rating: note && note > 0 ? note : null,
    });
  }

  const wanted = (filters && filters.types) || [];
  const filtered = wanted.length === 0 ? items : items.filter((i) => wanted.includes(i.type));
  return { items: filtered, page: 1, hasNextPage: false };
}

// ---------------------------------------------------------------------
// Fiche
// ---------------------------------------------------------------------

/** « 1 h 59 min » / « 0h 59m 03s » -> secondes. */
function parseDurationSeconds(text) {
  const s = String(text || "");
  let m = /(\d+)h\s*(\d+)m(?:\s*(\d+)s)?/.exec(s);
  if (m) {
    const total = (+m[1] || 0) * 3600 + (+m[2] || 0) * 60 + (+m[3] || 0);
    if (total > 0) return total;
  }
  m = /(?:(\d+)\s*h)?\s*(\d+)\s*min(?:\s*(\d+)\s*s)?/i.exec(s);
  if (m) {
    const total = (+m[1] || 0) * 3600 + (+m[2] || 0) * 60 + (+m[3] || 0);
    if (total > 0) return total;
  }
  return 0;
}

function paneText(d, pane) {
  return (d.first("[data-m-pane=" + pane + "]")?.text || "").trim();
}

async function load(url) {
  await ensureBase();

  let cleanUrl = String(url || "").split("#")[0];
  if (!cleanUrl.startsWith("http")) {
    cleanUrl = baseUrl + "/" + cleanUrl.replace(/^\/+/, "");
  }
  const isSeries = cleanUrl.indexOf("/series/") >= 0;
  const slug = cleanUrl.replace(/\/+$/, "").split("/").pop();

  const body = await ES.http.getOrChallenge(cleanUrl, baseUrl + "/");
  const d = ES.doc(body, baseUrl);

  let title = (d.first("h1")?.text || "").trim();
  if (!title) {
    title = slug.replace(/-/g, " ");
    title = title.charAt(0).toUpperCase() + title.slice(1);
  }

  const detailsText = paneText(d, "details");
  const aboutText = paneText(d, "about").replace(/^Intrigue/, "").trim();
  const synopsis = aboutText || d.attr("meta[name=description]", "content").trim() || null;

  const year = ES.intOf(ES.firstMatch(YEAR_RE, detailsText), null);
  const durationSec = parseDurationSeconds(detailsText);

  const genres = splitList(
    ES.firstMatch(/Genre\s+([^\n]{3,120}?)\s+(?:Sortie|Durée|Pays)/, detailsText)
  );
  const studios = splitList(
    ES.firstMatch(/Studio\s+([^\n]{3,160}?)\s+(?:Où regarder|Langue|$)/, detailsText)
  );

  const posterRaw = d.attr("meta[property=og:image]", "content").trim();
  const poster = posterRaw.startsWith("http") ? posterRaw : null;

  const characters = [];
  const seenNames = new Set();
  for (const el of d.select("[data-m-pane=cast] li, [data-m-pane=cast] a")) {
    const name = ((el.first("span, b, strong")?.text || el.text) || "").trim();
    if (!name || name.length < 2) continue;
    if (name.toLowerCase() === "la distribution") continue;
    if (seenNames.has(name)) continue;
    seenNames.add(name);
    const photo = el.first("img")?.attr("src") || "";
    characters.push({
      name: name,
      role: "Acteur",
      imageUrl: photo.startsWith("http") ? photo : null,
    });
    if (characters.length >= 30) break;
  }

  let seasons;
  if (!isSeries) {
    // --- Film : un seul « episode », le MP4 est deja dans la page ---
    const directSrc = (ES.firstMatch(VIDEO_SRC_RE, body) || "").replace(/&amp;/g, "&");
    const payload = {
      slug: slug,
      s: 0,
      e: 0,
      d: durationSec,
      url: directSrc,
      page: cleanUrl,
      title: title,
    };
    seasons = [
      {
        number: 1,
        name: "Film",
        episodes: [
          {
            id: cleanUrl,
            number: 1,
            title: title,
            durationMs: durationSec > 0 ? durationSec * 1000 : null,
            data: ES.hex.encode(JSON.stringify(payload)),
          },
        ],
      },
    ];
  } else {
    // --- Serie : une page par saison, listant ses episodes ---
    let seasonNums = [
      ...new Set(
        d
          .select("a[href*=/saison/]")
          .map((a) => ES.intOf(ES.firstMatch(SEASON_LINK_RE, a.attr("href") + '"'), null))
          .filter((n) => n != null)
      ),
    ].sort((a, b) => a - b);
    if (seasonNums.length === 0) seasonNums = [1];

    // Les saisons sont chargees en parallele, comme dans la version Kotlin.
    const fetched = await Promise.all(
      seasonNums.map(async (sNum) => {
        try {
          const sBody = await ES.http.getOrChallenge(cleanUrl + "/saison/" + sNum, cleanUrl);
          return { sNum: sNum, body: sBody };
        } catch (e) {
          // Ne jamais avaler une demande de verification : c'est elle
          // qui declenche le WebView. L'avaler rend un ecran vide.
          if (ES.http.isChallenge(e)) throw e;
          return { sNum: sNum, body: "" };
        }
      })
    );

    seasons = [];
    for (const { sNum, body: sBody } of fetched) {
      if (!sBody) continue;
      const epNums = [
        ...new Set(
          ES.allMatches(new RegExp("/saison/" + sNum + "/episode/(\\d+)", "g"), sBody).map((n) =>
            parseInt(n, 10)
          )
        ),
      ].sort((a, b) => a - b);
      if (epNums.length === 0) continue;

      seasons.push({
        number: sNum,
        name: "Saison " + sNum,
        episodes: epNums.map((epNum) => {
          const pageUrl = cleanUrl + "/saison/" + sNum + "/episode/" + epNum;
          const payload = {
            slug: slug,
            s: sNum,
            e: epNum,
            d: 0,
            url: "",
            page: pageUrl,
            title: title,
          };
          return {
            id: pageUrl,
            number: epNum,
            season: sNum,
            title: "Épisode " + epNum,
            data: ES.hex.encode(JSON.stringify(payload)),
          };
        }),
      });
    }
    seasons.sort((a, b) => a.number - b.number);
  }

  return {
    id: cleanUrl,
    url: cleanUrl,
    title: title,
    synopsis: synopsis,
    posterUrl: poster,
    bannerUrl: poster,
    type: isSeries ? "SERIES" : "MOVIE",
    year: year,
    status: isSeries ? "ONGOING" : "COMPLETED",
    genres: genres,
    studios: studios,
    durationMin: durationSec > 0 ? Math.floor(durationSec / 60) : null,
    seasons: seasons,
    characters: characters,
  };
}

function splitList(raw) {
  if (!raw) return [];
  return String(raw)
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
}

// ---------------------------------------------------------------------
// Liens de lecture — MP4 direct, pas d'hebergeur tiers
// ---------------------------------------------------------------------
async function loadLinks(payloadJson) {
  await ensureBase();

  const req = JSON.parse(payloadJson);
  let obj;
  try {
    obj = JSON.parse(ES.hex.decode(req.data || ""));
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("charge utile d'episode illisible");
    return [];
  }

  const slug = obj.slug;
  if (!slug) return [];

  const season = obj.s || 0;
  const episode = obj.e || 0;
  const pageUrl = obj.page || "";
  const title = obj.title || slug;
  let duration = obj.d || 0;
  let directUrl = obj.url || "";

  // Pas de MP4 connu (cas des episodes) : on lit la page pour recuperer
  // la balise <video> ou, a defaut, la duree affichee par le lecteur.
  if (!directUrl && pageUrl) {
    let body = "";
    try {
      body = await ES.http.getOrChallenge(pageUrl, baseUrl + "/");
    } catch (e) {
      // Ne jamais avaler une demande de verification : c'est elle
      // qui declenche le WebView. L'avaler rend un ecran vide.
      if (ES.http.isChallenge(e)) throw e;
      ES.log("page d'episode injoignable : " + pageUrl);
    }
    const found = ES.firstMatch(VIDEO_SRC_RE, body);
    if (found) directUrl = found.replace(/&amp;/g, "&");

    if (duration <= 0 && body) {
      const runtime =
        ES.firstMatch(/runtime&quot;:\[0,&quot;([^&]+)&quot;]/, body) ||
        ES.firstMatch(/"runtime":\[0,"([^"]+)"]/, body) ||
        ES.firstMatch(/Durée\s+([0-9hmins \u00a0]{4,20})/, ES.doc(body, baseUrl).text(""));
      duration = runtime ? parseDurationSeconds(runtime) : 0;
    }
  }

  const headers = {
    Referer: pageUrl || baseUrl + "/",
    Origin: baseUrl,
    "User-Agent": ES.UA,
  };

  const out = [];

  if (directUrl.startsWith("http")) {
    out.push({
      url: directUrl,
      streamType: "DIRECT_FILE",
      quality: directUrl.indexOf("q=720") >= 0 ? "Q720" : "Q1080",
      server: "Coflix Direct (MP4)",
      headers: headers,
      audioLang: "VF",
    });
  }

  // URL VOD : /vod-movie/v1/<slug>.mp4?d=<duree>&q=<res>
  // (+ &s=&e= pour une serie). Le parametre `d` est obligatoire.
  if (duration > 0) {
    const encTitle = encodeUrl(String(title).replace(/ /g, "-"));
    const epPart = season > 0 ? "&s=" + season + "&e=" + episode : "";
    for (const [q, qual] of [[1080, "Q1080"], [720, "Q720"]]) {
      const built =
        baseUrl + "/vod-movie/v1/" + slug + ".mp4?d=" + duration + "&q=" + q + epPart + "&title=" + encTitle;
      if (!out.some((l) => l.url === built)) {
        out.push({
          url: built,
          streamType: "DIRECT_FILE",
          quality: qual,
          server: "Coflix VOD (" + q + "p)",
          headers: headers,
          audioLang: "VF",
        });
      }
    }
  }

  return out;
}


async function settings() {
  return [
    {
      key: "hidden_catalogs", title: "Catalogues masqués",
      summary: "Choisir les rubriques à ne pas afficher",
      type: "MULTI_LIST", defaultValue: "",
      options: COFLIX_CATALOGS.map((catalog) => catalog.title), category: "Catalogues",
    }
  ];
}
