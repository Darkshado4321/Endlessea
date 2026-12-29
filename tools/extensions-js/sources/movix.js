// @manifest {"id":"dev.endlesssea.ext.movix","name":"Movix","version":14,"versionName":"2.0.1","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films et series HD en VF, VFQ et VOSTFR via l'API Movix, catalogue TMDB","en":"HD movies and series in French through the Movix API, TMDB catalogue"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/movix.png","sourceUrl":"https://movix.ninja"}

// =====================================================================
// Movix — portage en script de MovixExtension.kt
//
// Source sans page HTML a analyser : tout passe par deux API.
//   TMDB            catalogue, fiches, saisons
//   api.movix.ninja recherche native + liens de lecteur par id TMDB
//
// Verifie en direct :
//   /api/search?title=dune        -> results[].tmdb_id
//   /api/links/movie/438631       -> data.links[] (chaines ou {url})
// =====================================================================

const SITE = "https://movix.ninja";
const API = "https://api.movix.ninja";
const TMDB = "https://api.themoviedb.org/3";
const TMDB_KEY = "f3d757824f08ea2cff45eb8f47ca3a1e";
const IMG = "https://image.tmdb.org/t/p/w500";

async function categories() {
  return [
    { key: "trending", title: "Tendances de la semaine" },
    { key: "movies", title: "Films populaires" },
    { key: "tv-shows", title: "Séries populaires" },
    { key: "top-rated", title: "Les mieux notés" },
    { key: "action", title: "Action" },
    { key: "science-fiction", title: "Science-fiction" },
    { key: "animation", title: "Animation" },
  ];
}

async function getJson(url, referer) {
  try {
    const raw = await ES.http.get(url, referer || SITE + "/");
    return JSON.parse(raw || "{}");
  } catch (e) {
    return null;
  }
}

function itemUrl(isSeries, tmdb) {
  return SITE + (isSeries ? "/tv-show/" : "/movie/") + tmdb;
}

function parseTmdbItem(m, forcedSeries) {
  if (!m || m.media_type === "person") return null;
  const id = m.id;
  if (!id) return null;
  const title = String(m.title || m.name || "").trim();
  if (!title) return null;
  const isSeries =
    forcedSeries === true ? true :
    forcedSeries === false ? false :
    (m.media_type === "tv" || !!m.first_air_date);
  const date = String(m.release_date || m.first_air_date || "");
  return {
    id: itemUrl(isSeries, id),
    title: title,
    url: itemUrl(isSeries, id),
    posterUrl: typeof m.poster_path === "string" && m.poster_path.startsWith("/") ? IMG + m.poster_path : null,
    type: isSeries ? "SERIES" : "MOVIE",
    year: date.length >= 4 ? parseInt(date.slice(0, 4), 10) : null,
  };
}

