// @manifest {"id":"dev.endlesssea.ext.pornhub","name":"Pornhub","version":10,"versionName":"2.0.0","apiVersion":1,"languages":["en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos pour adultes depuis Pornhub (18+)","en":"Adult videos from Pornhub (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/pornhub.png","sourceUrl":"https://www.pornhub.com"}

// =====================================================================
// PORNHUB — https://www.pornhub.com   (18+)
//
// Reconnu en direct le 12/12 :
//  - listes   : /video?o=<tri>&page=N   (cm=recentes, mv=vues, tr=notees)
//  - cartes   : div.title > a[href^="/view_video.php?viewkey="]
//  - fiche    : /view_video.php?viewkey=<cle>
//  - lecture  : la page porte `var flashvars_<id> = { ... }` dont le
//               tableau `mediaDefinitions` liste une entree par qualite
//               avec `quality`, `format` et `videoUrl`.
//
// Les entrees `format:"hls"` portent une adresse signee directement
// jouable (verifie : le 720p rend bien un #EXTM3U). On les garde telles
// quelles, une par qualite.
//
// L'entree `format:"mp4"` est differente : son `quality` est un TABLEAU
// vide et son adresse pointe vers /video/get_media?s=... qu'il faut
// appeler pour obtenir la vraie liste. On l'utilise en repli seulement,
// car le HLS suffit et evite un aller-retour.
// =====================================================================

const BASE = "https://www.pornhub.com";

const CATEGORIES = [
  { key: "cm", title: "Les plus récentes" },
  { key: "mv", title: "Les plus vues" },
  { key: "tr", title: "Les mieux notées" },
  { key: "lg", title: "Les plus longues" },
];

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
  for (const attr of ["data-src", "data-thumb_url", "data-mediumthumb", "src"]) {
    const v = (img.attr(attr) || "").trim();
    if (v && v.indexOf("data:") !== 0 && v.indexOf("http") === 0) return v;
  }
  return null;
}

function cardsFrom(body) {
  const seen = new Set();
  const items = [];

  for (const a of ES.doc(body, BASE).select('a[href*="view_video.php?viewkey="]')) {
    const raw = String(a.href || "");
    const key = ES.firstMatch(/viewkey=([a-z0-9]+)/i, raw);
    if (!key || seen.has(key)) continue;

    const url = BASE + "/view_video.php?viewkey=" + key;
    const img = a.first("img");
    const title = deEntity(a.attr("title") || img?.attr("alt") || a.text);
    // Les vignettes de la bande promotionnelle n'ont pas de titre : on
    // les ecarte plutot que d'afficher une carte vide.
    if (!title || title.length < 3) continue;

    seen.add(key);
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
  const order = category || "cm";
  const url = BASE + "/video?o=" + order + (page > 1 ? "&page=" + page : "");
  const body = await ES.http.get(url, BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = encodeUrl(String(query || "").trim());
  if (!q) return { items: [], page: page, hasNextPage: false };

  const url =
    BASE + "/video/search?search=" + q + (page > 1 ? "&page=" + page : "");

  // Sur une recherche sans resultat le site repond 404 tout en servant
  // une page pleine de suggestions. Comme ES.http.get rend le corps quel
  // que soit le code, s'y fier donnerait un faux positif parfait :
  // « zzzznope » ramenait 21 videes sans rapport. On lit donc le statut.
  let res = null;
  try {
    res = await ES.http.getFull(url, BASE + "/");
  } catch (e) {
    ES.log("recherche en échec : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  // Le champ est `code` (runtime/es-runtime.js:57), pas `status`.
  if (res.code && res.code >= 400) {
    ES.log("aucun résultat pour « " + query + " » (statut " + res.code + ")");
    return { items: [], page: page, hasNextPage: false };
  }

  const items = cardsFrom(res.body || "");
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
async function load(url) {
  const key = ES.firstMatch(/viewkey=([a-z0-9]+)/i, String(url || ""));
  if (!key) return null;
  const pageUrl = BASE + "/view_video.php?viewkey=" + key;

  const body = await ES.http.get(pageUrl, BASE + "/");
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
    .select('a[href*="/video?c="], a[href*="/video/search?search="]')
    .map((e) => deEntity(e.text))
    .filter((t) => t && t.length < 24)
    .slice(0, 6);

  return {
    id: pageUrl,
    url: pageUrl,
    title: title,
    synopsis: deEntity(
      d.first('meta[property="og:description"]')?.attr("content") || ""
    ),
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
            title: title || "Vidéo",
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
    body = await ES.http.get(pageUrl, BASE + "/");
  } catch (e) {
    ES.log("page vidéo illisible : " + e);
    return [];
  }

  const raw = ES.firstMatch(/var flashvars_\d+\s*=\s*(\{[\s\S]*?\});\s*\n/, body);
  if (!raw) {
    ES.log("flashvars introuvable sur " + pageUrl);
    return [];
  }

  let vars = null;
  try {
    vars = JSON.parse(raw);
  } catch (e) {
    ES.log("flashvars illisible : " + e);
    return [];
  }

  const defs = Array.isArray(vars.mediaDefinitions) ? vars.mediaDefinitions : [];
  const out = [];
  const seen = new Set();
  const headers = { Referer: pageUrl, Origin: BASE };

  for (const def of defs) {
    const u = String((def && def.videoUrl) || "").trim();
    if (!u || u.indexOf("http") !== 0) continue;
    // `quality` est un tableau vide sur l'entree get_media : on la saute
    // ici, elle est traitee en repli plus bas.
    const q = def.quality;
    if (Array.isArray(q) || !q) continue;
    if (seen.has(u)) continue;
    seen.add(u);

    out.push({
      url: u,
      streamType: String(def.format || "").toLowerCase() === "hls" ? "HLS" : "MP4",
      quality: ES.quality(String(q) + "p"),
      server: "Pornhub " + q + "p",
      headers: headers,
      subtitles: [],
      audioLang: "VO",
      _px: ES.intOf(String(q), 0),
    });
  }

  if (out.length > 0) {
    // Meilleure qualite en tete. On trie sur le nombre de lignes, pas sur
    // le libelle : ES.quality rend UNKNOWN sous 360p, et un tri
    // alphabetique placait alors le 240p devant le 1080p.
    out.sort((a, b) => b._px - a._px);
    return out.map(({ _px, ...link }) => link);
  }

  // Repli : l'entree get_media rend un tableau {quality, videoUrl}.
  const fallback = defs.find(
    (x) => x && String(x.videoUrl || "").indexOf("get_media") !== -1
  );
  if (!fallback) {
    ES.log("aucune source exploitable sur " + pageUrl);
    return [];
  }

  try {
    const list = JSON.parse(await ES.http.get(fallback.videoUrl, pageUrl));
    return (Array.isArray(list) ? list : [])
      .filter((x) => x && x.videoUrl)
      .map((x) => ({
        url: String(x.videoUrl),
        streamType: "MP4",
        quality: ES.quality(String(x.quality || "") + "p"),
        server: "Pornhub " + (x.quality || "?") + "p",
        headers: headers,
        subtitles: [],
        audioLang: "VO",
      }));
  } catch (e) {
    ES.log("repli get_media en échec : " + e);
    return [];
  }
}
