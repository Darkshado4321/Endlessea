// @manifest {"id":"dev.endlesssea.ext.cpasmieux","name":"CpasMieux","version":17,"versionName":"2.1.0","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES","ANIME"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films, series et animes en streaming VF et VOSTFR depuis CpasMieux","en":"Movies, series and anime in French from CpasMieux"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/cpasmieux.png","sourceUrl":"https://www.cpasmieux.is"}

// =====================================================================
// CpasMieux — portage en script de CpasMieuxExtension.kt
//
// Correspondance :
//   HttpHelper      -> ES.http
//   Jsoup           -> ES.doc
//   MiniJson        -> JSON natif
//   HexCodec        -> ES.hex
//   TmdbEnricher    -> ES.tmdb.enrich
//   PlayerResolver  -> ES.resolveAll  (pont natif `extractors`)
//
// NOTE : TmdbMultiSourceResolver (source de flux de secours par id TMDB)
// n'est pas encore porte — voir README, section « reste a faire ».
// =====================================================================

const BASE = "https://www.cpasmieux.is";

const SEASON_HREF_RE = /-saison-(\d+)\.html/i;
const EPISODE_HREF_RE = /-saison-(\d+)-episode-(\d+)\.html/i;
const YEAR_RE = /\b(19\d{2}|20\d{2})\b/;

