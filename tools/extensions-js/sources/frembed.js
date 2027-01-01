// @manifest {"id":"dev.endlesssea.ext.frembed","name":"Frembed","version":8,"versionName":"2.1.1","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films et séries en VF et VOSTFR depuis Frembed (29 000 films, 102 000 épisodes)","en":"Movies and series in French from Frembed"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/frembed.png","sourceUrl":"https://frembed.rest"}

// =====================================================================
// FREMBED — https://frembed.rest
//
// Pas de HTML du tout : une API publique sans cle. Reconnue en direct
// le 12/12 :
//
//  GET /api/domain                        -> domaine actif du moment
//  GET /api/public/v1/movies?page=N       -> 29 782 films, 1490 pages
//  GET /api/public/v1/tv?page=N           -> 102 335 entrees d'episodes
//  GET /api/public/v1/tv/{tmdb}           -> tous les episodes d'une serie
//  GET /api/films?id={tmdb}&idType=tmdb   -> link1..link7 (+ variantes
//  GET /api/series?id={tmdb}&sa=&epi=        vostfr / vo)
//  GET /api/stream?...&server=linkN       -> REDIRIGE vers l'hebergeur reel
//
// Deux pieges, tous deux verifies :
//  1. /api/films et /api/series refusent l'acces direct
//     ("Access denied - Direct access restricted") : il FAUT un Referer.
//     Les points /api/public/v1/* n'en demandent pas.
//  2. /api/stream ne rend pas une adresse, il REDIRIGE. On suit la
//     redirection avec getFull et on lit finalUrl.
//
// Le catalogue de series est indexe par EPISODE : la meme serie revient
// autant de fois qu'elle a d'episodes. Il faut dedoublonner par tmdb,
// sinon la rubrique affiche vingt fois « Garfield ».
// =====================================================================

const BASE = "https://frembed.rest";
const TMDB_KEY = "f3d757824f08ea2cff45eb8f47ca3a1e";
const TMDB = "https://api.themoviedb.org/3";

/** Les serveurs proposes, avec la langue que chaque suffixe designe. */
const SERVER_FIELDS = [
  ["link1", "VF"], ["link2", "VF"], ["link3", "VF"], ["link4", "VF"],
  ["link5", "VF"], ["link6", "VF"], ["link7", "VF"],
  ["link1vostfr", "VOSTFR"], ["link2vostfr", "VOSTFR"], ["link3vostfr", "VOSTFR"],
  ["link4vostfr", "VOSTFR"], ["link5vostfr", "VOSTFR"], ["link6vostfr", "VOSTFR"],
  ["link7vostfr", "VOSTFR"],
  ["link1vo", "VO"], ["link2vo", "VO"], ["link3vo", "VO"],
  ["link4vo", "VO"], ["link5vo", "VO"], ["link6vo", "VO"], ["link7vo", "VO"],
];

/** Identifiant interne : "movie:550" ou "serie:1399". */
function makeId(kind, tmdb) {
  return kind + ":" + tmdb;
}

function parseId(raw) {
  const s = String(raw || "");
  const i = s.indexOf(":");
  if (i === -1) return null;
  const kind = s.slice(0, i);
  const tmdb = s.slice(i + 1).trim();
  if (!tmdb || (kind !== "movie" && kind !== "serie")) return null;
  return { kind: kind, tmdb: tmdb };
}

async function apiJson(path, withReferer) {
  const body = await ES.http.get(
    BASE + path,
    withReferer ? BASE + "/" : undefined
  );
  try {
    return JSON.parse(body);
  } catch (e) {
    ES.log("réponse non JSON sur " + path + " : " + String(body).slice(0, 80));
    return null;
  }
}

// ---------------------------------------------------------------------
const FREMBED_CATALOGS = [
  { key: "movies", title: "Films — derniers ajouts" },
  { key: "tv", title: "Séries — derniers ajouts" },
  { key: "popular-movies", title: "Films populaires", kind: "movie", route: "/movie/popular" },
  { key: "popular-tv", title: "Séries populaires", kind: "tv", route: "/tv/popular" },
  { key: "top-movies", title: "Films les mieux notés", kind: "movie", route: "/movie/top_rated" },
  { key: "action", title: "Action", kind: "movie", genre: 28 },
  { key: "animation", title: "Animation", kind: "movie", genre: 16 },
  { key: "science-fiction", title: "Science-fiction", kind: "movie", genre: 878 },
];

async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return FREMBED_CATALOGS.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

