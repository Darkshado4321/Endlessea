// @manifest {"id":"dev.endlesssea.ext.wiflix","name":"Wiflix","version":13,"versionName":"2.0.1","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films et series en VF et VOSTFR depuis Wiflix (Flemmix)","en":"Movies and series in French from Wiflix (Flemmix)"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/wiflix.png","sourceUrl":"https://flemmix.bio"}

// =====================================================================
// Wiflix / Flemmix — portage en script de WiflixExtension.kt
//
// Particularite de cette source : les adresses d'hebergeur ne sont pas
// dans la page. Chaque lecteur n'expose qu'un jeton `data-v="fx1_…"`,
// echange contre l'adresse reelle par un POST signe sur
// `/ajax_player.php`. La signature se calcule a partir d'un secret
// cache dans un tableau XOR en haut de page :
//
//   var _a=[..],_m=51,_in=1995,_mu=39
//   chaque octet XOR _m  ->  "<cle>|<sel>"
//   h = _in ; pour chaque caractere de "<jeton>|<cle>|<sel>" :
//       h = ((h * _mu) + code) & 0x7fffffff
//   signature = les 8 derniers chiffres hexadecimaux de h
//
// Verifie en direct : la chaine rend bien {"u":"https://vidara.to/e/…"}.
// =====================================================================

const DEFAULT_BASE = "https://flemmix.bio";
const FALLBACK_BASES = ["https://flemmix.land", "https://flemmix.upns.pro"];

const FX_OBF_RE = /_a\s*=\s*\[([0-9,\s]+)]\s*,\s*_m\s*=\s*(\d+)\s*,\s*_in\s*=\s*(\d+)\s*,\s*_mu\s*=\s*(\d+)/;
const FX_K_RE = /fxK\s*[:=]\s*["']([^"']+)["']/;
const H_CHECK_RE = /document\.cookie\s*=\s*["']([^"'=]+)=["']\s*\+\s*\((\d+)\s*\+\s*(\d+)\)/;
const EP_CLASS_RE = /^ep(\d+)(vf|vs)$/i;
const SEASON_RE = /saison[-_\s]*(\d+)/i;
const YEAR_RE = /\b(19\d{2}|20\d{2})\b/;

let resolvedBase = null;

