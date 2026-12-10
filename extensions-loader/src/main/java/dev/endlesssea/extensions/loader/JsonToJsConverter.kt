package dev.endlesssea.extensions.loader

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Convertit un provider déclaratif `.json` ([JsonProviderEngine.Rules]) en script
 * JavaScript autonome `.js` compatible avec [JsProviderEngine] (QuickJS + `dom()` + `http`).
 */
object JsonToJsConverter {
    private val lenientJson = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val compactJson = Json { encodeDefaults = true; explicitNulls = false }

    fun canConvert(rawJson: String): Boolean = runCatching {
        lenientJson.decodeFromString<JsonProviderEngine.Rules>(rawJson)
        true
    }.getOrDefault(false)

    fun convertRulesToJs(rawJson: String): String {
        val rules = lenientJson.decodeFromString<JsonProviderEngine.Rules>(rawJson)
        val m = rules.manifest
        val manifestObj = buildJsonObject {
            put("id", m.id)
            put("name", m.name)
            put("version", m.version)
            put("versionName", "${m.version}.0")
            put("apiVersion", m.apiVersion)
            put("languages", JsonArray(m.languages.map(::JsonPrimitive)))
            put("types", JsonArray(m.types.map(::JsonPrimitive)))
            m.iconUrl?.let { put("iconUrl", it) }
            put("nsfw", m.nsfw)
            put("permissions", JsonArray(m.permissions.map(::JsonPrimitive)))
            put(
                "capabilities",
                buildJsonObject {
                    put("search", rules.search != null || rules.catalog.isNotEmpty())
                    put("servers", !rules.links?.servers.isNullOrBlank())
                    put("subtitles", !rules.links?.subtitles.isNullOrBlank())
                    put("downloads", true)
                },
            )
        }
        val manifestLine = "// @manifest " + compactJson.encodeToString(manifestObj)

        val extractorsLine = if (rules.extractors.isNotEmpty()) {
            val arr = JsonArray(
                rules.extractors.map { ex ->
                    buildJsonObject {
                        put("name", ex.name)
                        put("mainUrl", ex.host)
                        put("hosts", JsonArray((listOf(ex.host) + ex.hosts).distinct().map(::JsonPrimitive)))
                        put("priority", ex.priority)
                        put("requiresReferer", ex.requiresReferer)
                    }
                },
            )
            "\n// @extractors " + compactJson.encodeToString(arr)
        } else ""

        val rulesJson = compactJson.encodeToString(rules)

        return buildString {
            appendLine(manifestLine)
            if (extractorsLine.isNotEmpty()) appendLine(extractorsLine.trimStart('\n'))
            appendLine("// Généré automatiquement depuis le module déclaratif JSON pour le moteur QuickJS.")
            appendLine("const RULES = $rulesJson;")
            appendLine()
            append(RUNTIME_TEMPLATE)
        }
    }

