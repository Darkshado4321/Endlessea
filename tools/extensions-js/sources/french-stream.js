// @manifest {"id":"dev.endlesssea.ext.frenchstream","name":"French-Stream","version":14,"versionName":"2.1.0","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES","ANIME"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films, series et animes en VF, VFF, VFQ et VOSTFR depuis French-Stream","en":"Movies, series and anime in French from French-Stream"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/french-stream.png","sourceUrl":"https://fs3.site"}

// =====================================================================
// French-Stream — portage en script de FrenchStreamExtension.kt
//
// Correspondance :
//   HttpHelper      -> ES.http
//   Jsoup           -> ES.doc
//   MiniJson        -> JSON natif
//   HexCodec        -> ES.hex
//   PlayerResolver  -> ES.resolveAll  (pont natif `extractors`)
//
// Le site tourne sur DataLife Engine. Trois points d'entree font tout :
//   /engine/ajax/film_api.php?id=<newsid>          lecteurs d'un film
//   /engine/ajax/get_seasons.php?serie_tag=&news_id=  saisons d'une serie
//   /static/series/<newsid>.js                     episodes d'une saison
// =====================================================================

const DEFAULT_MIRROR = "https://fs3.site";
const FALLBACK_MIRRORS = ["https://fs26.lol", "https://french-stream.pink"];

const NEWSID_RE = /(?:newsid=|\/)(\d{2,10})(?:-|\/|\.html|$)/;
const YEAR_RE = /\b(19\d{2}|20\d{2})\b/;
const SEASON_NUM_RE = /saison\s*(\d+)/i;

let resolvedBase = null;

/**
 * Le domaine change souvent. On garde celui qui repond, et on retient la
 * reponse pour ne pas sonder a chaque appel.
 */