async function getBase() {
  const custom = String(setting("mirror_url", "") || "").trim().replace(/\/+$/, "");
  if (/^https:\/\//i.test(custom)) return custom;
  if (resolvedBase) return resolvedBase;

  for (const b of [DEFAULT_BASE].concat(FALLBACK_BASES)) {
    try {
      const res = await ES.http.getFull(b + "/", b + "/");
      // Un miroir redirige vers une page d'attente de quelques kilo-octets :
      // seul un vrai catalogue depasse les 50 Ko.
      if (res.code >= 200 && res.code < 400 && (res.body || "").length > 50000) {
        resolvedBase = b;
        return b;
      }
    } catch (e) {
      // miroir muet
    }
  }
  resolvedBase = DEFAULT_BASE;
  return DEFAULT_BASE;
}

function normalizeUrl(raw, base) {
  const s = String(raw || "").trim();
  if (!s || s.startsWith("data:")) return null;
  if (/^https?:\/\//i.test(s)) return s;
  if (s.startsWith("//")) return "https:" + s;
  return base + "/" + s.replace(/^\/+/, "");
}

// ---------------------------------------------------------------------
// Secret de signature
// ---------------------------------------------------------------------

function parseFxSecret(html) {
  const m = FX_OBF_RE.exec(String(html || ""));
  if (!m) return null;
  const xor = parseInt(m[2], 10);
  if (isNaN(xor)) return null;
  let decoded = "";
  for (const part of m[1].split(",")) {
    const n = parseInt(part.trim(), 10);
    if (!isNaN(n)) decoded += String.fromCharCode(n ^ xor);
  }
  const parts = decoded.split("|");
  if (!parts[0]) return null;
  return {
    key: parts[0],
    salt: parts[1] || "",
    init: parseInt(m[3], 10) || 0,
    mul: parseInt(m[4], 10) || 0,
  };
}

/**
 * Le hachage reste sous 2^31 a chaque tour, donc les nombres restent
 * exacts en virgule flottante : pas besoin de BigInt.
 */
function fxSign(token, key, salt, init, mul) {
  let h = init;
  const s = token + "|" + key + "|" + salt;
  for (let i = 0; i < s.length; i++) {
    h = ((h * mul) + s.charCodeAt(i)) % 0x80000000;
  }
  return ("00000000" + h.toString(16)).slice(-8);
}

/** Le site exige un cookie calcule en JavaScript dans la page. */
function buildCookieHeader(html) {
  const m = H_CHECK_RE.exec(String(html || ""));
  if (m) {
    const sum = (parseInt(m[2], 10) || 0) + (parseInt(m[3], 10) || 0);
    return m[1] + "=" + sum;
  }
  return "h_check=25";
}

/** Le nom d'hebergeur est cache en base64 dans `data-n`. */
function decodeHostSpan(span) {
  if (!span) return "Lecteur";
  const b64 = (span.attr("data-n") || "").trim();
  if (b64) {
    try {
      const d = atob(b64).trim();
      if (d) return d;
    } catch (e) {
      // base64 invalide : on retombe sur le texte visible
    }
  }
  return (span.text || "").trim() || "Lecteur";
}

// ---------------------------------------------------------------------
// Rubriques
// ---------------------------------------------------------------------

async function categories() {
  return [
    { key: "films", title: "Films — Nouveautés" },
    { key: "series", title: "Séries — Nouveautés" },
    { key: "exclue", title: "Films exclus" },
    { key: "action", title: "Action" },
    { key: "animation", title: "Animation" },
    { key: "science-fiction", title: "Science-fiction" },
    { key: "thriller", title: "Thriller" },
    { key: "comedie", title: "Comédie" },
  ];
}

function pathOfCategory(category) {
  switch (category) {
    case "series": return "/serie-en-streaming/";
    case "exclue": return "/film-en-streaming/exclue/";
    case "action": return "/film-en-streaming/action/";
    case "animation": return "/film-en-streaming/animation/";
    case "science-fiction": return "/film-en-streaming/science-fiction/";
    case "thriller": return "/film-en-streaming/thriller/";
    case "comedie": return "/film-en-streaming/comedie/";
    default: return "/film-en-streaming/";
  }
}

function parseCards(doc, base) {
  const seen = {};
  const out = [];
  for (const card of doc.select("div.mov")) {
    const linkEl = card.first("a.mov-t[href]") || card.first(".mov-mask[data-link]");
    if (!linkEl) continue;
    const href = (linkEl.attr("href") || linkEl.attr("data-link") || "").trim();
    if (!href) continue;
    const full = normalizeUrl(href, base);
    if (!full || seen[full]) continue;
    seen[full] = true;

    const title = (linkEl.text || "").trim() || (linkEl.attr("title") || "").trim();
    if (!title) continue;

    const img = card.first("img");
    const poster = img ? normalizeUrl(img.attr("data-src") || img.attr("src"), base) : null;

    const text = (card.text || "");
    const ym = YEAR_RE.exec(text);
    const isSeries = full.indexOf("/serie-en-streaming/") >= 0 || SEASON_RE.test(title);

    const langs = [];
    const up = text.toUpperCase();
    if (up.indexOf("VOSTFR") >= 0 || up.indexOf("VOST") >= 0) langs.push("VOSTFR");
    if (up.indexOf("VF") >= 0 || up.indexOf("FRENCH") >= 0) langs.push("VF");
    if (langs.length === 0) langs.push("VF");

    out.push({
      id: full,
      title: title,
      url: full,
      posterUrl: poster,
      type: isSeries ? "SERIES" : "MOVIE",
      year: ym ? parseInt(ym[1], 10) : null,
      audioLangs: langs,
    });
  }
  return out;
}

async function getMainPage(page, category) {
  const base = await getBase();
  const p = Math.max(1, page || 1);
  const path = pathOfCategory(category);
  const url = p === 1 ? base + path : base + path + "page/" + p + "/";

  const body = await ES.http.get(url, base + "/");
  const items = parseCards(ES.doc(body || "", base), base);
  return { items: items, page: p, hasNextPage: items.length >= 16 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  const p = Math.max(1, page || 1);
  const wanted = (filters && filters.types) || [];

  if (!q) {
    return await getMainPage(p, wanted.indexOf("SERIES") >= 0 ? "series" : "films");
  }

  const base = await getBase();
  // La recherche exige le cookie calcule par la page d'accueil.
  const home = await ES.http.getFull(base + "/", base + "/");
  const cookie = buildCookieHeader(home.body || "");

  const form = { do: "search", subaction: "search", story: q };
  if (p > 1) {
    form.search_start = String(p);
    form.full_search = "0";
    form.result_from = String((p - 1) * 20 + 1);
  }

  let body = "";
  try {
    body = await ES.http.postForm(base + "/index.php?do=search", form, base + "/", { Cookie: cookie });
  } catch (e) {
    body = "";
  }

  let items = parseCards(ES.doc(body || "", base), base);
  if (wanted.length > 0) items = items.filter((it) => wanted.indexOf(it.type) >= 0);
  return { items: items, page: p, hasNextPage: items.length >= 18 };
}

// ---------------------------------------------------------------------
// Fiche
// ---------------------------------------------------------------------

function encodeTokens(pageUrl, lang, epNum, season, isSeries, tokens) {
  return ES.hex.encode(
    JSON.stringify({
      pageUrl: pageUrl,
      lang: lang,
      ep: epNum,
      season: season,
      isSeries: isSeries,
      tokens: tokens,
    })
  );
}

/** Lit une ligne « Label : valeur » du bloc d'informations. */
function readMovLine(doc, labelPart) {
  const needle = labelPart.toLowerCase();
  for (const li of doc.select("ul.mov-list li")) {
    const label = li.first(".mov-label");
    if (label && (label.text || "").toLowerCase().indexOf(needle) >= 0) {
      return li.first(".mov-desc");
    }
  }
  return null;
}

async function load(url) {
  const base = await getBase();
  const pageUrl = normalizeUrl(url, base);
  if (!pageUrl) return null;

  const res = await ES.http.getFull(pageUrl, base + "/");
  const body = res.body || "";
  if (!body) return null;
  const doc = ES.doc(body, base);

  const secret = parseFxSecret(body);
  const fxK = (secret && secret.key) || (FX_K_RE.exec(body) ? FX_K_RE.exec(body)[1] : "");

  const title =
    (doc.first("h1[itemprop=name]") || doc.first("header.full-title h1") || doc.first("h1") || {}).text || "";
  const h1Title = String(title).trim() || "Titre inconnu";
  const isSeries = pageUrl.indexOf("/serie-en-streaming/") >= 0 || doc.first(".hostsblock") != null;

  const posterEl = doc.first("#posterimg") || doc.first(".mov-img img");
  const poster = posterEl ? normalizeUrl(posterEl.attr("data-src") || posterEl.attr("src"), base) : null;

  const origEl = readMovLine(doc, "titre original");
  const yearEl = readMovLine(doc, "date de sortie");
  const genreEl = readMovLine(doc, "genre");
  const actorEl = readMovLine(doc, "acteurs");

  const ym = YEAR_RE.exec((yearEl && yearEl.text) || "");
  const genres = genreEl
    ? genreEl.select("a").map((a) => (a.text || "").trim())
        .filter((g) => g && g.toLowerCase() !== "film" && g.toLowerCase() !== "série")
    : [];
  const characters = actorEl
    ? actorEl.select("a").map((a) => ({ name: (a.text || "").trim(), role: "Acteur" })).filter((c) => c.name)
    : [];

  const descEl = doc.first(".mov-desc-text") || doc.first("[itemprop=description]");
  const synopsis = descEl && descEl.text ? descEl.text.trim() : "";

  // ---- Jetons de lecteur ------------------------------------------
  const linkstab = doc.first(".tabs-sel.linkstab");
  const vfTokens = [];
  const vostfrTokens = [];
  if (linkstab) {
    for (const a of linkstab.select("a[data-v]")) {
      const v = (a.attr("data-v") || "").trim();
      if (!v) continue;
      vfTokens.push({ h: decodeHostSpan(a.first("span")), v: v });
    }
    for (const a of linkstab.select(".vostfr-links a[data-v]")) {
      const v = (a.attr("data-v") || "").trim();
      if (!v) continue;
      vostfrTokens.push({ h: decodeHostSpan(a.first("span")), v: v });
    }
  }

  const servers = {};
  const langs = [];
  const episodes = [];

  const addServers = (list) => {
    for (const t of list) servers[t.h.toLowerCase()] = t.h;
  };

  if (!isSeries) {
    if (vfTokens.length > 0) {
      langs.push("VF");
      addServers(vfTokens);
      episodes.push({
        id: pageUrl + "#vf",
        number: 1,
        season: 1,
        title: h1Title + " [VF]",
        data: encodeTokens(pageUrl, "VF", 1, 1, false, vfTokens),
      });
    }
    if (vostfrTokens.length > 0) {
      langs.push("VOSTFR");
      addServers(vostfrTokens);
      episodes.push({
        id: pageUrl + "#vostfr",
        number: episodes.length + 1,
        season: 1,
        title: h1Title + " [VOSTFR]",
        data: encodeTokens(pageUrl, "VOSTFR", 1, 1, false, vostfrTokens),
      });
    }
  } else {
    // Series : un bloc par episode, classe `ep<N>vf` ou `ep<N>vs`.
    const sm = SEASON_RE.exec(h1Title);
    const season = sm ? parseInt(sm[1], 10) : 1;

    for (const epDiv of doc.select(".hostsblock div[class]")) {
      const cls = String(epDiv.attr("class") || "").trim();
      const em = EP_CLASS_RE.exec(cls);
      if (!em) continue;
      const epNum = parseInt(em[1], 10);
      const lang = em[2].toLowerCase() === "vs" ? "VOSTFR" : "VF";

      const tokens = [];
      for (const a of epDiv.select("a[data-v]")) {
        const v = (a.attr("data-v") || "").trim();
        if (!v) continue;
        tokens.push({ h: decodeHostSpan(a.first("span")), v: v });
      }
      if (tokens.length === 0) continue;

      addServers(tokens);
      if (langs.indexOf(lang) < 0) langs.push(lang);
      episodes.push({
        id: pageUrl + "#" + cls,
        number: epNum,
        season: season,
        title: "Épisode " + epNum + " [" + lang + "]",
        data: encodeTokens(pageUrl, lang, epNum, season, true, tokens),
      });
    }
    episodes.sort((a, b) => (a.number - b.number) || (a.title < b.title ? -1 : 1));
  }

  return {
    id: pageUrl,
    url: pageUrl,
    title: h1Title,
    posterUrl: poster,
    synopsis: synopsis,
    genres: genres,
    type: isSeries ? "SERIES" : "MOVIE",
    year: ym ? parseInt(ym[1], 10) : null,
    status: isSeries ? "ONGOING" : "COMPLETED",
    characters: characters,
    servers: Object.keys(servers).map((k) => ({ id: k, name: servers[k] })),
    audioLangs: langs,
    episodeCount: episodes.length,
    episodes: episodes,
    // Le secret ne vaut que pour cette page : on le transporte avec les
    // jetons plutot que de relire la page au moment de lire.
    externalIds: fxK ? { fxk: fxK } : {},
  };
}

// ---------------------------------------------------------------------
// Lecture
// ---------------------------------------------------------------------

/** Echange un jeton `fx1_…` contre l'adresse reelle de l'hebergeur. */
async function resolveToken(base, pageUrl, cookie, secret, token) {
  if (/^https?:\/\//i.test(token)) return token;
  if (!secret || !secret.key) return null;

  // L'ordre des champs compte : le serveur verifie la signature sur
  // « jeton|cle|sel » et refuse un corps reordonne.
  const form = { v: token, k: secret.key, b: "1" };
  if (secret.mul > 0) {
    form.s = fxSign(token, secret.key, secret.salt, secret.init, secret.mul);
    form.t = "1";
  }

  try {
    const raw = await ES.http.postForm(base + "/ajax_player.php", form, pageUrl, {
      Cookie: cookie,
      "X-Requested-With": "XMLHttpRequest",
    });
    const obj = JSON.parse(raw || "{}");
    const u = String(obj.u || "");
    return /^https?:\/\//i.test(u) ? u : null;
  } catch (e) {
    return null;
  }
}

async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);
  let obj;
  try {
    obj = JSON.parse(ES.hex.decode(req.data || ""));
  } catch (e) {
    ES.log("Wiflix : charge utile d'episode illisible");
    return [];
  }

  const base = await getBase();
  const pageUrl = obj.pageUrl;
  const tokens = obj.tokens || [];
  if (!pageUrl || tokens.length === 0) return [];

  // Le secret et le cookie changent a chaque chargement : on relit la page.
  const res = await ES.http.getFull(pageUrl, base + "/");
  const body = res.body || "";
  const secret = parseFxSecret(body);
  const cookie = buildCookieHeader(body);
  if (!secret) {
    ES.log("Wiflix : secret de signature introuvable sur " + pageUrl);
    return [];
  }

  const audioLang = /vostfr/i.test(obj.lang || "") ? "VOSTFR" : "VF";
  const preferred = String(req.preferredServer || "").toLowerCase();
  const ordered = tokens.slice().sort((a, b) => {
    const av = String(a.h || "").toLowerCase() === preferred ? 0 : 1;
    const bv = String(b.h || "").toLowerCase() === preferred ? 0 : 1;
    return av - bv;
  });

  const out = [];
  for (const t of ordered) {
    const embed = await resolveToken(base, pageUrl, cookie, secret, t.v);
    if (!embed) continue;
    let links = [];
    try {
      links = (await ES.resolveAll(embed, pageUrl)) || [];
    } catch (e) {
      links = [];
    }
    for (const l of links) {
      if (!l || !l.url) continue;
      out.push({
        url: l.url,
        streamType: l.streamType || "HLS",
        quality: l.quality || "UNKNOWN",
        server: (t.h || "Lecteur") + " · " + audioLang,
        headers: l.headers || { Referer: pageUrl },
        subtitles: l.subtitles || [],
        audioLang: audioLang,
      });
    }
  }
  return out;
}

async function settings() {
  return [
    {
      key: "mirror_url",
      title: "Miroir personnalisé",
      summary: "Laisser vide pour la détection automatique (" + DEFAULT_BASE + ")",
      type: "TEXT",
      value: "",
    },
  ];
}