    private const val RUNTIME_TEMPLATE = """
const BASE = (RULES.manifest && RULES.manifest.baseUrl ? RULES.manifest.baseUrl : "").replace(/\/+$/, "");
const DEFAULT_HEADERS = (RULES.manifest && RULES.manifest.headers) ? RULES.manifest.headers : {};

function makeHeaders(referer, extra) {
  const h = Object.assign({}, DEFAULT_HEADERS, extra || {});
  if (referer && !Object.keys(h).some(k => k.toLowerCase() === "referer")) {
    h["Referer"] = referer;
  }
  return JSON.stringify(h);
}

function fillUrl(tpl, tokens) {
  let out = String(tpl || "").replace(/\{base\}/g, BASE);
  for (const k of Object.keys(tokens || {})) {
    out = out.replace(new RegExp("\\{" + k + "\\}", "g"), encodeURIComponent(String(tokens[k] || "")));
  }
  return out;
}

function selectChain(doc, chain) {
  if (!chain) return [];
  for (const part of String(chain).split("||")) {
    const sel = part.trim();
    if (!sel) continue;
    const found = doc.select(sel);
    if (found && found.length > 0) return found;
  }
  return [];
}

function firstFromEl(docHtml, baseUrl, chain) {
  if (!chain) return null;
  const d = dom(docHtml, baseUrl || BASE);
  for (const part of String(chain).split("||")) {
    const sel = part.trim();
    if (!sel) continue;
    const el = d.selectFirst(sel);
    if (el) return el;
  }
  return null;
}

function selectFirstChain(doc, chain) {
  if (!chain) return null;
  for (const part of String(chain).split("||")) {
    const sel = part.trim();
    if (!sel) continue;
    const el = doc.selectFirst(sel);
    if (el) return el;
  }
  return null;
}

function imgFromElement(el, doc, chain, baseUrl) {
  if (el && el.attrs) {
    const cands = [el.attrs["data-src"], el.attrs["data-lazy-src"], el.attrs["data-original"], el.attrs["data-url"], el.attrs["src"], el.src];
    for (const c of cands) {
      if (c && String(c).indexOf("data:image/gif") !== 0) {
        return html.absUrl(baseUrl || BASE, String(c));
      }
    }
  }
  if (doc && chain) {
    const imgEl = selectFirstChain(doc, chain);
    if (imgEl) return imgFromElement(imgEl, null, null, baseUrl);
  }
  return null;
}

function parseYear(txt) {
  const m = String(txt || "").match(/\b(19\d{2}|20\d{2})\b/);
  return m ? parseInt(m[1], 10) : null;
}

function parseRating(txt) {
  const m = String(txt || "").replace(",", ".").match(/\d+(?:\.\d+)?/);
  return m ? parseFloat(m[0]) : null;
}

function parseEpNum(txt, fallback) {
  const s = String(txt || "");
  const m1 = s.match(/(?:ep(?:isode)?|e|épisode|#)\s*(\d+(?:[.,]\d+)?)/i);
  if (m1) return parseFloat(m1[1].replace(",", "."));
  const m2 = s.match(/^\s*(\d+(?:[.,]\d+)?)\b/);
  return m2 ? parseFloat(m2[1].replace(",", ".")) : fallback;
}

function parseStatus(raw) {
  const s = String(raw || "").toLowerCase();
  if (s.includes("ongoing") || s.includes("en cours") || s.includes("airing")) return "ONGOING";
  if (s.includes("completed") || s.includes("termin") || s.includes("fini")) return "COMPLETED";
  if (s.includes("upcoming") || s.includes("annonc")) return "UPCOMING";
  if (s.includes("hiatus") || s.includes("pause")) return "HIATUS";
  if (s.includes("cancel") || s.includes("annul")) return "CANCELLED";
  return "UNKNOWN";
}

function parseItems(pageHtml, baseUrl, rule) {
  const d = dom(pageHtml, baseUrl);
  const els = selectChain(d, rule.items);
  const out = [];
  for (const el of els) {
    const inner = dom(el.html || "", baseUrl);
    const titleEl = selectFirstChain(inner, rule.title);
    const title = (titleEl && (titleEl.text || (titleEl.attrs && (titleEl.attrs.title || titleEl.attrs.alt)))) || "";
    if (!title.trim()) continue;
    let itemUrl = "";
    if (rule.itemUrl) {
      for (const tok of String(rule.itemUrl).split("||")) {
        const t = tok.trim();
        if (!t) continue;
        if (t.startsWith("@")) {
          const v = el.attrs && el.attrs[t.slice(1)];
          if (v) { itemUrl = html.absUrl(baseUrl, v); break; }
        } else {
          const c = inner.selectFirst(t);
          if (c && (c.href || c.src)) { itemUrl = html.absUrl(baseUrl, c.href || c.src); break; }
        }
      }
    }
    if (!itemUrl) {
      const a = inner.selectFirst("a[href]");
      itemUrl = (a && a.href) ? html.absUrl(baseUrl, a.href) : (el.href ? html.absUrl(baseUrl, el.href) : "");
    }
    const poster = rule.poster ? imgFromElement(null, inner, rule.poster, baseUrl) : null;
    const yearEl = rule.year ? selectFirstChain(inner, rule.year) : null;
    const rateEl = rule.rating ? selectFirstChain(inner, rule.rating) : null;
    out.push({
      id: itemUrl || title.trim(),
      url: itemUrl || title.trim(),
      title: title.trim(),
      posterUrl: poster,
      type: rule.type || (RULES.manifest.types && RULES.manifest.types[0]) || "ANIME",
      year: yearEl ? parseYear(yearEl.text) : null,
      rating: rateEl ? parseRating(rateEl.text) : null,
    });
  }
  return out;
}

async function categories() {
  return (RULES.categories || []).map(c => ({ key: c.key, title: c.title }));
}

async function getMainPage(page, category) {
  const cat = (RULES.categories || []).find(c => c.key === category);
  const rule = RULES.mainPage || RULES.search;
  const tpl = (cat && cat.url) || (RULES.mainPage && RULES.mainPage.url);
  if (rule && tpl) {
    const url = fillUrl(tpl, { category: category || "", page: page || 1 });
    const res = JSON.parse(await http.getFull(url, makeHeaders(BASE)));
    const finalUrl = res.finalUrl || url;
    const items = parseItems(res.body || "", finalUrl, rule);
    const hasNext = rule.nextPage ? !!selectFirstChain(dom(res.body || "", finalUrl), rule.nextPage) : items.length > 0;
    return { items, hasNextPage: hasNext };
  }
  const items = (RULES.catalog || []).map(c => ({
    id: c.id, url: c.id, title: c.title, posterUrl: c.posterUrl || null, type: c.type || "OTHER", year: c.year || null
  }));
  return { items, hasNextPage: false };
}

async function search(query, page, filters) {
  const rule = RULES.search;
  if (!rule) {
    const q = String(query || "").toLowerCase();
    const items = (RULES.catalog || []).filter(c => String(c.title || "").toLowerCase().includes(q)).map(c => ({
      id: c.id, url: c.id, title: c.title, posterUrl: c.posterUrl || null, type: c.type || "OTHER", year: c.year || null
    }));
    return { items, hasNextPage: false };
  }
  const tpl = (page > 1 && rule.url2) ? rule.url2 : rule.url;
  const url = fillUrl(tpl, { query: query || "", page: page || 1 });
  const res = JSON.parse(await http.getFull(url, makeHeaders(BASE)));
  const finalUrl = res.finalUrl || url;
  const items = parseItems(res.body || "", finalUrl, rule);
  const hasNext = rule.nextPage ? !!selectFirstChain(dom(res.body || "", finalUrl), rule.nextPage) : items.length > 0;
  return { items, hasNextPage: hasNext };
}

async function load(url) {
  const staticEntry = (RULES.catalog || []).find(c => c.id === url || c.title === url);
  if (staticEntry) {
    return {
      id: staticEntry.id, url: staticEntry.id, title: staticEntry.title,
      posterUrl: staticEntry.posterUrl || null, bannerUrl: staticEntry.bannerUrl || staticEntry.posterUrl || null,
      synopsis: staticEntry.synopsis || null, genres: staticEntry.genres || [],
      year: staticEntry.year || null, type: staticEntry.type || "OTHER",
      episodes: [{ id: staticEntry.id + ":main", number: 1, title: staticEntry.title, data: staticEntry.id }]
    };
  }
  const rule = RULES.details || {};
  const res = JSON.parse(await http.getFull(url, makeHeaders(BASE)));
  const finalUrl = res.finalUrl || url;
  const d = dom(res.body || "", finalUrl);
  const titleEl = rule.title ? selectFirstChain(d, rule.title) : null;
  const title = (titleEl && titleEl.text) || (d.selectFirst("h1") && d.selectFirst("h1").text) || url;
  const poster = rule.poster ? imgFromElement(null, d, rule.poster, finalUrl) : null;
  const banner = rule.banner ? imgFromElement(null, d, rule.banner, finalUrl) : poster;
  const synEl = rule.synopsis ? selectFirstChain(d, rule.synopsis) : null;
  const genres = rule.genres ? selectChain(d, rule.genres).map(g => (g.text || "").trim()).filter(Boolean) : [];
  const yearEl = rule.year ? selectFirstChain(d, rule.year) : null;
  const rateEl = rule.rating ? selectFirstChain(d, rule.rating) : null;
  const statusEl = rule.status ? selectFirstChain(d, rule.status) : null;
  const episodes = [];
  const seen = {};
  if (rule.episodes) {
    const epEls = selectChain(d, rule.episodes);
    epEls.forEach((el, idx) => {
      const inner = dom(el.html || "", finalUrl);
      let epData = el.href || (el.attrs && (el.attrs.href || el.attrs["data-url"])) || "";
      if (rule.episodeUrl && rule.episodeUrl.startsWith("@")) {
        const av = el.attrs && el.attrs[rule.episodeUrl.slice(1)];
        if (av) epData = html.absUrl(finalUrl, av);
      } else if (rule.episodeUrl) {
        const target = selectFirstChain(inner, rule.episodeUrl);
        if (target && (target.href || target.src)) epData = html.absUrl(finalUrl, target.href || target.src);
      }
      if (!epData || seen[epData]) return;
      seen[epData] = true;
      const tEl = rule.episodeTitle ? selectFirstChain(inner, rule.episodeTitle) : null;
      const epTitle = (tEl && tEl.text) || el.text || "";
      const nEl = rule.episodeNumber ? selectFirstChain(inner, rule.episodeNumber) : null;
      const num = parseEpNum((nEl && nEl.text) || epTitle, idx + 1);
      episodes.push({
        id: url + "#e" + num, number: num, title: epTitle.trim() || ("Épisode " + num), data: epData
      });
    });
  }
  const servers = [];
  if (RULES.links && RULES.links.servers) {
    selectChain(d, RULES.links.servers).forEach((el, idx) => {
      const sUrl = (el.attrs && (el.attrs["data-url"] || el.attrs["data-src"])) || el.href || "";
      if (sUrl) servers.push({ id: html.absUrl(finalUrl, sUrl), name: (el.text || "").trim() || ("Serveur " + (idx + 1)) });
    });
  }
  return {
    id: url, url, title: String(title).trim(),
    synopsis: synEl ? synEl.text : null,
    posterUrl: poster, bannerUrl: banner,
    genres, year: yearEl ? parseYear(yearEl.text) : null,
    rating: rateEl ? parseRating(rateEl.text) : null,
    status: statusEl ? parseStatus(statusEl.text) : "UNKNOWN",
    type: (RULES.manifest.types && RULES.manifest.types[0]) || "OTHER",
    episodes, servers
  };
}

async function loadLinks(data, mediaId, preferredServerJson) {
  const staticEntry = (RULES.catalog || []).find(c => c.id === mediaId || c.id === data);
  if (staticEntry) {
    return (staticEntry.streams || []).map(s => ({
      url: s.url, server: s.server || "Serveur 1", quality: s.quality || "AUTO",
      streamType: s.streamType || "DIRECT_FILE", subtitles: s.subtitles || []
    }));
  }
  const rule = RULES.links;
  if (!rule) return [];
  const srv = preferredServerJson ? JSON.parse(preferredServerJson) : null;
  const pageUrl = (srv && srv.id && String(srv.id).startsWith("http")) ? srv.id : data;
  const res = JSON.parse(await http.getFull(pageUrl, makeHeaders(BASE)));
  const finalUrl = res.finalUrl || pageUrl;
  const body = res.body || "";
  const d = dom(body, finalUrl);
  const subs = [];
  if (rule.subtitles) {
    for (const s of selectChain(d, rule.subtitles)) {
      const u = s.src || s.href || (s.attrs && s.attrs["data-src"]);
      if (u) subs.push({ url: html.absUrl(finalUrl, u), lang: (s.attrs && s.attrs.srclang) || "und", label: (s.attrs && s.attrs.label) || "Sous-titres" });
    }
  }
  const links = [];
  const pushLink = (rawUrl, serverName, q) => {
    const abs = html.absUrl(finalUrl, rawUrl);
    if (!abs) return;
    links.push({
      url: abs, server: serverName || RULES.manifest.name, quality: q || "AUTO",
      headers: Object.assign({}, DEFAULT_HEADERS, rule.headers || {}, { Referer: finalUrl }),
      subtitles: subs
    });
  };
  if (rule.regex) {
    const re = new RegExp(rule.regex, "g");
    let m;
    while ((m = re.exec(body)) !== null) {
      if (m[1]) pushLink(m[1], srv && srv.name, null);
    }
  }
  if (rule.direct) {
    for (const el of selectChain(d, rule.direct)) {
      const u = el.src || (el.attrs && el.attrs["data-src"]) || el.href;
      if (u) pushLink(u, srv && srv.name, el.attrs && (el.attrs.label || el.attrs["data-quality"]));
    }
  }
  return links;
}

async function resolveExtractor(name, url, referer) {
  const rule = (RULES.extractors || []).find(e => e.name === name);
  if (!rule) return [];
  const res = JSON.parse(await http.getFull(url, makeHeaders(referer || BASE, rule.headers)));
  const finalUrl = res.finalUrl || url;
  const body = res.body || "";
  const d = dom(body, finalUrl);
  const out = [];
  if (rule.regex) {
    const re = new RegExp(rule.regex, "g");
    let m;
    while ((m = re.exec(body)) !== null) {
      if (m[1]) out.push({ url: html.absUrl(finalUrl, m[1]), server: rule.name, headers: { Referer: finalUrl } });
    }
  }
  if (rule.direct) {
    for (const el of selectChain(d, rule.direct)) {
      const u = el.src || (el.attrs && el.attrs["data-src"]) || el.href;
      if (u) out.push({ url: html.absUrl(finalUrl, u), server: rule.name, headers: { Referer: finalUrl } });
    }
  }
  return out;
}
"""
}
