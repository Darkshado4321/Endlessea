// @manifest {"id":"dev.endlesssea.ext.xalaflix","name":"XalaFlix (Purstream)","version":10,"versionName":"2.0.0","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES","ANIME"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films, series et animes en VF et VOSTFR depuis Purstream, en lecture directe","en":"Movies, series and anime in French from Purstream, direct playback"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/xalaflix.png","sourceUrl":"https://purstream.wiki"}

// =====================================================================
// XalaFlix / Purstream — portage en script de XalaFlixExtension.kt
//
// API JSON native, aucune page HTML a analyser. Verifie en direct :
//   /catalog/movies?page=&sortBy=&types=   -> data.items.data[]
//   /search-bar/search/<mot>               -> data.items.movies.items[]
//   /media/<id>/sheet|credits|trailers     -> data.items
//   /media/<id>/seasons                    -> data.items[]
//   /stream/<id>[/episode?season=&episode=] -> data.items.sources[]
//
// Les flux sont des adresses directes (.mp4 ou .m3u8) : pas d'hebergeur
// a resoudre, donc pas de renifleur WebView.
// =====================================================================

const SITE = "https://purstream.wiki";
const API = "https://api.purstream.sh/api/v1";
const YEAR_RE = /\b(19\d{2}|20\d{2})\b/;

async function getJson(path) {
  try {
    const raw = await ES.http.get(API + path, SITE + "/");
    const root = JSON.parse(raw || "{}");
    return root && root.data ? root.data : null;
  } catch (e) {
    return null;
  }
}

async function categories() {
  return [
    { key: "movies-recent", title: "Films — ajoutés récemment" },
    { key: "movies-release", title: "Films — sorties récentes" },
    { key: "tv-recent", title: "Séries TV — récentes" },
    { key: "anime-recent", title: "Animes — récents" },
    { key: "popular", title: "Tendances et populaires" },
  ];
}

function parseCatalogItem(m) {
  if (!m || !m.id) return null;
  const title = String(m.title || "").trim();
  if (!title) return null;

  const typeStr = String(m.type || "").toLowerCase();
  const isAnime = m.isAnime === true || String(m.isAnime) === "true";
  const type = isAnime ? "ANIME" : (typeStr === "tv" || typeStr === "series" ? "SERIES" : "MOVIE");

  const poster = [m.large_poster_path, m.small_poster_path]
    .map((p) => String(p || "").trim())
    .find((p) => p.startsWith("http")) || null;

  const ym = YEAR_RE.exec(String(m.release_date || ""));

  // `lang` : 1 = VF seule, 2 = VOSTFR seule, le reste = les deux.
  const code = parseInt(m.lang, 10);
  const langs = code === 1 ? ["VF"] : code === 2 ? ["VOSTFR"] : ["VF", "VOSTFR"];

  const url = SITE + "/" + (typeStr === "tv" ? "serie" : "movie") + "/" + m.id;
  return {
    id: url,
    title: title,
    url: url,
    posterUrl: poster,
    type: type,
    year: ym ? parseInt(ym[1], 10) : null,
    audioLangs: langs,
  };
}