async function getBase() {
  const custom = String(setting("mirror_url", "") || "").trim().replace(/\/+$/, "");
  if (/^https:\/\//i.test(custom)) return custom;
  if (resolvedBase) return resolvedBase;

  for (const m of [DEFAULT_MIRROR].concat(FALLBACK_MIRRORS)) {
    try {
      const res = await ES.http.getFull(m + "/", m + "/");
      if (res.code >= 200 && res.code < 400 && (res.body || "").length > 5000) {
        resolvedBase = m;
        return m;
      }
    } catch (e) {
      // miroir muet : on passe au suivant
    }
  }
  resolvedBase = DEFAULT_MIRROR;
  return DEFAULT_MIRROR;
}

function normalizeUrl(raw, base) {
  const t = String(raw || "").trim();
  if (!t || t.startsWith("data:")) return null;
  if (/^https?:\/\//i.test(t)) return t;
  if (t.startsWith("//")) return "https:" + t;
  return base + "/" + t.replace(/^\/+/, "");
}

/** `dQw4w9WgXcQ` ou une adresse complete -> page YouTube exploitable. */
function normalizeYoutubeUrl(raw) {
  const t = String(raw || "").trim();
  if (!t) return null;
  if (/^https?:\/\//i.test(t)) return t;
  if (/^[A-Za-z0-9_-]{8,15}$/.test(t)) return "https://www.youtube.com/watch?v=" + t;
  return null;
}

/**
 * Les liens de lecteur passent par `fsprotect.link`, qui emballe l'adresse
 * reelle en base64 : `?t=<b64("url:<b64(adresse)>|<b64(nom)>|<n>")>`.
 * Sans ce decodage l'application ne voit qu'un hebergeur inconnu et doit
 * sortir le renifleur WebView. Meme mecanique que sur CpasMieux.
 */
function unwrapFsProtect(rawUrl) {
  const u = String(rawUrl || "");
  if (!/fsprotect|protect\/embed\.php/i.test(u)) return u;
  const m = /[?&]t=([^&#]+)/.exec(u);
  if (!m) return u;
  try {
    const outer = atob(decodeURIComponent(m[1]));
    if (outer.indexOf("url:") !== 0) return u;
    const inner = atob(outer.slice(4).split("|")[0]);
    return /^https?:\/\//i.test(inner) ? inner : u;
  } catch (e) {
    return u;
  }
}

/** Un lecteur vide se presente comme `.../embed-.html` : a jeter. */
function usableUrl(u) {
  const s = String(u || "").trim();
  return s.startsWith("http") && !/\/embed-\.html$/.test(s);
}

function serverDisplayName(hostKey) {
  switch (String(hostKey || "").toLowerCase()) {
    case "premium": return "FSVid (Premium)";
    case "vidzy": return "Vidzy";
    case "uqload": return "Uqload";
    case "doodstream": case "dood": return "DoodStream";
    case "vidmoly": return "Vidmoly";
    case "netu": return "Netu";
    case "mixdrop": return "MixDrop";
    case "upstream": return "Upstream";
    case "voe": return "Voe";
    case "filemoon": return "Filemoon";
    default:
      return hostKey ? hostKey.charAt(0).toUpperCase() + hostKey.slice(1) : "Serveur";
  }
}

/** vff/vfq/vf -> VF, vostfr -> VOSTFR, vo -> VO. */
function audioLangOf(langKey) {
  const k = String(langKey || "").toLowerCase();
  if (k === "vostfr" || k === "vost") return "VOSTFR";
  if (k === "vo") return "VO";
  return "VF";
}

function parseDurationMinutes(raw) {
  const t = String(raw || "");
  const hm = /(\d+)\s*h\s*(\d+)?/i.exec(t);
  if (hm) return parseInt(hm[1], 10) * 60 + (hm[2] ? parseInt(hm[2], 10) : 0);
  const mn = /(\d+)\s*(?:min|mn)/i.exec(t);
  if (mn) return parseInt(mn[1], 10);
  return null;
}

// ---------------------------------------------------------------------
// 1. Rubriques
// ---------------------------------------------------------------------

const FRENCHSTREAM_CATALOGS = [
    { key: "films", title: "Films récents" },
    { key: "films-vf", title: "Films en VF" },
    { key: "films-vostfr", title: "Films en VOSTFR" },
    { key: "top-films", title: "Top films" },
    { key: "series", title: "Séries récentes" },
    { key: "series-vf", title: "Séries en VF" },
    { key: "series-vostfr", title: "Séries en VOSTFR" },
    { key: "series-moment", title: "Séries du moment" },
    { key: "animation", title: "Séries d'animation" },
    { key: "kdrama", title: "K-dramas" },
  ];

async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return FRENCHSTREAM_CATALOGS.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

function pathOfCategory(category) {
  switch (category) {
    case "films-vf": case "vf": return "/xfsearch/version-film/French";
    case "films-vostfr": case "vostfr": return "/films/vostfr";
    case "top-films": return "/films/top-film";
    case "series": return "/s-tv";
    case "series-vf": return "/s-tv/s-vf";
    case "series-vostfr": return "/s-tv/s-vostfr";
    case "series-moment": return "/s-tv/sries-du-moment";
    case "animation": return "/animation-serie-";
    case "kdrama": return "/k-drama-";
    default: return "/films";
  }
}

function defaultTypeOf(category) {
  switch (category) {
    case "series": case "series-vf": case "series-vostfr":
    case "series-moment": case "kdrama": return "SERIES";
    case "animation": return "ANIME";
    default: return "MOVIE";
  }
}

// ---------------------------------------------------------------------
// 2. Cartes de listage
// ---------------------------------------------------------------------

function parseShortCard(card, base, fallbackType) {
  const linkEl = card.first("a.short-poster") || card.first("a[href*=newsid]");
  if (!linkEl) return null;
  const rawHref = (linkEl.attr("href") || "").trim();
  if (!rawHref) return null;
  const fullUrl = /^https?:\/\//i.test(rawHref) ? rawHref : base + "/" + rawHref.replace(/^\/+/, "");
  const idMatch = NEWSID_RE.exec(fullUrl);
  if (!idMatch) return null;
  const newsId = idMatch[1];

  const titleEl = card.first(".short-title");
  const title =
    (titleEl && titleEl.text ? titleEl.text.trim() : "") ||
    (linkEl.attr("alt") || "").trim() ||
    (linkEl.attr("title") || "").trim();
  if (!title) return null;

  const img = linkEl.first("img") || card.first("img");
  const poster = img
    ? normalizeUrl((img.attr("data-src") || img.attr("src") || "").trim(), base)
    : null;

  const badge = card.select(".film-version, .s-ep").map((e) => e.text || "").join(" ").toUpperCase();
  const langs = [];
  if (/VF|VFF|VFQ|FRENCH/.test(badge)) langs.push("VF");
  if (/VOSTFR|VOST/.test(badge)) langs.push("VOSTFR");
  if (langs.length === 0) langs.push("VF");

  const isSeries =
    fullUrl.indexOf("/s-tv/") >= 0 ||
    fullUrl.indexOf("/animation-serie-/") >= 0 ||
    fullUrl.indexOf("/k-drama-/") >= 0 ||
    card.first(".s-ep") != null ||
    SEASON_NUM_RE.test(title);

  let type = fallbackType;
  if (fullUrl.indexOf("/animation-serie-/") >= 0) type = "ANIME";
  else if (isSeries) type = "SERIES";

  const yearText = card.select(".short-year, .Year, .film-ripz, .short-info").map((e) => e.text || "").join(" ");
  const ym = YEAR_RE.exec(yearText);

  return {
    id: newsId,
    title: title,
    url: base + "/index.php?newsid=" + newsId,
    posterUrl: poster,
    type: type,
    year: ym ? parseInt(ym[1], 10) : null,
    audioLangs: langs,
  };
}

async function getMainPage(page, category) {
  const base = await getBase();
  const p = Math.max(1, page || 1);
  const path = pathOfCategory(category);
  const fallbackType = defaultTypeOf(category);
  const pageUrl = p <= 1 ? base + path + "/" : base + path + "/page/" + p + "/";

  const res = await ES.http.getFull(pageUrl, base + "/");
  const body = res.body || "";
  if ((res.code === 403 || res.code === 503) && /cf-turnstile|Just a moment/i.test(body)) {
    ES.log("French-Stream : mur Cloudflare sur " + pageUrl);
    return { items: [], page: p, hasNextPage: false };
  }

  const doc = ES.doc(body, base);
  const items = doc
    .select("div.short")
    .map((c) => parseShortCard(c, base, fallbackType))
    .filter((it) => it);

  return { items: items, page: p, hasNextPage: items.length >= 18 };
}

// ---------------------------------------------------------------------
// 3. Recherche
// ---------------------------------------------------------------------

async function search(query, page, filters) {
  const trimmed = String(query || "").trim();
  const p = Math.max(1, page || 1);
  const wanted = (filters && filters.types) || [];

  if (!trimmed) {
    let cat = "films";
    if (wanted.indexOf("SERIES") >= 0) cat = "series";
    else if (wanted.indexOf("ANIME") >= 0) cat = "animation";
    return await getMainPage(p, cat);
  }

  const base = await getBase();
  const body = await ES.http.postForm(
    base + "/index.php",
    {
      do: "search",
      subaction: "search",
      story: trimmed,
      search_start: String(p),
      full_search: "0",
      result_from: String((p - 1) * 18 + 1),
    },
    base + "/"
  );

  let items = ES.doc(body || "", base)
    .select("div.short")
    .map((c) => parseShortCard(c, base, "MOVIE"))
    .filter((it) => it);

  // Repli : la recherche instantanee en AJAX, quand DLE ne rend aucune carte.
  if (items.length === 0 && p === 1) {
    let ajax = "";
    try {
      ajax = await ES.http.postForm(
        base + "/engine/ajax/search.php",
        { query: trimmed },
        base + "/",
        { "X-Requested-With": "XMLHttpRequest" }
      );
    } catch (e) {
      ajax = "";
    }
    if (ajax) {
      const seen = {};
      items = ES.doc(ajax, base)
        .select("a[href]")
        .map((a) => {
          const href = a.attr("href") || "";
          const m = NEWSID_RE.exec(href);
          if (!m) return null;
          const nid = m[1];
          if (seen[nid]) return null;
          seen[nid] = true;
          const head = a.first(".searchheading") || a.first(".title") || a.first("span");
          const title = ((head && head.text) || a.text || "").trim();
          if (!title) return null;
          const img = a.first("img");
          const low = (title + " " + href).toLowerCase();
          const ym = YEAR_RE.exec(title);
          return {
            id: nid,
            title: title,
            url: base + "/index.php?newsid=" + nid,
            posterUrl: img ? normalizeUrl(img.attr("data-src") || img.attr("src"), base) : null,
            type: low.indexOf("/s-tv/") >= 0 || /saison|série/.test(low) ? "SERIES" : "MOVIE",
            year: ym ? parseInt(ym[1], 10) : null,
          };
        })
        .filter((it) => it);
    }
  }

  if (wanted.length > 0) items = items.filter((it) => wanted.indexOf(it.type) >= 0);
  return { items: items, page: p, hasNextPage: items.length >= 18 };
}

// ---------------------------------------------------------------------
// 4. Charge utile d'episode
// ---------------------------------------------------------------------

/**
 * `langPlayers` : { "<langue>": { "<hebergeur>": "<url>" } }.
 * Encode en hexadecimal pour transiter dans `Episode.data`.
 */
function encodeEpisodeData(referer, primaryLang, langPlayers) {
  return ES.hex.encode(
    JSON.stringify({ referer: referer, lang: primaryLang, players: langPlayers })
  );
}

// ---------------------------------------------------------------------
// 5. Fiche
// ---------------------------------------------------------------------

async function load(url) {
  const base = await getBase();
  const m = NEWSID_RE.exec(String(url || ""));
  const newsId = m ? m[1] : String(url || "").replace(/\D+/g, "");
  if (!newsId) return null;

  const pageUrl = base + "/index.php?newsid=" + newsId;
  const res = await ES.http.getFull(pageUrl, base + "/");
  const body = res.body || "";
  if (!body) return null;
  const doc = ES.doc(body, base);

  const isSeries = doc.first("#serie-data") != null;
  return isSeries
    ? await loadSeries(base, newsId, pageUrl, doc)
    : await loadMovie(base, newsId, pageUrl, doc);
}

function textOf(doc, css) {
  const el = doc.first(css);
  return el && el.text ? el.text.trim() : "";
}

async function loadMovie(base, newsId, pageUrl, doc) {
  const filmData = doc.first("#film-data");
  const attr = (n) => (filmData ? (filmData.attr(n) || "").trim() : "");

  const title = attr("data-title") || textOf(doc, "h1#s-title") || textOf(doc, "h1") || "Film #" + newsId;
  const synopsis = attr("data-synopsis") || textOf(doc, "#s-desc") || textOf(doc, ".f-desc");

  let posterUrl = normalizeUrl(attr("data-affiche") || attr("data-poster"), base);
  if (!posterUrl) {
    const img = doc.first("#s-poster img") || doc.first(".fposter img");
    if (img) posterUrl = normalizeUrl(img.attr("data-src") || img.attr("src"), base);
  }

  let genres = doc.select(".facts .genres a").map((e) => (e.text || "").trim()).filter((g) => g.length > 1);
  if (genres.length === 0) {
    genres = attr("data-genre").split(/[,/]/).map((g) => g.trim()).filter((g) => g.length > 1);
  }

  const yearStr = textOf(doc, ".release_date") || attr("data-release") || textOf(doc, "#s-list");
  const ym = YEAR_RE.exec(yearStr);
  const durationMin = parseDurationMinutes(textOf(doc, ".facts .runtime") || attr("data-duration"));

  // Les lecteurs vivent dans l'API, pas dans la page.
  let api = {};
  try {
    const raw = await ES.http.get(
      base + "/engine/ajax/film_api.php?id=" + newsId,
      pageUrl,
      { "X-Requested-With": "XMLHttpRequest" }
    );
    api = JSON.parse(raw || "{}");
  } catch (e) {
    api = {};
  }
  const meta = api.meta || {};
  const players = api.players || {};

  // L'API classe par hebergeur puis par langue ; l'application veut
  // l'inverse. On transpose.
  const langPlayers = {};
  const servers = {};
  const langs = [];
  for (const hostKey in players) {
    const byLang = players[hostKey];
    if (!byLang || typeof byLang !== "object") continue;
    const taken = {};
    for (const specific of ["vff", "vfq", "vostfr", "vo"]) {
      const u = unwrapFsProtect(byLang[specific]);
      if (!usableUrl(u)) continue;
      taken[u] = true;
      (langPlayers[specific] = langPlayers[specific] || {})[hostKey] = u;
      servers[hostKey] = serverDisplayName(hostKey);
      const al = audioLangOf(specific);
      if (langs.indexOf(al) < 0) langs.push(al);
    }
    const def = unwrapFsProtect(byLang["default"]);
    if (usableUrl(def) && !taken[def]) {
      (langPlayers["vf"] = langPlayers["vf"] || {})[hostKey] = def;
      servers[hostKey] = serverDisplayName(hostKey);
      if (langs.indexOf("VF") < 0) langs.push("VF");
    }
  }

  // Un film = un « episode » par langue disponible, pour que les puces
  // VF / VOSTFR de la fiche restent propres.
  const episodes = [];
  let n = 1;
  for (const langKey in langPlayers) {
    const o = {};
    o[langKey] = langPlayers[langKey];
    episodes.push({
      id: "film_" + newsId + "_" + langKey,
      number: n++,
      season: 1,
      title: title + " [" + langKey.toUpperCase() + "]",
      data: encodeEpisodeData(pageUrl, langKey, o),
    });
  }

  const externalIds = {};
  const tagz = String(meta.tagz || attr("data-tagz") || "");
  const tm = /f-(\d+)/.exec(tagz);
  if (tm) externalIds.tmdb = tm[1];

  return {
    id: newsId,
    url: pageUrl,
    title: title,
    posterUrl: normalizeUrl(meta.affiche, base) || posterUrl,
    bannerUrl: normalizeUrl(meta.affiche2 || attr("data-affiche2"), base),
    synopsis: synopsis,
    genres: genres,
    type: "MOVIE",
    year: ym ? parseInt(ym[1], 10) : null,
    durationMin: durationMin,
    trailerUrl: normalizeYoutubeUrl(meta.trailer || attr("data-trailer")),
    status: "COMPLETED",
    externalIds: externalIds,
    characters: await fetchCast(base, newsId, pageUrl, false),
    servers: Object.keys(servers).map((k) => ({ id: k, name: servers[k] })),
    audioLangs: langs,
    episodes: episodes,
  };
}

/** Les episodes d'une saison vivent dans un fichier JS statique. */
function parseSeriesJs(rawJson, seasonNum, seasonNewsId, referer, servers, langs) {
  let root;
  try {
    root = JSON.parse(rawJson || "{}");
  } catch (e) {
    return [];
  }
  const info = root.info || {};
  const byEpisode = {};

  for (const langKey of ["vf", "vff", "vfq", "vostfr", "vo"]) {
    const langMap = root[langKey];
    if (!langMap || typeof langMap !== "object") continue;
    for (const epKey in langMap) {
      const epNum = parseInt(epKey, 10);
      if (!epNum && epNum !== 0) continue;
      const hosts = langMap[epKey];
      if (!hosts || typeof hosts !== "object") continue;
      const clean = {};
      let any = false;
      for (const hostKey in hosts) {
        const u = unwrapFsProtect(hosts[hostKey]);
        if (!usableUrl(u)) continue;
        clean[hostKey] = u;
        any = true;
        servers[hostKey] = serverDisplayName(hostKey);
        const al = audioLangOf(langKey);
        if (langs.indexOf(al) < 0) langs.push(al);
      }
      if (any) {
        byEpisode[epNum] = byEpisode[epNum] || {};
        byEpisode[epNum][langKey] = clean;
      }
    }
  }

  const episodes = [];
  for (const epNum of Object.keys(byEpisode).map(Number).sort((a, b) => a - b)) {
    const meta = info[String(epNum)] || {};
    const epTitle = String(meta.title || "").trim();
    const thumb = String(meta.poster || "").trim();
    for (const langKey in byEpisode[epNum]) {
      const o = {};
      o[langKey] = byEpisode[epNum][langKey];
      let label = "Épisode " + epNum;
      if (epTitle && epTitle.toLowerCase() !== "episode " + epNum) label += " — " + epTitle;
      label += " [" + langKey.toUpperCase() + "]";
      episodes.push({
        id: "ep_" + seasonNewsId + "_s" + seasonNum + "_e" + epNum + "_" + langKey,
        number: epNum,
        season: seasonNum,
        title: label,
        thumbnailUrl: thumb.startsWith("http") ? thumb : null,
        data: encodeEpisodeData(referer, langKey, o),
      });
    }
  }
  return episodes;
}

async function loadSeries(base, newsId, pageUrl, doc) {
  const sd = doc.first("#serie-data");
  const sub = (css) => {
    const el = sd ? sd.first(css) : null;
    return el && el.text ? el.text.trim() : "";
  };

  const rawTitle = sub(".sd-title") || textOf(doc, "h1#s-title") || textOf(doc, "h1") || "Série #" + newsId;
  const title = rawTitle.replace(/\s*-\s*Saison\s*\d+.*$/i, "").trim() || rawTitle;
  const synopsis = sub(".sd-synopsis") || textOf(doc, ".fdesc p") || textOf(doc, "#s-desc");

  // Beaucoup de fiches de serie n'ont pas de `.sd-poster` : `.sd-affiche`
  // porte alors l'affiche TMDB, qui vaut mieux que la vignette de la page.
  let posterUrl = normalizeUrl(sub(".sd-poster") || sub(".sd-affiche"), base);
  if (!posterUrl) {
    const img = doc.first("#s-poster img") || doc.first(".fposter img");
    if (img) posterUrl = normalizeUrl(img.attr("data-src") || img.attr("src"), base);
  }

  const tagz = sub(".sd-tagz");
  const externalIds = {};
  const tm = /s-(\d+)/.exec(tagz);
  if (tm) externalIds.tmdb = tm[1];

  const genres = (sub(".sd-genres") || textOf(doc, ".facts .genres"))
    .split(/[,/]/).map((g) => g.trim()).filter((g) => g.length > 1);
  const ym = YEAR_RE.exec(sub(".sd-year") || textOf(doc, ".release_date"));

  // Toutes les saisons, y compris celle de la page courante.
  const sm = SEASON_NUM_RE.exec(rawTitle);
  const currentNum = sm ? parseInt(sm[1], 10) : 1;
  const targets = {};
  targets[currentNum] = { num: currentNum, id: newsId };

  if (tagz) {
    try {
      const raw = await ES.http.get(
        base + "/engine/ajax/get_seasons.php?serie_tag=" + encodeURIComponent(tagz) + "&news_id=" + newsId,
        pageUrl,
        { "X-Requested-With": "XMLHttpRequest" }
      );
      const arr = JSON.parse(raw || "[]");
      if (Array.isArray(arr)) {
        for (const it of arr) {
          if (!it || !it.id) continue;
          const t = String(it.title || "");
          const n = parseInt(it.saison, 10) || (SEASON_NUM_RE.exec(t) ? parseInt(SEASON_NUM_RE.exec(t)[1], 10) : null);
          const num = n || Object.keys(targets).length + 1;
          if (!targets[num]) targets[num] = { num: num, id: String(it.id) };
        }
      }
    } catch (e) {
      // une seule saison : la page courante suffit
    }
  }

  const servers = {};
  const langs = [];
  let episodes = [];
  for (const key of Object.keys(targets).map(Number).sort((a, b) => a - b)) {
    const t = targets[key];
    try {
      const js = await ES.http.get(base + "/static/series/" + t.id + ".js", pageUrl);
      episodes = episodes.concat(
        parseSeriesJs(js, t.num, t.id, base + "/index.php?newsid=" + t.id, servers, langs)
      );
    } catch (e) {
      ES.log("French-Stream : saison " + t.num + " illisible");
    }
  }

  const qual = (textOf(doc, ".short-meta.short-qual") || "").toLowerCase();

  return {
    id: newsId,
    url: pageUrl,
    title: title,
    posterUrl: posterUrl,
    bannerUrl: normalizeUrl(sub(".sd-affiche"), base),
    synopsis: synopsis,
    genres: genres,
    type: "SERIES",
    year: ym ? parseInt(ym[1], 10) : null,
    trailerUrl: normalizeYoutubeUrl(sub(".sd-trailer")),
    status: qual.indexOf("termin") >= 0 ? "COMPLETED" : "ONGOING",
    externalIds: externalIds,
    episodeCount: episodes.length,
    characters: await fetchCast(base, newsId, pageUrl, true),
    servers: Object.keys(servers).map((k) => ({ id: k, name: servers[k] })),
    audioLangs: langs,
    episodes: episodes,
  };
}

/** Casting : `/engine/ajax/cast.php?id=<newsid>[&t=tv]`. */
async function fetchCast(base, newsId, referer, isTv) {
  try {
    const raw = await ES.http.get(
      base + "/engine/ajax/cast.php?id=" + newsId + (isTv ? "&t=tv" : ""),
      referer,
      { "X-Requested-With": "XMLHttpRequest" }
    );
    const trimmed = String(raw || "").trim();
    if (!trimmed) return [];

    // Le point d'entree rend tantot du JSON, tantot un fragment HTML.
    if (trimmed.charAt(0) === "{" || trimmed.charAt(0) === "[") {
      const data = JSON.parse(trimmed);
      const list = Array.isArray(data) ? data : data.cast || data.actors || [];
      return list
        .map((p) => ({
          name: String((p && (p.name || p.actor)) || "").trim(),
          role: String((p && (p.role || p.character)) || "").trim() || null,
          imageUrl: normalizeUrl((p && (p.photo || p.image)) || "", base),
        }))
        .filter((p) => p.name)
        .slice(0, 20);
    }
    return ES.doc(trimmed, base)
      .select(".cast-item, .actor, li")
      .map((el) => {
        const nameEl = el.first(".cast-name") || el.first(".name") || el.first("span");
        const img = el.first("img");
        const name = ((nameEl && nameEl.text) || el.text || "").trim();
        if (!name) return null;
        const roleEl = el.first(".cast-role") || el.first(".role");
        return {
          name: name,
          role: roleEl && roleEl.text ? roleEl.text.trim() : null,
          imageUrl: img ? normalizeUrl(img.attr("data-src") || img.attr("src"), base) : null,
        };
      })
      .filter((p) => p)
      .slice(0, 20);
  } catch (e) {
    return [];
  }
}

// ---------------------------------------------------------------------
// 6. Lecture
// ---------------------------------------------------------------------

async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);
  let obj;
  try {
    obj = JSON.parse(ES.hex.decode(req.data || ""));
  } catch (e) {
    ES.log("French-Stream : charge utile d'episode illisible");
    return [];
  }

  const referer = obj.referer || (await getBase()) + "/";
  const players = obj.players || {};
  const preferred = String(req.preferredServer || "").toLowerCase();

  // Une tache par couple (langue, hebergeur).
  let tasks = [];
  for (const langKey in players) {
    const hosts = players[langKey];
    for (const hostKey in hosts) {
      tasks.push({
        lang: langKey,
        host: hostKey,
        url: unwrapFsProtect(hosts[hostKey]),
      });
    }
  }
  tasks = tasks.filter((t) => usableUrl(t.url));
  if (tasks.length === 0) return [];

  // Le serveur choisi par l'utilisateur passe devant.
  if (preferred) {
    tasks.sort((a, b) => {
      const av = a.host.toLowerCase() === preferred ? 0 : 1;
      const bv = b.host.toLowerCase() === preferred ? 0 : 1;
      return av - bv;
    });
  }

  const out = [];
  for (const t of tasks) {
    let links = [];
    try {
      links = (await ES.resolveAll(t.url, referer)) || [];
    } catch (e) {
      links = [];
    }
    for (const l of links) {
      if (!l || !l.url) continue;
      out.push({
        url: l.url,
        streamType: l.streamType || "HLS",
        quality: l.quality || "UNKNOWN",
        server: serverDisplayName(t.host) + " · " + t.lang.toUpperCase(),
        headers: l.headers || { Referer: referer },
        subtitles: l.subtitles || [],
        audioLang: audioLangOf(t.lang),
      });
    }
  }
  return out;
}

// ---------------------------------------------------------------------
// 7. Reglages
// ---------------------------------------------------------------------

async function settings() {
  return [
    {
      key: "mirror_url",
      title: "Miroir personnalisé",
      summary: "Laisser vide pour la détection automatique (" + DEFAULT_MIRROR + ")",
      type: "TEXT",
      value: "",
    },
    {
      key: "hidden_catalogs", title: "Catalogues masqués",
      summary: "Choisir les rubriques à ne pas afficher",
      type: "MULTI_LIST", defaultValue: "",
      options: FRENCHSTREAM_CATALOGS.map((catalog) => catalog.title), category: "Catalogues",
    }
  ];
}
