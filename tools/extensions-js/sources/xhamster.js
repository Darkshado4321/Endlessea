// @manifest {"id":"dev.endlesssea.ext.xhamster","name":"xHamster","version":7,"versionName":"2.1.0","apiVersion":1,"languages":["en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos pour adultes depuis xHamster (18+)","en":"Adult videos from xHamster (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/xhamster.png","sourceUrl":"https://xhamster.com"}

// =====================================================================
// XHAMSTER — https://xhamster.com   (18+)
//
// Reconnu en direct le 12/12 :
//  - listes   : /newest, /best, /categories/<nom> ; pagination /N
//  - cartes   : liens /videos/<slug>-<id>
//  - lecture  : la page porte un manifeste HLS complet dans une balise
//               <link rel="preload" href="...m3u8">. Verifie : il rend
//               bien un multi-debit 1080p / 720p / 480p / 240p / 144p.
//
// Pourquoi le manifeste et pas `window.initials.sources` : les adresses
// de `sources.standard.h264` sont des jetons chiffres qui demandent la
// logique du lecteur maison. Le manifeste HLS, lui, est deja signe et
// pret a jouer, et il porte toutes les qualites d'un coup. Moins de
// code, et surtout moins de choses qui cassent quand le site change son
// chiffrement.
// =====================================================================

const BASE = "https://xhamster.com";

const CATEGORIES = [
  { key: "newest", title: "Les plus récentes", path: "/newest" },
  { key: "best", title: "Les meilleures", path: "/best" },
  { key: "trending", title: "Tendances", path: "/trending" },
  { key: "amateur", title: "Amateur", path: "/categories/amateur" },
  { key: "couples", title: "Couples", path: "/categories/couples" },
  { key: "mature", title: "Mature", path: "/categories/mature" },
];

function pathFor(category, page) {
  const selected = CATEGORIES.find((item) => item.key === category) || CATEGORIES[0];
  return page > 1 ? selected.path + "/" + page : selected.path;
}

/**
 * Les cartes n'ont pas de classe stable sur ce site : on collecte les
 * liens /videos/ et on prend le titre porte par l'attribut title ou par
 * l'image. C'est volontairement tolerant — la mise en page change
 * souvent, la forme des adresses non.
 */
/**
 * Le pont HTML ne decode pas les entites : sans ca on affiche
 * « Old &amp; Young » au lieu de « Old & Young ».
 */
function deEntity(raw) {
  return String(raw || "")
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#0?39;|&apos;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&nbsp;/g, " ")
    .trim();
}

/** Affiche d'une carte, en ecartant les substituts `data:`. */
function pickImage(img) {
  if (!img) return null;
  for (const attr of ["src", "data-src", "data-lazy-src", "data-original"]) {
    let v = (img.attr(attr) || "").trim();
    if (v.indexOf("//") === 0) v = "https:" + v;
    if (v && v.indexOf("data:") !== 0 && v.indexOf("http") === 0) return v;
  }
  return null;
}

/**
 * Le site alterne entre xhamster.com, www.xhamster.com et des hôtes
 * régionaux. L'identité du média reste son chemin /videos/... : on le
 * canonise sur BASE pour éviter les doublons et accepter les cartes
 * servies depuis un autre hôte officiel.
 */
function canonicalVideoUrl(raw) {
  const value = String(raw || "").split("?")[0].split("#")[0];
  const match = /^(?:https?:\/\/(?:[a-z0-9-]+\.)?xhamster\.com)?(\/videos\/[^/]+)\/?$/i.exec(value);
  return match ? BASE + match[1] : "";
}

function cardsFrom(body) {
  const seen = new Set();
  const items = [];

  for (const a of ES.doc(body, BASE).select('a[href*="/videos/"]')) {
    const url = canonicalVideoUrl(a.href || a.attr("href"));
    // Le chemin doit COMMENCER par /videos/ : « /creators/videos/naoc »
    // contient aussi « /videos/ » mais c'est une page d'auteur, pas une
    // vidéo. canonicalVideoUrl applique ce filtre et stabilise l'identité.
    if (!url) continue;
    if (seen.has(url)) continue;

    const img = a.first("img");
    const title = (
      a.attr("title") ||
      img?.attr("alt") ||
      a.text ||
      ""
    ).trim();
    if (!title || title.length < 3) continue;

    seen.add(url);
    items.push({
      id: url,
      title: title,
      url: url,
      posterUrl: pickImage(img),
      type: "MOVIE",
    });
  }

  return items;
}