/** Catalogue TMDB filtré par disponibilité réelle chez Frembed. */
async function curatedCatalog(catalog, page) {
  const route = catalog.route || ("/discover/" + catalog.kind);
  const genre = catalog.genre ? "&with_genres=" + catalog.genre : "";
  const sort = catalog.genre ? "&sort_by=popularity.desc" : "";
  let root = null;
  try {
    root = JSON.parse(await ES.http.get(
      TMDB + route + "?api_key=" + TMDB_KEY + "&language=fr-FR&page=" + page + genre + sort
    ));
  } catch (e) {
    ES.log("catalogue TMDB indisponible : " + catalog.key);
    return { items: [], page: page, hasNextPage: false };
  }
  const isSeries = catalog.kind === "tv";
  const items = [];
  // Huit vérifications au maximum : assez pour une rangée, sans transformer
  // l'ouverture de l'accueil en rafale réseau incontrôlée.
  for (const row of (root.results || []).slice(0, 8)) {
    const tmdb = String(row.id || "");
    if (!tmdb || !(await servedByFrembed(isSeries, tmdb))) continue;
    items.push({
      id: makeId(isSeries ? "serie" : "movie", tmdb),
      title: String(row.title || row.name || "").trim(),
      url: makeId(isSeries ? "serie" : "movie", tmdb),
      posterUrl: row.poster_path ? "https://image.tmdb.org/t/p/w500" + row.poster_path : null,
      type: isSeries ? "SERIES" : "MOVIE",
      year: ES.intOf(String(row.release_date || row.first_air_date || "").slice(0, 4), null),
      rating: Number(row.vote_average || 0) || null,
    });
  }
  return { items: items, page: page, hasNextPage: page < Number(root.total_pages || 0) };
}

async function getMainPage(page, category) {
  const curated = FREMBED_CATALOGS.find((catalog) => catalog.key === category && catalog.kind);
  if (curated) return curatedCatalog(curated, page);
  const isSeries = category === "tv";
  const root = await apiJson(
    "/api/public/v1/" + (isSeries ? "tv" : "movies") + "?page=" + page,
    false
  );
  const result = root && root.result;
  if (!result || !Array.isArray(result.items)) {
    return { items: [], page: page, hasNextPage: false };
  }

  const seen = new Set();
  const items = [];
  for (const it of result.items) {
    const tmdb = String(it.tmdb || "").trim();
    if (!tmdb) continue;
    // Les series reviennent une fois par episode : on ne garde que la
    // premiere occurrence de chaque tmdb.
    if (seen.has(tmdb)) continue;
    seen.add(tmdb);

    items.push({
      id: makeId(isSeries ? "serie" : "movie", tmdb),
      title: String(it.title || "").trim(),
      url: makeId(isSeries ? "serie" : "movie", tmdb),
      posterUrl: it.poster || null,
      type: isSeries ? "SERIES" : "MOVIE",
      year: ES.intOf(String(it.year || ""), null),
    });
  }

  const totalPages = ES.intOf(String(result.totalPages || ""), 0) || 0;
  return {
    items: items,
    page: page,
    hasNextPage: totalPages > 0 ? page < totalPages : items.length > 0,
  };
}

// ---------------------------------------------------------------------
/**
 * Recherche.
 *
 * L'API Frembed n'a PAS de recherche : le parametre `search=` est ignore
 * (verifie — meme total, memes 20 premiers titres). Mais tout son
 * catalogue est indexe par identifiant TMDB. On cherche donc dans TMDB,
 * puis on ne garde QUE les titres que Frembed sert reellement.
 *
 * Ce filtre est le coeur de l'affaire : sans lui, on proposerait des
 * titres qui n'ouvriraient sur rien.
 */