async function getMainPage(page, category) {
  const p = Math.max(1, page || 1);
  let path, extra = "", forced = null;
  switch (category || "trending") {
    case "movies": case "main": path = "/movie/popular"; forced = false; break;
    case "tv-shows": path = "/tv/popular"; forced = true; break;
    case "top-rated": path = "/movie/top_rated"; forced = false; break;
    case "action": path = "/discover/movie"; extra = "&with_genres=28"; forced = false; break;
    case "science-fiction": path = "/discover/movie"; extra = "&with_genres=878"; forced = false; break;
    case "animation": path = "/discover/movie"; extra = "&with_genres=16"; forced = false; break;
    default: path = "/trending/all/week"; break;
  }

  const root = await getJson(
    TMDB + path + "?api_key=" + TMDB_KEY + "&language=fr-FR&page=" + p + extra
  );
  if (!root || !Array.isArray(root.results)) return { items: [], page: p, hasNextPage: false };

  const items = root.results.map((m) => parseTmdbItem(m, forced)).filter((x) => x);
  const total = parseInt(root.total_pages, 10) || p;
  return { items: items, page: p, hasNextPage: p < total && items.length > 0 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  const p = Math.max(1, page || 1);
  const wanted = (filters && filters.types) || [];
  if (!q) return await getMainPage(p, "trending");

  const encoded = encodeURIComponent(q);

  // 1. Recherche native : c'est le catalogue reellement servi par les
  //    lecteurs, donc plus fiable qu'un resultat TMDB sans flux derriere.
  if (p === 1) {
    const native = await getJson(API + "/api/search?title=" + encoded, SITE + "/");
    if (native && Array.isArray(native.results) && native.results.length > 0) {
      let items = native.results
        .map((m) => {
          const tmdb = m && m.tmdb_id;
          const title = String((m && m.name) || "").trim();
          if (!tmdb || !title) return null;
          const isSeries = String((m && m.type) || "").toLowerCase().indexOf("serie") >= 0;
          const poster = String((m && m.poster) || "");
          return {
            id: itemUrl(isSeries, tmdb),
            title: title,
            url: itemUrl(isSeries, tmdb),
            posterUrl: poster.startsWith("http") ? poster : null,
            type: isSeries ? "SERIES" : "MOVIE",
            year: parseInt(m.year, 10) || null,
          };
        })
        .filter((x) => x);
      if (wanted.length > 0) items = items.filter((it) => wanted.indexOf(it.type) >= 0);
      if (items.length > 0) return { items: items, page: 1, hasNextPage: false };
    }
  }

  // 2. Repli TMDB : le lecteur est de toute facon resolu par id TMDB.
  const root = await getJson(
    TMDB + "/search/multi?api_key=" + TMDB_KEY + "&language=fr-FR&page=" + p + "&query=" + encoded
  );
  if (!root || !Array.isArray(root.results)) return { items: [], page: p, hasNextPage: false };
  let items = root.results.map((m) => parseTmdbItem(m, null)).filter((x) => x);
  if (wanted.length > 0) items = items.filter((it) => wanted.indexOf(it.type) >= 0);
  const total = parseInt(root.total_pages, 10) || p;
  return { items: items, page: p, hasNextPage: p < total && items.length > 0 };
}

// ---------------------------------------------------------------------
// Fiche
// ---------------------------------------------------------------------

async function load(url) {
  const u = String(url || "");
  const isSeries = u.indexOf("/tv-show/") >= 0 || u.indexOf("/tv/") >= 0;
  const m = /\/(?:movie|tv-show|tv)\/(\d+)/.exec(u);
  const tmdb = m ? m[1] : u.replace(/\D+/g, "");
  if (!tmdb) return null;
  const kind = isSeries ? "tv" : "movie";

  const base = await getJson(
    TMDB + "/" + kind + "/" + tmdb + "?api_key=" + TMDB_KEY + "&language=fr-FR&append_to_response=credits,videos"
  );
  if (!base) return null;

  const date = String(base.release_date || base.first_air_date || "");
  const genres = Array.isArray(base.genres) ? base.genres.map((g) => String(g.name || "")).filter((g) => g) : [];

  const episodes = [];
  if (!isSeries) {
    episodes.push({
      id: "movix-movie-" + tmdb,
      number: 1,
      season: 1,
      title: "Film",
      data: ES.hex.encode(JSON.stringify({ t: "movie", id: tmdb, s: 0, e: 0 })),
    });
  } else {
    const seasons = Array.isArray(base.seasons) ? base.seasons : [];
    for (const s of seasons) {
      const sNum = parseInt(s.season_number, 10);
      const count = parseInt(s.episode_count, 10);
      if (!(sNum > 0) || !(count > 0)) continue;
      for (let e = 1; e <= count; e++) {
        episodes.push({
          id: "movix-tv-" + tmdb + "-s" + sNum + "-e" + e,
          number: e,
          season: sNum,
          title: "Épisode " + e,
          data: ES.hex.encode(JSON.stringify({ t: "tv", id: tmdb, s: sNum, e: e })),
        });
      }
    }
    episodes.sort((a, b) => (a.season - b.season) || (a.number - b.number));
  }

  // Casting et bande-annonce viennent du meme appel, sans requete de plus.
  const cast = (base.credits && Array.isArray(base.credits.cast) ? base.credits.cast : [])
    .slice(0, 20)
    .map((c) => ({
      name: String(c.name || "").trim(),
      role: String(c.character || "").trim() || "Acteur",
      imageUrl: typeof c.profile_path === "string" && c.profile_path.startsWith("/") ? IMG + c.profile_path : null,
    }))
    .filter((c) => c.name);

  let trailerUrl = null;
  const vids = base.videos && Array.isArray(base.videos.results) ? base.videos.results : [];
  for (const v of vids) {
    if (v && v.site === "YouTube" && v.key) {
      trailerUrl = "https://www.youtube.com/watch?v=" + v.key;
      if (String(v.type || "").toLowerCase() === "trailer") break;
    }
  }

  const externalIds = { tmdb: String(tmdb) };
  if (base.imdb_id) externalIds.imdb = String(base.imdb_id);

  return {
    id: u,
    url: u,
    title: String(base.title || base.name || "Movix " + tmdb),
    synopsis: String(base.overview || ""),
    posterUrl: typeof base.poster_path === "string" ? "https://image.tmdb.org/t/p/w780" + base.poster_path : null,
    bannerUrl: typeof base.backdrop_path === "string" ? "https://image.tmdb.org/t/p/w1280" + base.backdrop_path : null,
    type: isSeries ? "SERIES" : "MOVIE",
    year: date.length >= 4 ? parseInt(date.slice(0, 4), 10) : null,
    status: isSeries ? "ONGOING" : "COMPLETED",
    genres: genres,
    rating: parseFloat(base.vote_average) || null,
    trailerUrl: trailerUrl,
    characters: cast,
    externalIds: externalIds,
    episodeCount: episodes.length,
    episodes: episodes,
  };
}

// ---------------------------------------------------------------------
// Lecture
// ---------------------------------------------------------------------

/** Meme emballage base64 que French-Stream et CpasMieux. */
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

async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);
  let obj;
  try {
    obj = JSON.parse(ES.hex.decode(req.data || ""));
  } catch (e) {
    ES.log("Movix : charge utile d'episode illisible");
    return [];
  }

  const isSeries = obj.t === "tv";
  const tmdb = obj.id;
  if (!tmdb) return [];

  const url = isSeries
    ? API + "/api/links/tv/" + tmdb + "?season=" + (obj.s || 1) + "&episode=" + (obj.e || 1)
    : API + "/api/links/movie/" + tmdb;

  const root = await getJson(url, SITE + "/");
  if (!root) return [];

  // `data` est tantot un objet { links: [...] }, tantot un tableau d'objets ;
  // chaque entree est une chaine ou un { url }.
  const raws = [];
  const collect = (container) => {
    if (!container) return;
    const list = Array.isArray(container) ? container : (Array.isArray(container.links) ? container.links : []);
    for (const entry of list) {
      if (typeof entry === "string") raws.push(entry);
      else if (entry && typeof entry.url === "string") raws.push(entry.url);
    }
  };
  if (Array.isArray(root.data)) root.data.forEach(collect);
  else collect(root.data);

  const seen = {};
  const embeds = [];
  for (const r of raws) {
    const clean = unwrapFsProtect(String(r || "").trim());
    if (!clean.startsWith("http") || seen[clean]) continue;
    seen[clean] = true;
    embeds.push(clean);
  }

  const out = [];
  for (const embed of embeds) {
    let links = [];
    try {
      links = (await ES.resolveAll(embed, SITE + "/")) || [];
    } catch (e) {
      links = [];
    }
    for (const l of links) {
      if (!l || !l.url) continue;
      out.push({
        url: l.url,
        streamType: l.streamType || "HLS",
        quality: l.quality || "UNKNOWN",
        server: l.server || ES.http.hostOf(embed) || "Movix",
        headers: l.headers || { Referer: SITE + "/" },
        subtitles: l.subtitles || [],
        audioLang: "VF",
      });
    }
  }
  return out;
}

async function settings() {
  return [];
}
