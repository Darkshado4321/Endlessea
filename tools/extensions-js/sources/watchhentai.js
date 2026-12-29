// @manifest {"id":"dev.endlesssea.ext.watchhentai","name":"WatchHentai","version":9,"versionName":"2.0.0","apiVersion":1,"languages":["en"],"types":["ANIME"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Hentai en VOSTEN depuis WatchHentai (18+)","en":"Hentai from WatchHentai (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/watchhentai.png","sourceUrl":"https://watchhentai.net"}

// =====================================================================
// WATCHHENTAI — https://watchhentai.net   (18+)
//
// WordPress avec le theme DooPlay. Reconnu en direct le 12/12 :
//  - listes   : /series/, /trending/, /genre/<nom>/ ; pagination /page/N/
//  - cartes   : article.item > div.poster (img) + div.data h3 a
//  - fiche    : /series/<slug>/  -> liste les episodes sous /videos/<slug>/
//  - episode  : /videos/<slug>/  -> identifiant dans la classe postid-NNNN
//  - lecteur  : POST /wp-admin/admin-ajax.php
//               action=doo_player_ajax&post=<id>&nume=<n>&type=tv
//               -> { embed_url, type }
//
// TROIS pieges, tous verifies :
//  1. Les images sont differees : `src` contient un SVG en base64 et la
//     vraie adresse est dans `data-src`. Lire `src` donnerait des
//     affiches grises.
//  2. L'API REST DooPlay (/wp-json/dooplayer/v2/) existe mais repond
//     « Player API is disabled » : il FAUT passer par admin-ajax.
//  3. L'identifiant du lecteur est celui de la page d'EPISODE (71699),
//     pas celui de la fiche de serie (71697).
//
// `embed_url` est souvent un MP4 direct (userfiles.net) malgre
// type:"iframe" — on traite les deux cas.
// =====================================================================

const BASE = "https://watchhentai.net";
const MAX_SERVERS = 4;

const CATEGORIES = [
  { key: "series", title: "Séries" },
  { key: "trending", title: "Tendances" },
  { key: "uncensored", title: "Sans censure" },
  { key: "3d", title: "3D" },
];

function pathFor(category) {
  if (category === "trending") return "/trending/";
  if (category === "uncensored") return "/genre/uncensored/";
  if (category === "3d") return "/genre/3d/";
  return "/series/";
}

/**
 * Affiche d'une carte.
 * Le theme differe le chargement : `src` porte un SVG gris en base64 et
 * la vraie adresse est dans `data-src`. On prend donc data-src d'abord,
 * et on refuse explicitement les adresses `data:`.
 */
function posterOf(el) {
  const img = el.first("img");
  if (!img) return null;
  const lazy = img.attr("data-src") || img.attr("data-lazy-src") || "";
  if (lazy && lazy.indexOf("data:") !== 0) return lazy;
  const src = img.attr("src") || "";
  return src && src.indexOf("data:") !== 0 ? src : null;
}

function cardsFrom(body) {
  const seen = new Set();
  const items = [];

  for (const card of ES.doc(body, BASE).select("article.item")) {
    const a = card.first("div.data h3 a") || card.first("a[href]");
    if (!a || !a.href) continue;
    const url = String(a.href);
    if (url.indexOf("/series/") === -1 && url.indexOf("/videos/") === -1) continue;
    if (seen.has(url)) continue;
    seen.add(url);

    const title = (a.attr("title") || a.text || "").trim();
    if (!title) continue;

    items.push({
      id: url,
      title: title,
      url: url,
      posterUrl: posterOf(card),
      type: "ANIME",
      year: ES.intOf(card.first("div.buttonyear span")?.text || "", null),
    });
  }

  return items;
}

// ---------------------------------------------------------------------
async function categories() {
  return CATEGORIES.map((c) => ({ key: c.key, title: c.title }));
}

