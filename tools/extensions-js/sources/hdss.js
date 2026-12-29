// @manifest {"id":"dev.endlesssea.ext.hdss","name":"HDSS (French-Stream)","version":8,"versionName":"2.0.1","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films et series en VF et VOSTFR depuis HDSS, hebergeurs resolus via frvideosrc","en":"French movies and series from HDSS, hosters resolved through frvideosrc"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/hdss.png","sourceUrl":"https://hdss.now"}

// =====================================================================
// HDSS — portage en script de HdssExtension.kt, REECRIT pour le site 2026.
//
// ATTENTION : le site n'est plus sous DLE. Les selecteurs du Kotlin
// (`div.short`, `a.short-poster`) ne donnent plus rien. HDSS tourne
// desormais sous Next.js et pousse ses donnees dans la charge RSC :
//
//   self.__next_f.push([1,"...{\"k\":\"movie-38161\",\"href\":\"/films/...\",
//                       \"title\":\"...\",\"serie\":false,\"poster\":\"...\"}..."])
//
// On deserialise donc ces objets au lieu d'analyser du balisage.
//
// La lecture, elle, n'a pas bouge et reste en trois temps :
//   1. la fiche porte un JSON-LD avec embedUrl = frvideosrc.co/<kind>/<num>
//   2. cette page embarque token: "<base64>.<sha256>" et id: "tt..."
//   3. POST /api/embed-links {type,id,token} -> sources[] ou tv.seasons[]
// Verifie en direct le 2026-10-04 : dropload.io, supervideo.tv, doodstream.
// =====================================================================

const DEFAULT_BASE = "https://hdss.now";
const MIRRORS = ["https://hdss.now", "https://french-stream.cv", "https://french-stream.pink"];
const EMBED_BASE = "https://frvideosrc.co";

function baseUrl() {
  const custom = (typeof setting === "function" && setting("mirror_url")) || "";
  return String(custom || DEFAULT_BASE).replace(/\/+$/, "");
}

async function settings() {
  return [
    {
      key: "mirror_url",
      title: "Miroir HDSS",
      description: "Laisser vide pour " + DEFAULT_BASE + ". Replis connus : " + MIRRORS.join(", "),
      type: "text",
      default: "",
    },
  ];
}

async function categories() {
  return [
    { key: "films", title: "Films — derniers ajouts" },
    { key: "series", title: "Séries" },
    { key: "cinema", title: "Films au cinéma" },
    { key: "vf", title: "VF" },
    { key: "vostfr", title: "VOSTFR" },
    { key: "action", title: "Action" },
    { key: "comedie", title: "Comédie" },
    { key: "thriller", title: "Thriller" },
  ];
}

function categoryPath(category) {
  switch (category) {
    case "series": return "/series/";
    case "cinema": return "/films-au-cinema/";
    case "vf": return "/xfsearch/audio/vf/";
    case "vostfr": return "/xfsearch/audio/vostfr/";
    case "action": return "/action/";
    case "comedie": return "/comedie/";
    case "thriller": return "/thriller/";
    default: return "/films/";
  }
}

/**
 * La charge RSC est du JSON echappe deux fois dans du JavaScript.
 * Plutot que de tenter de reconstituer tout le flux, on repere chaque
 * objet de carte par sa cle `k` et on deserialise champ par champ.
 */