async function search(query, page, filters) {
  if (page > 1) return { items: [], page: page, hasNextPage: false };
  const q = String(query || "").trim();
  if (!q) return { items: [], page: page, hasNextPage: false };

  let root = null;
  try {
    root = JSON.parse(
      await ES.http.get(
        TMDB + "/search/multi?api_key=" + TMDB_KEY +
          "&language=fr-FR&query=" + encodeUrl(q)
      )
    );
  } catch (e) {
    ES.log("recherche TMDB en échec : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  const candidates = (root.results || [])
    .filter((r) => r && (r.media_type === "movie" || r.media_type === "tv"))
    .slice(0, 8);

  const items = [];
  for (const c of candidates) {
    const isSeries = c.media_type === "tv";
    const tmdb = String(c.id);
    if (!(await servedByFrembed(isSeries, tmdb))) continue;

    items.push({
      id: makeId(isSeries ? "serie" : "movie", tmdb),
      title: String(c.title || c.name || "").trim(),
      url: makeId(isSeries ? "serie" : "movie", tmdb),
      posterUrl: c.poster_path
        ? "https://image.tmdb.org/t/p/w500" + c.poster_path
        : null,
      type: isSeries ? "SERIES" : "MOVIE",
      year: ES.intOf(
        String(c.release_date || c.first_air_date || "").slice(0, 4),
        null
      ),
    });
  }

  return { items: items, page: page, hasNextPage: false };
}

/** Frembed a-t-il vraiment ce titre ? */
async function servedByFrembed(isSeries, tmdb) {
  try {
    if (isSeries) {
      const r = await apiJson("/api/public/v1/tv/" + tmdb, false);
      return !!(r && r.result && (r.result.items || []).length > 0);
    }
    const r = await apiJson("/api/films?id=" + tmdb + "&idType=tmdb", true);
    if (!r || r.error) return false;
    return SERVER_FIELDS.some(([field]) => r[field]);
  } catch (e) {
    return false;
  }
}

// ---------------------------------------------------------------------
async function load(url) {
  const ref = parseId(url);
  if (!ref) {
    ES.log("identifiant illisible : " + url);
    return null;
  }

  const isSeries = ref.kind === "serie";
  // TMDB fournit tout l'habillage ; Frembed ne sert que les liens.
  //
  // On interroge TMDB PAR IDENTIFIANT, pas par titre. ES.tmdb.enrich
  // cherche par titre et peut tomber a cote : sur « Preparing For War »
  // il rendait la fiche d'un documentaire sans aucun rapport. Comme
  // Frembed est deja indexe par tmdb, chercher serait absurde.
  const meta = await tmdbById(isSeries, ref.tmdb);

  const seasons = isSeries
    ? await seriesSeasons(ref.tmdb)
    : [
        {
          number: 1,
          episodes: [
            {
              id: ref.tmdb,
              number: 1,
              season: 1,
              title: "Film",
              data: ES.hex.encode(
                JSON.stringify({ kind: "movie", tmdb: ref.tmdb })
              ),
            },
          ],
        },
      ];

  return {
    id: url,
    url: url,
    title: (meta && meta.title) || (await titleHint(isSeries, ref.tmdb)),
    synopsis: (meta && meta.plot) || "",
    posterUrl: meta && meta.posterUrl,
    bannerUrl: meta && meta.bannerUrl,
    type: isSeries ? "SERIES" : "MOVIE",
    year: meta && meta.year,
    genres: (meta && meta.genres) || [],
    rating: meta && meta.score,
    trailerUrl: meta && meta.trailerUrl,
    characters: (meta && meta.actors) || [],
    seasons: seasons,
  };
}

/**
 * Fiche TMDB lue par identifiant, avec casting et bande-annonce.
 * Rend null sans jamais lever : une metadonnee absente ne doit pas
 * empecher de lire le film.
 */
async function tmdbById(isSeries, tmdb) {
  const kind = isSeries ? "tv" : "movie";
  try {
    const d = JSON.parse(
      await ES.http.get(
        TMDB + "/" + kind + "/" + tmdb + "?api_key=" + TMDB_KEY +
          "&language=fr-FR&append_to_response=credits,videos,external_ids"
      )
    );
    if (!d || d.success === false) return null;

    const vids = (d.videos || {}).results || [];
    const trailer = vids.find(
      (v) => v.site === "YouTube" && /trailer|teaser/i.test(v.type || "")
    );
    const date = d.release_date || d.first_air_date || "";

    return {
      title: d.title || d.name || null,
      plot: d.overview || null,
      posterUrl: d.poster_path
        ? "https://image.tmdb.org/t/p/w500" + d.poster_path
        : null,
      bannerUrl: d.backdrop_path
        ? "https://image.tmdb.org/t/p/w1280" + d.backdrop_path
        : null,
      year: ES.intOf(String(date).slice(0, 4), null),
      genres: (d.genres || []).map((g) => g.name).filter(Boolean),
      score: typeof d.vote_average === "number" ? d.vote_average : null,
      trailerUrl: trailer
        ? "https://www.youtube.com/watch?v=" + trailer.key
        : null,
      actors: ((d.credits || {}).cast || []).slice(0, 25).map((c) => ({
        name: c.name,
        role: c.character || "Acteur",
        imageUrl: c.profile_path
          ? "https://image.tmdb.org/t/p/w185" + c.profile_path
          : null,
      })),
    };
  } catch (e) {
    ES.log("fiche TMDB " + kind + "/" + tmdb + " illisible : " + e);
    return null;
  }
}

/** Titre tel que Frembed le connait — sert de requete pour TMDB. */
async function titleHint(isSeries, tmdb) {
  try {
    if (isSeries) {
      const r = await apiJson("/api/public/v1/tv/" + tmdb, false);
      const first = r && r.result && (r.result.items || [])[0];
      if (first && first.title) return String(first.title);
    } else {
      const r = await apiJson("/api/films?id=" + tmdb + "&idType=tmdb", true);
      if (r && r.title) return String(r.title);
    }
  } catch (e) {
    /* on retombe sur l'identifiant */
  }
  return "tmdb " + tmdb;
}

/** Saisons et episodes, reconstruits depuis la liste plate de l'API. */
async function seriesSeasons(tmdb) {
  const r = await apiJson("/api/public/v1/tv/" + tmdb, false);
  const rows = (r && r.result && r.result.items) || [];
  if (rows.length === 0) return [];

  const bySeason = new Map();
  for (const row of rows) {
    const sa = ES.intOf(String(row.sa || ""), 0) || 0;
    const epi = ES.intOf(String(row.epi || ""), 0) || 0;
    if (!sa || !epi) continue;
    if (!bySeason.has(sa)) bySeason.set(sa, new Map());
    const eps = bySeason.get(sa);
    // Une meme paire saison/episode peut revenir en VF et en VOSTFR :
    // un seul episode suffit, loadLinks ira chercher les deux langues.
    if (eps.has(epi)) continue;
    eps.set(epi, {
      id: tmdb + "_s" + sa + "e" + epi,
      number: epi,
      season: sa,
      title: "Épisode " + epi,
      data: ES.hex.encode(
        JSON.stringify({ kind: "serie", tmdb: tmdb, sa: sa, epi: epi })
      ),
    });
  }

  return [...bySeason.entries()]
    .sort((a, b) => a[0] - b[0])
    .map(([num, eps]) => ({
      number: num,
      name: "Saison " + num,
      episodes: [...eps.values()].sort((a, b) => a.number - b.number),
    }));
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
  if (!info.tmdb) return [];

  const isSeries = info.kind === "serie";
  const meta = isSeries
    ? await apiJson(
        "/api/series?id=" + info.tmdb + "&sa=" + info.sa + "&epi=" + info.epi +
          "&idType=tmdb",
        true
      )
    : await apiJson("/api/films?id=" + info.tmdb + "&idType=tmdb", true);

  if (!meta || meta.error) {
    ES.log("Frembed ne sert pas ce titre : " + JSON.stringify(meta || {}).slice(0, 80));
    return [];
  }

  const referer = isSeries
    ? BASE + "/embed/serie/" + info.tmdb + "?sa=" + info.sa + "&epi=" + info.epi
    : BASE + "/embed/movie/" + info.tmdb;

  const out = [];
  const seenHosts = new Set();

  for (const [field, lang] of SERVER_FIELDS) {
    const rel = meta[field];
    if (!rel) continue;

    // /api/stream ne rend pas d'adresse : il redirige vers l'hebergeur.
    // getFull nous donne finalUrl apres redirection.
    let finalUrl = "";
    try {
      const res = await ES.http.getFull(ES.absUrl(BASE, String(rel)), referer);
      finalUrl = String((res && res.finalUrl) || "");
    } catch (e) {
      ES.log("serveur " + field + " injoignable : " + e);
      continue;
    }
    if (!finalUrl.startsWith("http")) continue;
    if (finalUrl.indexOf("frembed") !== -1 && finalUrl.indexOf("/e/") === -1) {
      // Rien ne s'est passe : on est reste sur Frembed.
      continue;
    }
    if (seenHosts.has(finalUrl)) continue;
    seenHosts.add(finalUrl);

    const links = await ES.resolveAll([finalUrl], referer);
    for (const l of links) {
      out.push(Object.assign({}, l, { audioLang: lang }));
    }
  }

  if (out.length === 0) ES.log("aucun serveur exploitable pour " + info.tmdb);
  return out;
}


async function settings() {
  return [{
    key: "hidden_catalogs", title: "Catalogues masqués",
    summary: "Choisir les rubriques à ne pas afficher",
    type: "MULTI_LIST", defaultValue: "",
    options: FREMBED_CATALOGS.map((catalog) => catalog.title), category: "Catalogues",
  }];
}