async function getMainPage(page, category) {
  const path = pathFor(category);
  const url = BASE + path + (page > 1 ? "page/" + page + "/" : "");
  const body = await ES.http.get(url, BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const url =
    BASE + "/?s=" + encodeUrl(query) + (page > 1 ? "&paged=" + page : "");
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
  const pageUrl = String(url || "").trim();
  if (!pageUrl) return null;

  const body = await ES.http.get(pageUrl, BASE + "/");
  const d = ES.doc(body, BASE);

  const title = (d.first("h1")?.text || "").trim();

  const synopsis = (
    d.first('meta[property="og:description"]')?.attr("content") ||
    d.first("div.wp-content p, .sbox .wp-content")?.text ||
    ""
  ).trim();

  const genres = d
    .select('a[href*="/genre/"]')
    .map((e) => (e.text || "").trim())
    .filter(Boolean)
    .slice(0, 6);

  // Le site laisse parfois un retour chariot dans ses meta : sans trim,
  // l'adresse d'affiche se termine par \r et l'image ne charge pas.
  const poster = (
    d.first('meta[property="og:image"]')?.attr("content") ||
    posterOf(d.first("div.poster") || d) ||
    ""
  ).trim() || null;

  // Episodes : liens /videos/... de cette fiche. Si la page EST deja une
  // page d'episode, elle se prend elle-meme.
  const episodes = [];
  const seen = new Set();
  const epLinks = d
    .select('a[href*="/videos/"]')
    .map((a) => String(a.href || ""))
    .filter((u) => u.indexOf("/videos/") !== -1 && !u.endsWith("/videos/"));

  if (pageUrl.indexOf("/videos/") !== -1) epLinks.unshift(pageUrl);

  for (const link of epLinks) {
    if (seen.has(link)) continue;
    seen.add(link);
    const num =
      ES.intOf(ES.firstMatch(/episode-(\d+)/i, link) || "", seen.size) ||
      seen.size;
    episodes.push({
      id: link,
      number: num,
      season: 1,
      title: "Épisode " + num,
      // L'identifiant du lecteur vit sur la page d'episode : on le lira
      // au moment de la lecture plutot que d'ouvrir chaque episode ici.
      data: ES.hex.encode(JSON.stringify({ pageUrl: link })),
    });
  }

  return {
    id: pageUrl,
    url: pageUrl,
    title: title,
    synopsis: synopsis,
    posterUrl: poster,
    bannerUrl: poster,
    type: "ANIME",
    genres: genres,
    seasons:
      episodes.length > 0
        ? [
            {
              number: 1,
              name: "Épisodes",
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

  const pageUrl = info.pageUrl;
  if (!pageUrl) return [];

  let body = "";
  try {
    body = await ES.http.get(pageUrl, BASE + "/");
  } catch (e) {
    ES.log("page d'épisode illisible : " + e);
    return [];
  }

  // L'identifiant est porte par la classe du <body> : postid-NNNN.
  const postId = ES.firstMatch(/postid-(\d+)/, body);
  if (!postId) {
    ES.log("identifiant de publication introuvable sur " + pageUrl);
    return [];
  }

  const direct = [];
  const embeds = [];

  for (let nume = 1; nume <= MAX_SERVERS; nume++) {
    let root = null;
    try {
      const raw = await ES.http.postForm(
        BASE + "/wp-admin/admin-ajax.php",
        {
          action: "doo_player_ajax",
          post: postId,
          nume: String(nume),
          type: "tv",
        },
        pageUrl
      );
      root = JSON.parse(raw);
    } catch (e) {
      continue;
    }

    const embed = String((root && root.embed_url) || "").trim();
    // Un serveur absent rend une chaine vide : c'est la fin de la liste,
    // pas une erreur.
    if (!embed || embed.indexOf("http") !== 0) continue;

    // Malgre type:"iframe", l'adresse est souvent un MP4 direct.
    if (/\.(mp4|m3u8)(\?|$)/i.test(embed)) {
      direct.push({
        url: embed,
        streamType: /\.m3u8/i.test(embed) ? "HLS" : "MP4",
        quality: ES.quality(embed),
        server: ES.http.hostOf(embed) || "Direct",
        headers: { Referer: pageUrl },
        subtitles: [],
        audioLang: "VO",
      });
    } else {
      embeds.push(embed);
    }
  }

  let out = direct;
  if (embeds.length > 0) {
    const resolved = await ES.resolveAll([...new Set(embeds)], pageUrl);
    out = out.concat(resolved.map((l) => Object.assign({}, l, { audioLang: "VO" })));
  }

  if (out.length === 0) ES.log("aucun serveur exploitable pour " + pageUrl);
  return out;
}
