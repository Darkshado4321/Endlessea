// @manifest {"id":"dev.endlesssea.ext.muiflix","name":"MuiFlix","version":5,"versionName":"2.0.0","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES","ANIME"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films, séries et animes en VF et VOSTFR depuis MuiFlix","en":"Movies, series and anime in French from MuiFlix"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/muiflix.png","sourceUrl":"https://muiflix.org"}

// =====================================================================
// MUIFLIX — https://muiflix.org
//
// Reconnu en direct le 12/12 :
//  - rubriques : /movies/, /series/, /newest, /most-watched, /added
//  - cartes    : div.item > a.poster (lien .../ep-NNNN) et a.name
//  - fiche     : /film/<slug> ; les episodes sont des liens .../ep-NNNN
//  - lecteurs  : GET /ajax/episode/player?episode_id=NNNN
//                (en-tete X-Requested-With obligatoire) -> JSON
//                { status, message: [ { server_name, server_link,
//                                       version } ] }
//
// Particularite : une partie des `server_link` passe par fsprotect.link.
// Le jeton `t=` est un base64 de « url:<base64>|<hote>|<horodatage>|<signature> ».
// On decode les deux couches pour retrouver l'adresse reelle de
// l'hebergeur. Sans ca, on enverrait fsprotect.link aux extracteurs,
// qui ne sauraient pas quoi en faire.
// =====================================================================

const BASE = "https://muiflix.org";

/** Miroirs connus, au cas ou le domaine principal tombe. */
const MIRRORS = [
  "https://muiflix.org",
  "https://senpai-stream.co.im",
  "https://cinepulse.vip",
];

/**
 * Decode un lien protege par fsprotect.
 * Rend l'adresse d'origine telle quelle si elle n'est pas protegee.
 */
function deprotect(link) {
  const raw = String(link || "").trim();
  if (!raw) return null;
  if (raw.indexOf("fsprotect") === -1 && raw.indexOf("/protect/") === -1) {
    return raw;
  }

  const token = ES.firstMatch(/[?&]t=([^&]+)/, raw);
  if (!token) return raw;

  const outer = b64(token);
  if (!outer) return null;

  // « url:<base64>|<hote>|<horodatage>|<signature> »
  const i = outer.indexOf("url:");
  if (i === -1) return null;
  const payload = outer.slice(i + 4).split("|")[0];
  if (!payload) return null;

  const inner = b64(payload);
  return inner && inner.indexOf("http") === 0 ? inner : null;
}

/** Base64 tolerant : variante URL et remplissage absent. */
function b64(s) {
  try {
    let t = String(s || "").replace(/-/g, "+").replace(/_/g, "/");
    const pad = (4 - (t.length % 4)) % 4;
    t += "=".repeat(pad);
    return atob(t);
  } catch (e) {
    return null;
  }
}

function cardsFrom(body) {
  const seen = new Set();
  const items = [];

  for (const card of ES.doc(body, BASE).select("div.item")) {
    const nameLink = card.first("a.name");
    const poster = card.first("a.poster");
    const a = nameLink || poster;
    if (!a || !a.href) continue;

    // L'adresse de fiche est celle SANS /ep- : a.name la porte deja,
    // a.poster pointe directement sur un episode.
    const url = String(a.href).split("/ep-")[0];
    if (!url || url.indexOf("/film/") === -1 || seen.has(url)) continue;
    seen.add(url);

    const img = card.first("img");
    const title = (
      nameLink?.text ||
      a.attr("data-jp") ||
      img?.attr("alt") ||
      ""
    ).trim();
    if (!title) continue;

    const version = (card.first("div.version")?.text || "").trim();

    items.push({
      id: url,
      title: title,
      url: url,
      posterUrl: img?.attr("src") || null,
      type: "MOVIE",
      audioLangs: version ? [/vostfr/i.test(version) ? "VOSTFR" : "VF"] : [],
    });
  }

  return items;
}

// ---------------------------------------------------------------------
async function categories() {
  return [
    { key: "movies", title: "Films" },
    { key: "series", title: "Séries" },
    { key: "newest", title: "Nouveautés" },
    { key: "most-watched", title: "Les plus vus" },
  ];
}