function normalizeUrl(raw) {
  const t = String(raw || "").trim();
  if (!t) return "";
  if (/^https?:\/\//i.test(t)) return t;
  if (t.startsWith("//")) return "https:" + t;
  if (t.startsWith("/")) return BASE + t;
  return BASE + "/" + t;
}


/**
 * Les liens de lecteur passent de plus en plus par `fsprotect.link`, qui
 * emballe l'adresse reelle en base64 : `?t=<b64("url:<b64(adresse)>|<b64(nom)>|<n>")>`.
 * Sans ce decodage, l'application ne voit qu'un hebergeur inconnu et doit
 * sortir le renifleur WebView — plusieurs secondes, un seul flux, aucune
 * qualite. Decode ici, elle retrouve Uqload, Vidara ou Dood directement.
 */
function unwrapFsProtect(rawUrl) {
  if (!/fsprotect|protect\/embed\.php/i.test(rawUrl)) return rawUrl;
  const m = /[?&]t=([^&#]+)/.exec(rawUrl);
  if (!m) return rawUrl;
  try {
    const outer = atob(decodeUrl(m[1]));
    if (!outer.startsWith("url:")) return rawUrl;
    const inner = atob(outer.slice(4).split("|")[0]);
    return /^https?:\/\//i.test(inner) ? inner : rawUrl;
  } catch (e) {
    return rawUrl;
  }
}

const CPASMIEUX_CATALOGS = [
    { key: "films", title: "Films — Récents" },
    { key: "series", title: "Séries TV — Récentes" },
    { key: "films-action", title: "Films — Action" },
    { key: "films-animation", title: "Films — Animation" },
    { key: "films-thriller", title: "Films — Thriller" },
    { key: "films-horreur", title: "Films — Horreur" },
    { key: "films-comedie", title: "Films — Romance" },
    { key: "films-drame", title: "Films — Drame" },
  ];

async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return CPASMIEUX_CATALOGS.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

// ATTENTION : la barre oblique finale est obligatoire sur les pages genre,
// sans elle CpasMieux renvoie une coquille vide de 890 octets.
const GENRE_PATHS = {
  "films-action": "action",
  "films-animation": "animation",
  "films-thriller": "thriller",
  "films-horreur": "horreur",
  "films-comedie": "romance",
  "films-drame": "drame",
};

async function getMainPage(page, category) {
  const p = Math.max(1, page || 1);
  let url;
  if (category === "series") {
    url = BASE + "/seriestreaming/" + p + "/";
  } else if (GENRE_PATHS[category]) {
    url = BASE + "/filmstreaming/genre/" + GENRE_PATHS[category] + "/" + p + "/";
  } else {
    url = BASE + "/filmstreaming/" + p + "/";
  }

  const body = await ES.http.get(url, BASE + "/");
  const items = parseCards(body, category === "series");
  ES.log("catalogue " + category + " : " + items.length + " fiche(s) pour " + body.length + "o");
  if (items.length === 0) {
    // Echantillon du debut de page : distingue un ecran Cloudflare, une
    // redirection de domaine et un changement de gabarit du site.
    ES.log("page inattendue : " + body.slice(0, 180).replace(/\s+/g, " "));
  }
  return { items: items, page: p, hasNextPage: items.length >= 12 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  const types = (filters && filters.types) || [];
  if (!q) {
    return await getMainPage(page, types.includes("SERIES") ? "series" : "films");
  }
  if (page > 1) return { items: [], page: page, hasNextPage: false };

  const encoded = encodeUrl(q).replace(/\+/g, "%20");
  const body = await ES.http.get(BASE + "/search/" + encoded, BASE + "/");
  let items = parseCards(body, false);
  if (types.length > 0) items = items.filter((i) => types.includes(i.type));
  return { items: items, page: 1, hasNextPage: false };
}

function parseCards(body, defaultSeries) {
  const seen = new Set();
  const out = [];
  const d = ES.doc(body, BASE);

  for (const card of d.select("div.movie-item2")) {
    const linkEl = card.first("a.mi2-in-link[href]") || card.first("a[href]");
    if (!linkEl) continue;

    const href = normalizeUrl(linkEl.attr("href"));
    if (!href || seen.has(href)) continue;
    seen.add(href);

    const title = ((card.first(".mi2-title")?.text) || card.first("img")?.attr("alt") || "").trim();
    if (!title) continue;

    const posterRaw = normalizeUrl(card.first("img")?.attr("src") || "");
    const poster = posterRaw.startsWith("http") ? posterRaw : null;

    const isSeries =
      defaultSeries ||
      /-saison-/i.test(poster || "") ||
      /-saison-/i.test(href);

    out.push({
      id: href,
      title: title,
      url: href,
      posterUrl: poster,
      type: isSeries ? "SERIES" : "MOVIE",
    });
  }
  return out;
}

// ---------------------------------------------------------------------
// Fiche
// ---------------------------------------------------------------------
async function load(url) {
  const cleanUrl = normalizeUrl(url);
  const body = await ES.http.get(cleanUrl, BASE + "/");
  const d = ES.doc(body, BASE);

  const rawH1 = (d.first("h1")?.text || "").trim();
  const title =
    rawH1
      .replace(/\s+en\s+streaming.*$/i, "")
      .replace(/\s+saison\s+\d+.*$/i, "")
      .trim() || "Titre inconnu";

  const posterRaw = normalizeUrl(
    d.first(".full-poster img")?.attr("src") || d.first(".mi2-img img")?.attr("src") || ""
  );
  const poster = posterRaw.startsWith("http") ? posterRaw : null;

  let plot = null;
  for (const p of d.select(".kino-desc .full-right p, .kino-desc p")) {
    const t = (p.text || "").trim();
    if (t.length > 25 && !/^regarder /i.test(t)) {
      plot = t;
      break;
    }
  }

  // CORRECTIF par rapport a la version compilee : celle-ci selectionnait
  // `a[href*=/genre/]` sur la page ENTIERE, donc les 14 entrees du menu de
  // navigation, identiques sur toutes les fiches. Verifie en direct le
  // 2025-10-04 : les fiches du site n'affichent plus aucun genre propre.
  // On se limite donc aux blocs ou un genre de film pourrait figurer, et on
  // laisse TMDB fournir les genres quand ils en sont absents. Surtout, pas
  // de repli sur la page entiere : mieux vaut aucun genre que quatorze faux.
  const genres = [
    ...new Set(
      [
        ...d.select(".kino-desc a[href*=/genre/]"),
        ...d.select("li.details-f a[href*=/genre/]"),
      ]
        .map((a) => (a.text || "").trim())
        .filter(Boolean)
    ),
  ];

  const pageActors = [];
  const seenActors = new Set();
  for (const a of d.select("a[href*=/actors/]")) {
    const n = (a.text || "").trim();
    if (n && !seenActors.has(n)) {
      seenActors.add(n);
      pageActors.push({ name: n, role: "Acteur", imageUrl: null });
    }
  }

  const year = ES.intOf(ES.firstMatch(YEAR_RE, d.text(".kino-desc")), null);

  const pagePrefix = cleanUrl
    .split(".html")[0]
    .split("/")
    .pop()
    .replace(/-saison-\d+.*$/i, "");

  // Liens de saison (hors liens d'episode) appartenant a cette fiche
  const seasonLinks = [];
  const seenSeason = new Set();
  for (const a of d.select("a[href]")) {
    const h = normalizeUrl(a.attr("href"));
    const m = SEASON_HREF_RE.exec(h);
    if (!m) continue;
    if (EPISODE_HREF_RE.test(h)) continue;
    if (pagePrefix && h.toLowerCase().indexOf(pagePrefix.toLowerCase()) < 0) continue;
    const num = ES.intOf(m[1], 1);
    if (seenSeason.has(num)) continue;
    seenSeason.add(num);
    seasonLinks.push({ num: num, url: h });
  }
  seasonLinks.sort((a, b) => a.num - b.num);

  const directEpLinks = [];
  const seenEpHref = new Set();
  for (const a of d.select("a[href]")) {
    const h = normalizeUrl(a.attr("href"));
    if (!EPISODE_HREF_RE.test(h)) continue;
    if (pagePrefix && h.toLowerCase().indexOf(pagePrefix.toLowerCase()) < 0) continue;
    if (seenEpHref.has(h)) continue;
    seenEpHref.add(h);
    directEpLinks.push(h);
  }

  const dataUrls = [
    ...new Set(
      d
        .select("[data-url]")
        .map((e) => (e.attr("data-url") || "").trim())
        .filter((u) => u.startsWith("http"))
        .map(unwrapFsProtect)
    ),
  ];

  const isSeries =
    (seasonLinks.length > 0 || directEpLinks.length > 0) &&
    (dataUrls.length === 0 || /-saison-/i.test(cleanUrl));

  const enriched = await ES.tmdb.enrich(title, isSeries, year);
  const tmdbId = enriched ? enriched.tmdbId : null;

  let seasons;
  if (!isSeries) {
    seasons = [
      {
        number: 1,
        name: "Film",
        episodes: ["VF", "VOSTFR"].map((langTag, idx) => ({
          id: "cpm_movie_" + langTag.toLowerCase(),
          number: idx + 1,
          title: title + " [" + langTag + "]",
          thumbnailUrl: (enriched && enriched.bannerUrl) || poster,
          data: ES.hex.encode(
            JSON.stringify({
              pageUrl: cleanUrl,
              lang: langTag,
              season: 1,
              ep: 1,
              tmdbId: tmdbId,
              isSeries: false,
              urls: dataUrls,
            })
          ),
        })),
      },
    ];
  } else {
    const targets = seasonLinks.length > 0 ? seasonLinks : [{ num: 1, url: cleanUrl }];

    const built = await Promise.all(
      targets.map(async (t) => {
        let sBody = body;
        if (t.url !== cleanUrl) {
          try {
            sBody = await ES.http.get(t.url, cleanUrl);
          } catch (e) {
            sBody = body;
          }
        }
        const sDoc = ES.doc(sBody, BASE);

        const epMap = new Map();
        for (const a of sDoc.select("a[href]")) {
          const h = normalizeUrl(a.attr("href"));
          const m = EPISODE_HREF_RE.exec(h);
          if (!m) continue;
          const eNum = ES.intOf(m[2], 1);
          if (!epMap.has(eNum)) epMap.set(eNum, h);
        }

        const episodes = [];
        for (const eNum of [...epMap.keys()].sort((a, b) => a - b)) {
          const epHref = epMap.get(eNum);
          for (const langTag of ["VF", "VOSTFR"]) {
            episodes.push({
              id: "cpm_s" + t.num + "_e" + eNum + "_" + langTag.toLowerCase(),
              number: eNum,
              season: t.num,
              title: "Épisode " + eNum + " [" + langTag + "]",
              thumbnailUrl: (enriched && enriched.posterUrl) || poster,
              data: ES.hex.encode(
                JSON.stringify({
                  pageUrl: epHref,
                  lang: langTag,
                  season: t.num,
                  ep: eNum,
                  tmdbId: tmdbId,
                  isSeries: true,
                })
              ),
            });
          }
        }
        return { number: t.num, name: "Saison " + t.num, episodes: episodes };
      })
    );

    // Les saisons sont renumerotees de 1..N, comme dans la version Kotlin.
    seasons = built
      .filter((s) => s.episodes.length > 0)
      .sort((a, b) => a.number - b.number)
      .map((s, idx) => ({
        number: idx + 1,
        name: s.name,
        episodes: s.episodes.map((ep) => ({ ...ep, season: idx + 1 })),
      }));
  }

  const characters =
    enriched && enriched.actors.length > 0 ? enriched.actors : pageActors;

  return {
    id: cleanUrl,
    url: cleanUrl,
    title: title,
    synopsis: plot || (enriched && enriched.plot) || null,
    posterUrl: poster || (enriched && enriched.posterUrl) || null,
    bannerUrl: (enriched && enriched.bannerUrl) || poster,
    type: isSeries ? "SERIES" : "MOVIE",
    year: year || (enriched && enriched.year) || null,
    status: isSeries ? "ONGOING" : "COMPLETED",
    genres: genres.length > 0 ? genres : (enriched && enriched.genres) || [],
    seasons: seasons,
    characters: characters,
    trailerUrl: enriched && enriched.trailerUrl,
    rating: enriched && enriched.score,
    ratingCount: enriched && enriched.popularity,
  };
}

// ---------------------------------------------------------------------
// Liens de lecture
// ---------------------------------------------------------------------
async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);

  let obj;
  try {
    obj = JSON.parse(ES.hex.decode(req.data || ""));
  } catch (e) {
    ES.log("charge utile d'episode illisible");
    return [];
  }

  const pageUrl = obj.pageUrl;
  if (!pageUrl) return [];

  const langTag = obj.lang || "VF";
  const audioLang = /vostfr/i.test(langTag) ? "VOSTFR" : "VF";

  // Les URL d'hebergeur sont soit deja connues (film), soit a relire
  // sur la page de l'episode.
  let urlsToResolve = obj.urls || [];
  if (urlsToResolve.length === 0) {
    try {
      const body = await ES.http.get(pageUrl, BASE + "/");
      urlsToResolve = [
        ...new Set(
          ES.doc(body, BASE)
            .select("[data-url]")
            .map((e) => (e.attr("data-url") || "").trim())
            .filter((u) => u.startsWith("http"))
        .map(unwrapFsProtect)
        ),
      ];
    } catch (e) {
      ES.log("page d'episode injoignable : " + pageUrl);
      return [];
    }
  }

  const links = await ES.resolveAll(urlsToResolve, pageUrl);

  // On marque la langue demandee sur chaque lien resolu.
  return links.map((l) => ({ ...l, audioLang: l.audioLang || audioLang }));
}


async function settings() {
  return [
    {
      key: "hidden_catalogs", title: "Catalogues masqués",
      summary: "Choisir les rubriques à ne pas afficher",
      type: "MULTI_LIST", defaultValue: "",
      options: CPASMIEUX_CATALOGS.map((catalog) => catalog.title), category: "Catalogues",
    }
  ];
}