// ---------------------------------------------------------------------
async function categories() {
  return CATEGORIES.map((c) => ({ key: c.key, title: c.title }));
}

async function getMainPage(page, category) {
  const body = await ES.http.getOrChallenge(BASE + pathFor(category, page), BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = encodeUrl(String(query || "").trim());
  if (!q) return { items: [], page: page, hasNextPage: false };

  const url = BASE + "/search/" + q + (page > 1 ? "?page=" + page : "");
  let body = "";
  try {
    body = await ES.http.getOrChallenge(url, BASE + "/");
  } catch (e) {
    if (ES.http.isChallenge(e)) throw e;
    ES.log("recherche en échec : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  // Sans resultat, le site rend 200 et sert malgre tout une grille de
  // videos generiques : aucun message, aucun code d'erreur. Le seul
  // signal fiable est le compteur embarque, qui vaut EXACTEMENT 100
  // dans ce cas.
  //
  // Verifie sur trois termes absurdes (zzzznopequery, qwxzvbnmlkjh,
  // obscureterm12345) -> 100 a chaque fois ; et sur des termes rares
  // mais reels (bretagne 205, accordion 204, clown 768) -> jamais 100.
  const total = ES.intOf(ES.firstMatch(/"total"\s*:\s*(\d+)/, body) || "", -1);
  if (total === 100) {
    ES.log("aucun résultat pour « " + query + " » (grille générique)");
    return { items: [], page: page, hasNextPage: false };
  }

  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
async function load(url) {
  const pageUrl = String(url || "").split("?")[0];
  if (!pageUrl) return null;

  const body = await ES.http.getOrChallenge(pageUrl, BASE + "/");
  const d = ES.doc(body, BASE);

  const title = deEntity(
    d.first('meta[property="og:title"]')?.attr("content") ||
      d.first("h1")?.text ||
      ""
  );

  const poster = (
    d.first('meta[property="og:image"]')?.attr("content") || ""
  ).trim() || null;

  const genres = d
    .select('a[href*="/categories/"], a[href*="/tags/"]')
    .map((e) => deEntity(e.text))
    .filter((t) => t && t.length < 24)
    .slice(0, 6);

  return {
    id: pageUrl,
    url: pageUrl,
    title: title,
    synopsis: (
      d.first('meta[property="og:description"]')?.attr("content") || ""
    ).trim(),
    posterUrl: poster,
    bannerUrl: poster,
    type: "MOVIE",
    genres: genres,
    seasons: [
      {
        number: 1,
        name: "Vidéo",
        episodes: [
          {
            id: pageUrl,
            number: 1,
            season: 1,
            title: "Vidéo",
            data: ES.hex.encode(JSON.stringify({ pageUrl: pageUrl })),
          },
        ],
      },
    ],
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
    body = await ES.http.getOrChallenge(pageUrl, BASE + "/");
  } catch (e) {
    if (ES.http.isChallenge(e)) throw e;
    ES.log("page vidéo illisible : " + e);
    return [];
  }

  // Le manifeste multi-debit, tel que le site le precharge.
  const unescapedBody = body.replace(/\\u002F/gi, "/").replace(/\\\//g, "/");
  const master = ES.firstMatch(/(https:\/\/[^"'\s]+\.m3u8(?:\?[^"'\s<]+)?)/, unescapedBody);
  if (master) {
    return [
      {
        url: deEntity(master),
        streamType: "HLS",
        quality: "UNKNOWN",
        server: "xHamster",
        headers: { Referer: pageUrl, Origin: BASE },
        subtitles: [],
        audioLang: "VO",
      },
    ];
  }

  // Repli : un MP4 complet en clair dans la page.
  const mp4 = ES.firstMatch(
    /(https:\/\/[a-z0-9.-]*xhcdn\.com\/[^"'\s]+\.mp4)/,
    unescapedBody
  );
  if (mp4) {
    return [
      {
        url: deEntity(mp4),
        streamType: "MP4",
        quality: ES.quality(mp4),
        server: "xHamster",
        headers: { Referer: pageUrl, Origin: BASE },
        subtitles: [],
        audioLang: "VO",
      },
    ];
  }

  ES.log("ni manifeste HLS ni MP4 trouvé sur " + pageUrl);
  return [];
}
