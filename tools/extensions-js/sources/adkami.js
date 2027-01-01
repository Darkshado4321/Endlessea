// @manifest {"id":"dev.endlesssea.ext.adkami","name":"ADKami","version":14,"versionName":"2.1.0","apiVersion":1,"languages":["fr"],"types":["ANIME","SERIES"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Animes, dramas et series animees en VF et VOSTFR depuis ADKami","en":"Anime, dramas and animated series in French from ADKami"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/adkami.png","sourceUrl":"https://www.adkami.com"}

// =====================================================================
// ADKami — portage en script de AdkamiExtension.kt
//
// Site HTML classique (pas d'API). Deux hotes :
//   www.adkami.com     animes, dramas, series animees
//   hentai.adkami.com  rubriques 18+
//
// Le point delicat est l'adresse du lecteur : elle est maquillee en
// lien YouTube. `youtube.com/embed/<base64>` cache la vraie adresse,
// chiffree par XOR 175 puis soustraction d'une cle tournante.
// =====================================================================

const BASE = "https://www.adkami.com";
const HENTAI_BASE = "https://hentai.adkami.com";
const EP_URL_RE = /\/(?:anime|drama|serie|hentai)\/(\d+)\/(\d+)\/(\d+)\/(\d+)\/(\d+)\/?/;
const KEY = "ETEfazefzeaZa13MnZEe";

/** Le pont HTML rend le texte brut : les entites restent a decoder. */
function deEntity(v) {
  return String(v || "")
    .replace(/&apos;|&#39;/g, "'")
    .replace(/&quot;/g, '"')
    .replace(/&nbsp;/g, " ")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(parseInt(n, 10)))
    .replace(/&amp;/g, "&")
    .replace(/\s+/g, " ")
    .trim();
}

const ADKAMI_CATALOGS = [
    { key: "anime", title: "Animes — populaires" },
    { key: "anime-note", title: "Animes — les mieux notés" },
    { key: "anime-vf", title: "Animes — VF" },
    { key: "anime-nc", title: "Animes — non censurés" },
    { key: "ecchi", title: "Ecchi" },
    { key: "hentai", title: "Hentai (18+)" },
    { key: "hentai-note", title: "Hentai — les mieux notés (18+)" },
    { key: "drama", title: "Dramas" },
    { key: "serie-tv", title: "Séries animées" },
  ];

async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return ADKAMI_CATALOGS.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

function queryFor(category) {
  switch (category) {
    case "anime-note": return "t=0&order=1";
    case "anime-vf": return "t=0&v=1&order=3";
    case "anime-nc": return "t=0&q=1&order=3";
    case "ecchi": return "t=0&genres[]=10&order=3";
    case "hentai": return "t=4&order=3";
    case "hentai-note": return "t=4&order=1";
    case "drama": return "t=5&order=3";
    case "serie-tv": return "t=1&order=3";
    default: return "t=0&order=3";
  }
}

function parseCards(html, host) {
  const doc = ES.doc(html || "", host);
  const out = [];
  const seen = {};

  for (const card of doc.select("div.video-item-list")) {
    // Le premier <a> de la carte entoure l'affiche et pointe deja vers la
    // fiche ; le lien du titre, lui, vit dans <span class="top">.
    const a = card.first("a[href]") || card.first("span.top a[href]");
    if (!a) continue;
    const href = String(a.href || a.attr("href") || "").trim();
    if (!href || seen[href]) continue;

    const titleEl = card.first("span.title");
    const raw = deEntity(titleEl ? titleEl.text : a.text);
    const infoEl = card.first("span.info");
    const yM = /\b(19\d{2}|20\d{2})\b/.exec((infoEl && infoEl.text) || "");
    if (!raw) continue;
    seen[href] = true;

    const hasVf = !!card.first(".vf");
    const hasVost = !!card.first(".vostfr");
    const langs = [];
    if (hasVf) langs.push("VF");
    if (hasVost) langs.push("VOSTFR");
    if (langs.length === 0) langs.push("VOSTFR");

    const suffix = hasVf && hasVost ? " [VF/VOSTFR]" : hasVf ? " [VF]" : hasVost ? " [VOSTFR]" : "";
    const title = suffix && raw.toLowerCase().indexOf(suffix.trim().toLowerCase()) < 0 ? raw + suffix : raw;

    const img = card.first("img");
    let poster = img ? (img.attr("data-original") || img.attr("src") || null) : null;
    if (poster && !String(poster).startsWith("http")) poster = ES.absUrl(host, poster);

    const isSeries = href.indexOf("/drama/") >= 0 || href.indexOf("/serie/") >= 0;
    const abs = ES.absUrl(host, href);
    out.push({
      id: abs,
      title: title,
      url: abs,
      posterUrl: poster,
      type: isSeries ? "SERIES" : "ANIME",
      year: yM ? parseInt(yM[1], 10) : null,
      audioLangs: langs,
    });
  }
  return out;
}