async function getMainPage(page, category) {
  const p = Math.max(1, page || 1);
  let sortBy = "recently-added", types = "movie";
  switch (category) {
    case "movies-release": sortBy = "release-date"; break;
    case "tv-recent": types = "tv"; break;
    case "anime-recent": types = "anime"; break;
    case "popular": sortBy = "most-viewed"; types = "*"; break;
    default: break;
  }

  const data = await getJson(
    "/catalog/movies?page=" + p + "&sortBy=" + sortBy + "&types=" + types +
    "&categoriesIds=*&franchisesIds=*&displayMode=large&perPage=24"
  );
  const items = data && data.items;
  const arr = items && Array.isArray(items.data) ? items.data : [];
  const last = (items && parseInt(items.last_page, 10)) || p;

  const parsed = arr.map(parseCatalogItem).filter((x) => x);
  return { items: parsed, page: p, hasNextPage: p < last && parsed.length > 0 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  const p = Math.max(1, page || 1);
  const wanted = (filters && filters.types) || [];

  if (!q) {
    let cat = "movies-recent";
    if (wanted.indexOf("ANIME") >= 0) cat = "anime-recent";
    else if (wanted.indexOf("SERIES") >= 0) cat = "tv-recent";
    return await getMainPage(p, cat);
  }
  // Le point d'entree de recherche ne pagine pas.
  if (p > 1) return { items: [], page: p, hasNextPage: false };

  const data = await getJson("/search-bar/search/" + encodeURIComponent(q));
  const movies = data && data.items && data.items.movies;
  const arr = movies && Array.isArray(movies.items) ? movies.items : [];

  let items = arr.map(parseCatalogItem).filter((x) => x);
  if (wanted.length > 0) items = items.filter((it) => wanted.indexOf(it.type) >= 0);
  return { items: items, page: 1, hasNextPage: false };
}

// ---------------------------------------------------------------------
// Fiche
// ---------------------------------------------------------------------

function encodeEp(mediaId, isSeries, season, ep, lang, tmdbId) {
  return ES.hex.encode(
    JSON.stringify({
      mediaId: mediaId,
      isSeries: isSeries,
      season: season,
      ep: ep,
      lang: lang,
      tmdbId: tmdbId || null,
    })
  );
}

async function load(url) {
  const m = /\/(\d+)(?:[/?#]|$)/.exec(String(url || ""));
  const mediaId = m ? parseInt(m[1], 10) : parseInt(String(url || "").replace(/\D+/g, ""), 10);
  if (!mediaId) return null;

  const sheetData = await getJson("/media/" + mediaId + "/sheet");
  const sheet = (sheetData && sheetData.items) || {};
  if (!sheet || !sheet.id) return null;

  const typeStr = String(sheet.type || "").toLowerCase();
  const isAnime = sheet.isAnime === true;
  const isSeries = typeStr === "tv" || typeStr === "series";
  const title = String(sheet.title || "").trim() || "Média #" + mediaId;
  const tmdbId = parseInt(sheet.tmdbId, 10) || null;

  const posters = sheet.posters || {};
  const pick = (...keys) => {
    for (const k of keys) {
      const v = String(posters[k] || "").trim();
      if (v.startsWith("http")) return v;
    }
    return null;
  };
  const posterUrl = pick("large", "original");
  const bannerUrl = pick("wallpaper", "small") || posterUrl;

  const ym = YEAR_RE.exec(String(sheet.releaseDate || ""));
  const genres = Array.isArray(sheet.categories)
    ? sheet.categories.map((c) => String((c && c.name) || "").trim()).filter((g) => g)
    : [];

  const note = sheet.note && sheet.note.tmdb;
  let rating = note ? parseFloat(note.average) : null;
  if (rating && rating > 10) rating = rating / 10;

  // Casting et bande-annonce : deux points d'entree separes.
  const creditsData = await getJson("/media/" + mediaId + "/credits");
  const castArr = creditsData && creditsData.items && Array.isArray(creditsData.items.cast)
    ? creditsData.items.cast : [];
  const characters = castArr.slice(0, 18).map((c) => ({
    name: String((c && c.name) || "").trim(),
    role: String((c && c.character) || "").trim() || "Acteur",
    imageUrl: String((c && c.image) || "").startsWith("http") ? c.image : null,
  })).filter((c) => c.name);

  let trailerUrl = null;
  const trailersData = await getJson("/media/" + mediaId + "/trailers");
  const tArr = trailersData && Array.isArray(trailersData.items) ? trailersData.items : [];
  for (const t of tArr) {
    if (!t) continue;
    const u = String(t.url || "").trim();
    if (u.startsWith("http")) { trailerUrl = u; break; }
    const k = String(t.key || "").trim();
    if (k) { trailerUrl = "https://www.youtube.com/watch?v=" + k; break; }
  }

  const langTag = "VF";
  const episodes = [];
  if (!isSeries) {
    episodes.push({
      id: "xala-" + mediaId + "-movie",
      number: 1,
      season: 1,
      title: "Film",
      data: encodeEp(mediaId, false, 1, 1, langTag, tmdbId),
    });
  } else {
    const seasonsData = await getJson("/media/" + mediaId + "/seasons");
    const sArr = seasonsData && Array.isArray(seasonsData.items) ? seasonsData.items : [];
    for (const s of sArr) {
      const sNum = parseInt(s && s.season, 10);
      if (!(sNum >= 0)) continue;
      const eps = s && Array.isArray(s.episodes) ? s.episodes : [];
      for (const e of eps) {
        const eNum = parseInt((e && (e.episode || e.number)) || 0, 10);
        if (!(eNum > 0)) continue;
        const epTitle = String((e && e.title) || "").trim();
        episodes.push({
          id: "xala-" + mediaId + "-s" + sNum + "-e" + eNum,
          number: eNum,
          season: sNum,
          title: epTitle ? "Épisode " + eNum + " — " + epTitle : "Épisode " + eNum,
          thumbnailUrl: String((e && e.image) || "").startsWith("http") ? e.image : null,
          data: encodeEp(mediaId, true, sNum, eNum, langTag, tmdbId),
        });
      }
    }
    episodes.sort((a, b) => (a.season - b.season) || (a.number - b.number));
  }

  const externalIds = {};
  if (tmdbId) externalIds.tmdb = String(tmdbId);

  return {
    id: url,
    url: url,
    title: title,
    synopsis: String(sheet.overview || ""),
    posterUrl: posterUrl,
    bannerUrl: bannerUrl,
    type: isAnime ? "ANIME" : (isSeries ? "SERIES" : "MOVIE"),
    year: ym ? parseInt(ym[1], 10) : null,
    status: isSeries ? "ONGOING" : "COMPLETED",
    genres: genres,
    rating: rating || null,
    ratingCount: note ? parseInt(note.count, 10) || null : null,
    trailerUrl: trailerUrl,
    characters: characters,
    externalIds: externalIds,
    episodeCount: episodes.length,
    episodes: episodes,
  };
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
    ES.log("XalaFlix : charge utile d'episode illisible");
    return [];
  }

  const mediaId = obj.mediaId;
  if (!mediaId) return [];
  const isSeries = obj.isSeries === true;
  const path = isSeries
    ? "/stream/" + mediaId + "/episode?season=" + (obj.season || 1) + "&episode=" + (obj.ep || 1)
    : "/stream/" + mediaId;

  const data = await getJson(path);
  const sources = data && data.items && Array.isArray(data.items.sources) ? data.items.sources : [];
  const defaultLang = /vostfr/i.test(obj.lang || "") ? "VOSTFR" : "VF";

  const out = [];
  for (const s of sources) {
    const u = String((s && s.stream_url) || "").trim();
    if (!u.startsWith("http")) continue;
    const name = String((s && s.source_name) || "").trim() || "XalaFlix";

    let lang = defaultLang;
    if (/vost/i.test(name)) lang = "VOSTFR";
    else if (/\bvf\b|multi/i.test(name)) lang = "VF";

    out.push({
      url: u,
      streamType: u.indexOf(".mp4") >= 0 ? "DIRECT_FILE" : "HLS",
      quality: ES.quality ? ES.quality(name) : "UNKNOWN",
      server: "XalaFlix (" + name + ")",
      // Le CDN rend un 403 si on lui envoie un Referer d'un autre domaine.
      headers: {},
      audioLang: lang,
    });
  }
  return out;
}

async function settings() {
  return [];
}