async function getMainPage(page, category) {
  const path =
    category === "series"
      ? "/series/"
      : category === "newest"
        ? "/newest"
        : category === "most-watched"
          ? "/most-watched"
          : "/movies/";

  const url = BASE + path + (page > 1 ? "?page=" + page : "");
  const body = await ES.http.get(url, BASE + "/");
  const items = cardsFrom(body);

  if (category === "series") {
    for (const it of items) it.type = "SERIES";
  }

  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const url =
    BASE + "/filter?keyword=" + encodeUrl(query) + (page > 1 ? "&page=" + page : "");
  let body = "";
  try {
    body = await ES.http.get(url, BASE + "/");
  } catch (e) {
    ES.log("recherche en échec : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
async function load(url) {
  const pageUrl = String(url).split("/ep-")[0];
  const body = await ES.http.get(pageUrl, BASE + "/");
  const d = ES.doc(body, BASE);

  const title = (
    d.first("h1.title")?.text ||
    d.first("h1")?.attr("data-jp") ||
    d.first("h1")?.text ||
    ""
  ).trim();

  // Le synopsis de la page est generique (texte promotionnel du site) :
  // on ne garde que le bloc dedie, et seulement s'il dit quelque chose.
  let synopsis = (d.first(".synopsis, .description, .shortp")?.text || "").trim();
  if (synopsis.length < 20) synopsis = "";

  // Les genres sont dans un bloc « Genre: <span>...</span> ». Viser
  // simplement a[href*="/movies/"] ramassait tout le menu de navigation
  // (FILMS, 2026, Action, Adventure, ...) : il faut se limiter au bloc.
  const genreBlock = ES.firstMatch(/Genre:\s*<span>([\s\S]*?)<\/span>/, body) || "";
  const genres = ES.allMatches(/<a[^>]*>([^<]+)<\/a>/g, genreBlock)
    .map((t) => t.trim())
    .filter(Boolean)
    .slice(0, 8);

  // « Version: <span>VOSTFR</span> » donne la langue de cette fiche.
  const version = (ES.firstMatch(/Version:\s*<span>([^<]*)<\/span>/, body) || "").trim();
  const pageLang = /vostfr/i.test(version) || /-vostfr/i.test(pageUrl) ? "VOSTFR" : "VF";

  const poster =
    d.first('meta[property="og:image"]')?.attr("content") ||
    d.first("div.poster img, img.poster")?.attr("src") ||
    null;

  const isSeries = /saison|season|episode/i.test(body) && pageUrl.indexOf("/serie") !== -1;

  // Episodes : tous les liens .../ep-NNNN de CETTE fiche.
  const slug = pageUrl.split("/film/")[1] || "";
  const episodes = [];
  const seenEp = new Set();
  for (const a of d.select('a[href*="/ep-"]')) {
    const href = String(a.href || "");
    if (slug && href.indexOf("/film/" + slug + "/ep-") === -1) continue;
    const epId = ES.firstMatch(/\/ep-(\d+)/, href);
    if (!epId || seenEp.has(epId)) continue;
    seenEp.add(epId);

    const label = (a.text || "").trim();
    const num = ES.intOf(ES.firstMatch(/(\d+)/, label) || "", seenEp.size) || seenEp.size;
    episodes.push({
      id: epId,
      number: num,
      season: 1,
      title: label || "Épisode " + num,
      data: ES.hex.encode(JSON.stringify({ e: epId })),
    });
  }

  // Fiche de film : un seul lecteur, l'identifiant est dans l'adresse ou
  // dans data-id.
  if (episodes.length === 0) {
    // L'identifiant d'EPISODE n'est pas data-id (qui vaut l'identifiant du
    // film, 36326) : c'est data-ep-name sur div#watch-page, repris par la
    // variable episode_play. Se tromper ici fait demander un episode
    // inexistant, et l'API rend une liste vide sans erreur.
    const epId =
      ES.firstMatch(/\/ep-(\d+)/, String(url)) ||
      d.first("div#watch-page")?.attr("data-ep-name") ||
      ES.firstMatch(/episode_play\s*=\s*\{[^}]*id\s*:\s*"(\d+)"/, body);
    if (epId) {
      episodes.push({
        id: epId,
        number: 1,
        season: 1,
        title: "Film",
        data: ES.hex.encode(JSON.stringify({ e: epId, lang: pageLang })),
      });
    }
  }

  return {
    id: pageUrl,
    url: pageUrl,
    title: title,
    synopsis: synopsis,
    posterUrl: poster,
    bannerUrl: poster,
    type: isSeries ? "SERIES" : "MOVIE",
    genres: genres,
    seasons:
      episodes.length > 0
        ? [
            {
              number: 1,
              name: isSeries ? "Saison 1" : "Film",
              episodes: episodes.sort((a, b) => a.number - b.number),
            },
          ]
        : [],
  };
}

// ---------------------------------------------------------------------
async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);
  let info = {};
  try {
    info = JSON.parse(ES.hex.decode(req.data || "")) || {};
  } catch (e) {
    ES.log("charge utile illisible : " + e);
    return [];
  }
  if (!info.e) return [];

  let root = null;
  try {
    // L'en-tete XMLHttpRequest est obligatoire : sans lui le site rend
    // une page HTML au lieu du JSON.
    const body = await ES.http.get(
      BASE + "/ajax/episode/player?episode_id=" + info.e,
      BASE + "/",
      { "X-Requested-With": "XMLHttpRequest" }
    );
    root = JSON.parse(body);
  } catch (e) {
    ES.log("liste des serveurs illisible : " + e);
    return [];
  }

  const servers = (root && root.message) || [];
  if (!Array.isArray(servers) || servers.length === 0) {
    ES.log("aucun serveur annoncé pour l'épisode " + info.e);
    return [];
  }

  const urls = [];
  const langByUrl = new Map();
  for (const s of servers) {
    const real = deprotect(s && s.server_link);
    if (!real || real.indexOf("http") !== 0) continue;
    if (langByUrl.has(real)) continue;
    const version = String((s && s.version) || "");
    langByUrl.set(real, /vostfr/i.test(version) ? "VOSTFR" : "VF");
    urls.push(real);
  }

  if (urls.length === 0) {
    ES.log("aucun lien exploitable après déchiffrement fsprotect");
    return [];
  }

  const links = await ES.resolveAll(urls, BASE + "/");
  return links.map((l) => {
    // On retrouve la langue par l'hote d'origine quand c'est possible.
    let lang = "VF";
    for (const [u, lg] of langByUrl) {
      if (String(l.url).indexOf(ES.http.hostOf(u)) !== -1) {
        lang = lg;
        break;
      }
    }
    return Object.assign({}, l, { audioLang: lang });
  });
}