function parseCards(html) {
  const text = String(html || "").replace(/\\"/g, '"').replace(/\\\\/g, "\\");
  const out = [];
  const seen = {};
  const re = /\{"k":"(movie|tv|serie)-\d+","href":"([^"]+)","title":"([^"]*)"([\s\S]{0,900}?)\}/g;
  let m;
  while ((m = re.exec(text)) !== null) {
    const href = m[2];
    const title = unescapeJson(m[3]).trim();
    if (!href || !title || seen[href]) continue;
    seen[href] = true;

    const rest = m[4];
    const grab = (key) => {
      const g = new RegExp('"' + key + '":"([^"]*)"').exec(rest);
      return g ? unescapeJson(g[1]) : null;
    };
    const grabNum = (key) => {
      const g = new RegExp('"' + key + '":(\\d+)').exec(rest);
      return g ? parseInt(g[1], 10) : null;
    };
    const isSeries = /"serie":true/.test(rest) || m[1] !== "movie";

    out.push({
      id: ES.absUrl(baseUrl(), href),
      title: title,
      url: ES.absUrl(baseUrl(), href),
      posterUrl: grab("poster"),
      type: isSeries ? "SERIES" : "MOVIE",
      year: grabNum("anno"),
    });
  }
  return out;
}

function unescapeJson(s) {
  return String(s || "")
    .replace(/\\u([0-9a-fA-F]{4})/g, (_, h) => String.fromCharCode(parseInt(h, 16)))
    .replace(/\\n/g, " ")
    .replace(/\\\//g, "/")
    .replace(/\\"/g, '"');
}

async function getMainPage(page, category) {
  const p = Math.max(1, page || 1);
  const path = categoryPath(category || "films");
  const url = baseUrl() + path + (p <= 1 ? "" : "page/" + p + "/");
  let body = "";
  try {
    body = await ES.http.get(url, baseUrl() + "/");
  } catch (e) {
    return { items: [], page: p, hasNextPage: false };
  }
  const items = parseCards(body);
  return { items: items, page: p, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  const p = Math.max(1, page || 1);
  if (!q) return await getMainPage(p, "films");
  if (p > 1) return { items: [], page: p, hasNextPage: false };

  // /recherche rend ses resultats cote client : le HTML renvoye est vide.
  // /explorer, lui, est rendu cote serveur et porte les memes cartes.
  let items = [];
  try {
    const body = await ES.http.get(baseUrl() + "/explorer?q=" + encodeURIComponent(q), baseUrl() + "/");
    items = parseCards(body);
  } catch (e) {
    items = [];
  }

  const wanted = (filters && filters.types) || [];
  if (wanted.length > 0) items = items.filter((it) => wanted.indexOf(it.type) >= 0);
  return { items: items, page: 1, hasNextPage: false };
}

// ---------------------------------------------------------------------
// Fiche
// ---------------------------------------------------------------------

async function load(url) {
  const u = String(url || "");
  let html = "";
  try {
    html = await ES.http.get(u, baseUrl() + "/");
  } catch (e) {
    return null;
  }

  // Le JSON-LD est la seule partie stable de la page : il porte le titre,
  // le synopsis, les images et surtout l'adresse du lecteur.
  const embedM = /"embedUrl"\s*:\s*"([^"]+)"/.exec(html);
  // Le premier "name" de la page appartient au fil d'Ariane ("Accueil") :
  // on vise explicitement le bloc Movie ou TVSeries.
  const nameM = /"@type"\s*:\s*"(?:Movie|TVSeries|VideoObject)"[\s\S]{0,400}?"name"\s*:\s*"([^"]*)"/.exec(html)
    || /"titolo\\?"\s*:\s*\\?"([^"\\]{2,80})/.exec(html);
  const descM = /"description"\s*:\s*"([^"]*)"/.exec(html);
  const thumbM = /"thumbnailUrl"\s*:\s*\[\s*"([^"]+)"\s*,\s*"([^"]+)"/.exec(html);

  const isSeries = /\/series\//.test(u) || /"@type"\s*:\s*"TVSeries"/.test(html);
  const embedUrl = embedM ? unescapeJson(embedM[1]) : null;

  const title = nameM ? unescapeJson(nameM[1]).trim() : u.split("/").pop();
  const synopsis = descM ? unescapeJson(descM[1]).trim() : "";

  let bannerUrl = null, posterUrl = null;
  if (thumbM) { bannerUrl = unescapeJson(thumbM[1]); posterUrl = unescapeJson(thumbM[2]); }

  const yearM = /"anno"\s*:\s*(\d{4})/.exec(html) || /"uploadDate"\s*:\s*"(\d{4})/.exec(html);
  const genres = [];
  const gRe = /"genre"\s*:\s*\[([^\]]*)\]/.exec(html);
  if (gRe) {
    for (const g of gRe[1].split(",")) {
      const t = unescapeJson(g.replace(/^\s*"|"\s*$/g, "")).trim();
      if (t) genres.push(t);
    }
  }

  const characters = [];
  const actorRe = /"@type"\s*:\s*"Person"\s*,\s*"name"\s*:\s*"([^"]+)"/g;
  let am;
  while ((am = actorRe.exec(html)) !== null && characters.length < 18) {
    const n = unescapeJson(am[1]).trim();
    if (n) characters.push({ name: n, role: "Acteur", imageUrl: null });
  }

  const episodes = await buildEpisodes(embedUrl, isSeries, u, html);

  return {
    id: u,
    url: u,
    title: title,
    synopsis: synopsis,
    posterUrl: posterUrl,
    bannerUrl: bannerUrl,
    type: isSeries ? "SERIES" : "MOVIE",
    year: yearM ? parseInt(yearM[1], 10) : null,
    status: isSeries ? "ONGOING" : "COMPLETED",
    genres: genres,
    characters: characters,
    episodeCount: episodes.length,
    episodes: episodes,
  };
}

