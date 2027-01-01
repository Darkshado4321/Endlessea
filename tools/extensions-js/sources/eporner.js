// @manifest {"id":"dev.endlesssea.ext.eporner","name":"EPorner","version":9,"versionName":"2.0.0","apiVersion":1,"languages":["en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos pour adultes depuis EPorner (18+)","en":"Adult videos from EPorner (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/eporner.png","sourceUrl":"https://www.eporner.com"}

// =====================================================================
// EPORNER — https://www.eporner.com   (18+)
//
// Catalogue : API publique v2, sans cle.
//   GET /api/v2/video/search/?query=&per_page=&page=&order=&format=json
//   -> { total_count, videos: [ { id, title, keywords, url, embed,
//                                 length_sec, views, rate,
//                                 default_thumb:{src} } ] }
//
// Lecture : la page video ne donne qu'une adresse MP4 generique. Les
// vraies qualites passent par un point XHR protege par un condense.
// Chaine reconnue en direct le 12/12 :
//   1. lire un condense de 32 caracteres hexadecimaux dans la page ;
//   2. le decouper en 4 tranches de 8, convertir CHAQUE tranche de
//      l'hexadecimal vers la base 36, puis les recoller ;
//   3. GET /xhr/video/<id>?hash=<base36>&...&supportedFormats=dash,mp4
//      -> { sources: { mp4: { "720p HD": { src, labelShort }, ... } } }
//
// Sans cette conversion, le point XHR refuse la demande. C'est le seul
// endroit delicat de cette extension.
// =====================================================================

const BASE = "https://www.eporner.com";
const PER_PAGE = 30;

/** Convertit un entier en base 36 (chiffres puis lettres minuscules). */
function toBase36(n) {
  const digits = "0123456789abcdefghijklmnopqrstuvwxyz";
  if (n === 0) return "0";
  let out = "";
  let v = n;
  while (v > 0) {
    out = digits[v % 36] + out;
    v = Math.floor(v / 36);
  }
  return out;
}

/** Condense de 32 hexadecimaux -> 4 tranches converties en base 36. */
function hashToBase36(raw) {
  const s = String(raw || "");
  if (s.length !== 32) return null;
  let out = "";
  for (let i = 0; i < 32; i += 8) {
    const chunk = parseInt(s.slice(i, i + 8), 16);
    if (!Number.isFinite(chunk)) return null;
    out += toBase36(chunk);
  }
  return out;
}

/** Les rubriques sont des tris de l'API, pas des pages HTML. */
const ORDERS = {
  "top-weekly": "Populaires cette semaine",
  "top-monthly": "Populaires ce mois",
  latest: "Les plus récentes",
  "most-popular": "Les plus vues",
  "top-rated": "Les mieux notées",
  longest: "Les plus longues",
};

function itemFrom(v) {
  const id = String((v && v.id) || "").trim();
  if (!id) return null;
  return {
    id: id,
    title: String((v && v.title) || "").trim() || id,
    url: id,
    posterUrl: (v && v.default_thumb && v.default_thumb.src) || null,
    type: "MOVIE",
    rating: typeof v.rate === "string" ? parseFloat(v.rate) || null : v.rate || null,
  };
}

async function apiSearch(query, page, order) {
  const url =
    BASE + "/api/v2/video/search/?query=" + encodeUrl(query || "all") +
    "&per_page=" + PER_PAGE + "&page=" + page +
    "&thumbsize=big&order=" + (order || "latest") + "&format=json";

  let root = null;
  try {
    root = JSON.parse(await ES.http.get(url, BASE + "/"));
  } catch (e) {
    ES.log("API injoignable : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  const items = ((root && root.videos) || []).map(itemFrom).filter(Boolean);
  const total = ES.intOf(String((root && root.total_count) || ""), 0) || 0;
  return {
    items: items,
    page: page,
    hasNextPage: items.length >= PER_PAGE && page * PER_PAGE < total,
  };
}

// ---------------------------------------------------------------------
async function categories() {
  return Object.keys(ORDERS).map((k) => ({ key: k, title: ORDERS[k] }));
}

async function getMainPage(page, category) {
  const order = ORDERS[category] ? category : "latest";
  // L'API exige une requete : « all » tient lieu de catalogue complet.
  return await apiSearch("all", page, order);
}

async function search(query, page, filters) {
  return await apiSearch(query, page, "most-popular");
}

// ---------------------------------------------------------------------
async function load(url) {
  const id = String(url || "").trim();
  if (!id) return null;

  // Une seule video : l'API de recherche par identifiant evite d'analyser
  // la page, qui change bien plus souvent.
  let meta = null;
  try {
    const root = JSON.parse(
      await ES.http.get(
        BASE + "/api/v2/video/id/?id=" + encodeUrl(id) +
          "&thumbsize=big&format=json",
        BASE + "/"
      )
    );
    meta = root && (root.video || root);
  } catch (e) {
    ES.log("fiche API indisponible, repli sur la page : " + e);
  }

  const pageUrl = (meta && meta.url) || BASE + "/video-" + id + "/";
  const title = (meta && String(meta.title || "").trim()) || id;

  const genres = String((meta && meta.keywords) || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean)
    .slice(0, 6);

  return {
    id: id,
    url: id,
    title: title,
    synopsis: "",
    posterUrl: (meta && meta.default_thumb && meta.default_thumb.src) || null,
    bannerUrl: (meta && meta.default_thumb && meta.default_thumb.src) || null,
    type: "MOVIE",
    genres: genres,
    seasons: [
      {
        number: 1,
        name: "Vidéo",
        episodes: [
          {
            id: id,
            number: 1,
            season: 1,
            title: "Vidéo",
            data: ES.hex.encode(JSON.stringify({ vid: id, pageUrl: pageUrl })),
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

  const vid = info.vid;
  if (!vid) return [];
  const pageUrl = info.pageUrl || BASE + "/video-" + vid + "/";

  let body = "";
  try {
    body = await ES.http.get(pageUrl, BASE + "/");
  } catch (e) {
    ES.log("page vidéo illisible : " + e);
    return [];
  }

  const rawHash =
    ES.firstMatch(/hash\s*[:=]\s*['"]([0-9a-fA-F]{32})['"]/, body) ||
    ES.firstMatch(/([0-9a-f]{32})/, body);
  const hash = hashToBase36(rawHash);
  if (!hash) {
    ES.log("condensé introuvable sur la page — le site a changé de format");
    return [];
  }

  let sources = null;
  try {
    const root = JSON.parse(
      await ES.http.get(
        BASE + "/xhr/video/" + vid + "?hash=" + hash +
          "&domain=www.eporner.com&fallback=false&embed=true" +
          "&supportedFormats=dash,mp4",
        pageUrl
      )
    );
    sources = root && root.sources && root.sources.mp4;
  } catch (e) {
    ES.log("point XHR en échec : " + e);
    return [];
  }

  if (!sources) {
    ES.log("aucune source MP4 rendue par le point XHR");
    return [];
  }

  const out = [];
  for (const label of Object.keys(sources)) {
    const entry = sources[label];
    const src = entry && String(entry.src || "").trim();
    if (!src || src.indexOf("http") !== 0) continue;
    out.push({
      url: src,
      streamType: "MP4",
      quality: ES.quality(String(entry.labelShort || label)),
      server: "EPorner",
      headers: { Referer: pageUrl },
      subtitles: [],
      audioLang: "VO",
    });
  }

  if (out.length === 0) ES.log("sources présentes mais aucune adresse exploitable");
  return out;
}