async function getMainPage(page, category) {
  const p = Math.max(1, page || 1);
  const cat = category || "anime";
  const host = (cat === "hentai" || cat === "hentai-note") ? HENTAI_BASE : BASE;
  let body = "";
  try {
    body = await ES.http.get(host + "/video?search=&" + queryFor(cat) + "&page=" + p, host + "/");
  } catch (e) {
    return { items: [], page: p, hasNextPage: false };
  }
  const items = parseCards(body, host);
  return { items: items, page: p, hasNextPage: items.length >= 15 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  const p = Math.max(1, page || 1);
  if (!q) return await getMainPage(p, "anime");
  const enc = encodeURIComponent(q);

  let items = [];
  try {
    items = parseCards(await ES.http.get(BASE + "/video?search=" + enc + "&page=" + p, BASE + "/"), BASE);
  } catch (e) { /* le hote principal peut flancher, on tente l'autre */ }

  try {
    const h = parseCards(
      await ES.http.get(HENTAI_BASE + "/video?search=" + enc + "&t=4&page=" + p, HENTAI_BASE + "/"),
      HENTAI_BASE
    );
    const known = {};
    for (const it of items) known[it.id] = true;
    for (const it of h) if (!known[it.id]) items.push(it);
  } catch (e) { /* rubrique 18+ indisponible : on garde la liste courante */ }

  const wanted = (filters && filters.types) || [];
  if (wanted.length > 0) items = items.filter((it) => wanted.indexOf(it.type) >= 0);
  return { items: items, page: p, hasNextPage: items.length >= 15 };
}

// ---------------------------------------------------------------------
// Fiche
// ---------------------------------------------------------------------

async function load(url) {
  const isHentai = String(url).indexOf("/hentai/") >= 0;
  const host = isHentai ? HENTAI_BASE : BASE;
  let clean = String(url || "");
  if (!clean.startsWith("http")) clean = host + "/" + clean.replace(/^\/+/, "");
  else if (isHentai) clean = clean.replace("https://www.adkami.com", HENTAI_BASE);

  let html = "";
  try {
    html = await ES.http.get(clean, host + "/");
  } catch (e) {
    return null;
  }
  const doc = ES.doc(html, host);

  // Le bloc #syncData porte le titre canonique et les identifiants MAL/AniList.
  let sync = {};
  const syncM = /<script[^>]*id="syncData"[^>]*>([\s\S]*?)<\/script>/.exec(html);
  if (syncM) { try { sync = JSON.parse(syncM[1]) || {}; } catch (e) { sync = {}; } }

  const attrOf = (sel, name) => {
    const el = doc.first(sel);
    return el ? (el.attr(name) || "") : "";
  };
  const textOf = (sel) => {
    const el = doc.first(sel);
    return el ? (el.text || "") : "";
  };

  const title =
    (sync.name && String(sync.name).trim()) ||
    attrOf("meta[itemprop=name]", "content").trim() ||
    textOf("h1.title-header-video").split(" - ")[0].trim() ||
    "Anime";

  const poster =
    attrOf("meta[property=og:image]", "content") ||
    attrOf("img[itemprop=image]", "src") || null;

  const synopsis = deEntity(textOf("[itemprop=description]") || attrOf("meta[name=description]", "content"));

  const genres = [];
  for (const g of doc.select("span[itemprop=genre]")) {
    const t = deEntity(g.text);
    if (t && genres.indexOf(t) < 0 && genres.length < 6) genres.push(t);
  }

  const yearM = /\b(19\d{2}|20\d{2})\b/.exec(textOf(".info-header-video") || html.slice(0, 20000));

  const altTitles = [];
  for (const a of doc.select("[itemprop=alternateName]")) {
    for (const part of String(a.text || "").split(/[/,]/)) {
      const t = part.trim();
      if (t.length >= 2 && altTitles.indexOf(t) < 0) altTitles.push(t);
    }
  }
  const titles = [title].concat(altTitles).slice(0, 4);

  // Episodes : chaque lien porte son numero, sa saison et sa langue
  // directement dans le chemin /anime/<id>/<ep>/<saison>/<lang>/<x>/.
  const episodes = [];
  const seen = {};
  for (const a of doc.select("#row-nav-episode a[href], .saison-container a[href], li.saison a[href]")) {
    const href = String(a.href || a.attr("href") || "").trim();
    const m = EP_URL_RE.exec(href);
    if (!m || seen[href]) continue;
    seen[href] = true;

    const epNum = parseInt(m[2], 10) || 1;
    const sNum = parseInt(m[3], 10) || 1;
    const langCode = parseInt(m[4], 10) || 1;
    const label = String(a.text || "").toLowerCase();
    const isVf = langCode === 1 || (label.indexOf("vf") >= 0 && label.indexOf("vostfr") < 0);
    const lang = isVf ? "VF" : "VOSTFR";
    const abs = ES.absUrl(host, href);

    episodes.push({
      id: abs,
      number: epNum,
      season: sNum,
      title: "Épisode " + epNum + " [" + lang + "]",
      data: ES.hex.encode(JSON.stringify({
        epUrl: abs, lang: lang, season: sNum, ep: epNum, isHentai: isHentai, titles: titles,
      })),
    });
  }

  // Certaines fiches (films, OAV) n'ont aucune navigation : la page
  // elle-meme est l'episode.
  if (episodes.length === 0) {
    episodes.push({
      id: clean,
      number: 1,
      season: 1,
      title: "Épisode 1 [VOSTFR]",
      data: ES.hex.encode(JSON.stringify({
        epUrl: clean, lang: "VOSTFR", season: 1, ep: 1, isHentai: isHentai, titles: titles,
      })),
    });
  }
  episodes.sort((a, b) => (a.season - b.season) || (a.number - b.number));

  const externalIds = {};
  if (sync.mal_id) externalIds.mal = String(sync.mal_id);
  if (sync.anilist_id) externalIds.anilist = String(sync.anilist_id);

  return {
    id: clean,
    url: clean,
    title: title,
    synopsis: synopsis,
    posterUrl: poster,
    type: clean.indexOf("/drama/") >= 0 || clean.indexOf("/serie/") >= 0 ? "SERIES" : "ANIME",
    year: yearM ? parseInt(yearM[1], 10) : null,
    status: "ONGOING",
    genres: genres,
    externalIds: externalIds,
    episodeCount: episodes.length,
    episodes: episodes,
  };
}

// ---------------------------------------------------------------------
// Lecture
// ---------------------------------------------------------------------

/**
 * L'adresse du lecteur est deguisee en lien YouTube :
 *   youtube.com/embed/<base64>
 * On decode le base64, puis pour chaque octet : (175 XOR octet) moins le
 * code du caractere courant d'une cle qui tourne en boucle.
 */
function decodeAdkamiUrl(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return null;

  if (trimmed.indexOf("youtube.com/embed/") >= 0) {
    const b64 = trimmed.split("youtube.com/embed/")[1].split("?")[0].trim();
    if (b64.length > 16) {
      try {
        const bytes = atob(b64);
        let out = "";
        let i = 0;
        for (let n = 0; n < bytes.length; n++) {
          const ch = (175 ^ (bytes.charCodeAt(n) & 0xff)) - KEY.charCodeAt(i);
          out += String.fromCharCode(ch);
          i = i > KEY.length - 2 ? 0 : i + 1;
        }
        out = out.trim();
        if (out.indexOf("//") === 0) return "https:" + out;
        if (out.indexOf("http") === 0) return out;
      } catch (e) { /* lien reellement YouTube : on le rend tel quel */ }
    }
  }
  if (trimmed.indexOf("//") === 0) return "https:" + trimmed;
  return trimmed.indexOf("http") === 0 ? trimmed : null;
}

async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);
  let obj;
  try {
    obj = JSON.parse(ES.hex.decode(req.data || ""));
  } catch (e) {
    ES.log("ADKami : charge utile d'episode illisible");
    return [];
  }

  const epUrl = obj.epUrl;
  if (!epUrl) return [];
  const isHentai = obj.isHentai === true || String(epUrl).indexOf("/hentai/") >= 0;
  const host = isHentai ? HENTAI_BASE : BASE;
  const target = isHentai ? String(epUrl).replace("https://www.adkami.com", HENTAI_BASE) : epUrl;
  const lang = /^vf$/i.test(obj.lang || "") ? "VF" : "VOSTFR";

  let html = "";
  try {
    html = await ES.http.get(target, host + "/");
  } catch (e) {
    return [];
  }

  const doc = ES.doc(html, host);
  const players = [];
  const seen = {};
  for (const el of doc.select("#video [data-src], #video [data-url], #video iframe[src], iframe[src]")) {
    const raw = el.attr("data-src") || el.attr("data-url") || el.attr("src") || el.src || "";
    const dec = decodeAdkamiUrl(raw);
    if (dec && !seen[dec]) { seen[dec] = true; players.push(dec); }
  }

  // Certains titres sont sous licence : ADKami n'affiche alors qu'un
  // renvoi vers Crunchyroll ou ADN, sans flux a lire.
  if (players.length === 0) {
    const redir = doc.first("a.lecteur-redirection[href]");
    if (redir) ES.log("ADKami : titre sous licence, renvoi vers " + (redir.href || ""));
    return [];
  }

  const out = [];
  for (const p of players) {
    let links = [];
    try {
      links = (await ES.resolveAll(p, target)) || [];
    } catch (e) {
      links = [];
    }
    for (const l of links) {
      if (!l || !l.url) continue;
      out.push({
        url: l.url,
        streamType: l.streamType || "HLS",
        quality: l.quality || "UNKNOWN",
        server: l.server || ES.http.hostOf(p) || "ADKami",
        headers: l.headers || { Referer: target },
        subtitles: l.subtitles || [],
        audioLang: lang,
      });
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
      options: ADKAMI_CATALOGS.map((catalog) => catalog.title), category: "Catalogues",
    }
  ];
}