/** Ouvre frvideosrc, en extrait le jeton signe puis demande les hebergeurs. */
async function fetchEmbedLinks(embedUrl, type) {
  if (!embedUrl) return null;
  let page = "";
  try {
    page = await ES.http.get(embedUrl, baseUrl() + "/");
  } catch (e) {
    return null;
  }
  const tok = /token:\s*"([^"]+)"/.exec(page) || /"token"\s*:\s*"([^"]+)"/.exec(page);
  if (!tok) return null;
  const idM = /id:\s*"(tt[^"]+)"/.exec(page) || /"id"\s*:\s*"(tt[^"]+)"/.exec(page);
  const id = idM ? idM[1] : null;
  if (!id) return null;

  try {
    const raw = await ES.http.postJson(
      EMBED_BASE + "/api/embed-links",
      { type: type, id: id, token: tok[1] },
      embedUrl
    );
    const root = JSON.parse(raw || "{}");
    return root && root.ok === true ? root : null;
  } catch (e) {
    return null;
  }
}

function encodeSources(sources, embedUrl, lang) {
  const list = (sources || [])
    .map((s) => ({ n: String((s && s.name) || "").trim(), u: String((s && s.url) || "").trim() }))
    .filter((s) => s.u.startsWith("http"));
  if (list.length === 0) return null;
  return ES.hex.encode(JSON.stringify({ ref: embedUrl, lang: lang || "VF", s: list }));
}

async function buildEpisodes(embedUrl, isSeries, ficheUrl, html) {
  // Les series ne passent pas par frvideosrc (aucun jeton servi pour elles) :
  // la page porte sa propre liste d'episodes et un lecteur frembed.
  if (isSeries) return buildSeriesEpisodes(html, ficheUrl);

  const root = await fetchEmbedLinks(embedUrl, "movie");
  const data = root ? encodeSources(root.sources, embedUrl, "VF") : null;
  if (data) {
    return [{ id: ficheUrl + "#1", number: 1, season: 1, title: "Film", data: data }];
  }

  // Tous les films ne sont pas encore indexes par frvideosrc : la fiche
  // porte alors un lecteur frembed, qu'on confie au renifleur.
  const flat = String(html || "").replace(/\\"/g, '"');
  const altM = /"(?:base|film|alt)"\s*:\s*"(https?:[^"]*\/embed\/(?:movie|film)\/\d+)"/.exec(flat)
    || (embedUrl && !/frvideosrc/.test(embedUrl) ? [null, embedUrl] : null);
  if (altM) {
    const alt = String(altM[1]).replace(/\\\//g, "/");
    return [{
      id: ficheUrl + "#1",
      number: 1,
      season: 1,
      title: "Film",
      data: ES.hex.encode(JSON.stringify({ ref: ficheUrl, lang: "VF", s: [{ n: "Frembed", u: alt }] })),
    }];
  }
  return [];
}

/**
 * Episodes d'une serie, lus dans la charge RSC de la fiche :
 *   "alt":{"base":"https://frembed.rest/embed/serie/338215",
 *          "stagioni":[[1,[1,2,3,4,5,6]]]}
 * et, pour les titres, la liste "episodi":[{season_number,episode_number,name}]
 */
function buildSeriesEpisodes(html, ficheUrl) {
  const text = String(html || "").replace(/\\"/g, '"');

  const baseM = /"base"\s*:\s*"(https?:\/\/[^"]*\/embed\/serie\/\d+)"/.exec(text);
  const embedBase = baseM ? baseM[1].replace(/\\\//g, "/") : null;
  if (!embedBase) return [];

  // Titres et vignettes, indexes par "s<n>e<n>".
  const meta = {};
  const epRe = /"season_number"\s*:\s*(\d+)\s*,\s*"episode_number"\s*:\s*(\d+)\s*,\s*"name"\s*:\s*"([^"]*)"/g;
  let em;
  while ((em = epRe.exec(text)) !== null) {
    meta["s" + em[1] + "e" + em[2]] = unescapeJson(em[3]).trim();
  }

  const out = [];
  const seen = {};
  const push = (sNum, eNum) => {
    const key = "s" + sNum + "e" + eNum;
    if (seen[key]) return;
    seen[key] = true;
    const t = meta[key] || "";
    out.push({
      id: ficheUrl + "#" + key,
      number: eNum,
      season: sNum,
      title: t ? "Épisode " + eNum + " — " + t : "Épisode " + eNum,
      data: ES.hex.encode(JSON.stringify({
        ref: ficheUrl,
        lang: "VF",
        s: [{ n: "Frembed", u: embedBase + "?sa=" + sNum + "&ep=" + eNum }],
      })),
    });
  };

  // "stagioni":[[1,[1,2,3]],[2,[1,2]]] — la liste qui fait foi.
  const stM = /"stagioni"\s*:\s*(\[\[[\s\S]{0,4000}?\]\])/.exec(text);
  if (stM) {
    const pairRe = /\[\s*(\d+)\s*,\s*\[([0-9,\s]*)\]\s*\]/g;
    let pm;
    while ((pm = pairRe.exec(stM[1])) !== null) {
      const sNum = parseInt(pm[1], 10);
      for (const raw of pm[2].split(",")) {
        const eNum = parseInt(raw, 10);
        if (sNum >= 0 && eNum > 0) push(sNum, eNum);
      }
    }
  }
  // Repli : reconstruire depuis les episodes decrits dans la page.
  if (out.length === 0) {
    for (const key of Object.keys(meta)) {
      const km = /^s(\d+)e(\d+)$/.exec(key);
      if (km) push(parseInt(km[1], 10), parseInt(km[2], 10));
    }
  }

  out.sort((a, b) => (a.season - b.season) || (a.number - b.number));
  return out;
}

// ---------------------------------------------------------------------
// Lecture
// ---------------------------------------------------------------------

async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);
  let obj;
  try {
    obj = JSON.parse(ES.hex.decode(req.data || ""));
  } catch (e) {
    ES.log("HDSS : charge utile d'episode illisible");
    return [];
  }

  const ref = obj.ref || EMBED_BASE + "/";
  const lang = obj.lang || "VF";
  const out = [];

  for (const s of obj.s || []) {
    let links = [];
    try {
      links = (await ES.resolveAll(s.u, ref)) || [];
    } catch (e) {
      links = [];
    }
    for (const l of links) {
      if (!l || !l.url) continue;
      out.push({
        url: l.url,
        streamType: l.streamType || "HLS",
        quality: l.quality || "UNKNOWN",
        server: l.server || s.n || "HDSS",
        headers: l.headers || { Referer: ref },
        subtitles: l.subtitles || [],
        audioLang: lang,
      });
    }
  }
  return out;
}
