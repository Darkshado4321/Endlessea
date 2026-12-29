// @manifest {"id":"dev.endlesssea.ext.animoflix","name":"AnimoFlix","version":15,"versionName":"2.1.1","apiVersion":1,"languages":["fr"],"types":["ANIME","SERIES"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Animes en VF et VOSTFR depuis AnimoFlix","en":"Anime in French and subtitled from AnimoFlix"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/animoflix.png","sourceUrl":"https://animoflix.to"}

// =====================================================================
// ANIMOFLIX — https://animoflix.to
//
// Structure reconnue en direct (12/12) :
//  - catalogue   : /catalogue/?page=N, 25 cartes par page, liens /anime/<slug>/
//  - recherche   : /search-autocomplete.php?q= rend du JSON, sans Cloudflare.
//                  C'est la voie rapide : pas d'analyse HTML du tout.
//  - affiche     : /covers/<slug>.webp, deductible du slug seul.
//  - fiche       : /anime/<slug>/ puis des SECTIONS (saison-1, vostfr,
//                  sans-fillers, kai...). Chaque section liste ses episodes
//                  sous /anime/<slug>/<section>/<langue>/episode-N/.
//  - lecteurs    : select#epLecteurSelect > option[value], avec
//                  data-raw-host pour nommer le serveur.
//
// Le site melange donc DEUX axes : la section (decoupage editorial) et la
// langue (vf / vostfr). On expose les sections comme des "saisons", ce qui
// est la seule facon honnete de les rendre dans un modele saison/episode.
// =====================================================================

const BASE = "https://animoflix.to";

/** Sections connues, dans l'ordre ou on souhaite les presenter. */
const SECTION_LABELS = {
  "saison-1": "Saison 1",
  "sans-fillers": "Sans fillers",
  "avec-fillers": "Avec fillers",
  kai: "Kai",
  vostfr: "VOSTFR",
  vf: "VF",
  film: "Films",
  films: "Films",
  oav: "OAV",
  special: "Speciaux",
  specials: "Speciaux",
};

function coverFor(slug) {
  return BASE + "/covers/" + slug + ".webp";
}

function animeUrl(slug) {
  return BASE + "/anime/" + slug + "/";
}

/** Extrait le slug de n'importe quelle adresse /anime/<slug>/... */
function slugOf(url) {
  const m = String(url || "").match(/\/anime\/([^/?#]+)/);
  return m ? m[1] : "";
}

// ---------------------------------------------------------------------
// 1. Rubriques
// ---------------------------------------------------------------------
const ANIMOFLIX_CATALOGS = [
  { key: "catalogue", title: "Catalogue" },
  { key: "nouveautes", title: "Derniers épisodes" },
  { key: "ongoing", title: "En cours" },
  { key: "vf", title: "Version française" },
  { key: "vostfr", title: "VOSTFR" },
  { key: "films", title: "Films" },
  { key: "series", title: "Séries" },
];

async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return ANIMOFLIX_CATALOGS.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

// ---------------------------------------------------------------------
// 2. Contenu d'une rubrique
// ---------------------------------------------------------------------
function matchesCatalogMetadata(anchor, category) {
  if (category === "catalogue" || category === "nouveautes") return true;
  const text = String(anchor.text || "").replace(/\s+/g, " ").toLowerCase();
  if (category === "ongoing") return text.indexOf("en cours") !== -1;
  if (category === "vostfr") return text.indexOf("vostfr") !== -1;
  if (category === "vf") return /(^|[^a-z])vf([^a-z]|$)/i.test(text);
  if (category === "films") return /type\s*film/i.test(text);
  if (category === "series") return /type\s*s[ée]rie/i.test(text);
  return true;
}

async function getMainPage(page, category) {
  const url =
    category === "nouveautes" && page === 1
      ? BASE + "/"
      : BASE + "/catalogue/?page=" + page;

  const body = await ES.http.get(url, BASE + "/");
  const seen = new Set();
  const items = [];

  for (const a of ES.doc(body, BASE).select('a[href*="/anime/"]')) {
    if (!matchesCatalogMetadata(a, category)) continue;
    const slug = slugOf(a.href);
    // On ne garde que les liens de fiche : /anime/<slug>/ et rien de plus.
    // Les liens d'episode pointent plus profond et feraient des doublons.
    if (!slug || seen.has(slug)) continue;
    const rest = String(a.href).split("/anime/" + slug)[1] || "";
    if (rest.replace(/\//g, "").length > 0) continue;

    const title = (a.first("img")?.attr("alt") || a.text || "").trim();
    if (!title) continue;
    seen.add(slug);
    items.push({
      id: animeUrl(slug),
      title: title,
      url: animeUrl(slug),
      posterUrl: a.first("img")?.attr("src") || coverFor(slug),
      type: "ANIME",
    });
  }

  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
// 3. Recherche — endpoint JSON, bien plus sur que l'analyse HTML
// ---------------------------------------------------------------------
async function search(query, page, filters) {
  if (page > 1) return { items: [], page: page, hasNextPage: false };

  const body = await ES.http.get(
    BASE + "/search-autocomplete.php?q=" + encodeUrl(query),
    BASE + "/"
  );

  let rows = [];
  try {
    rows = JSON.parse(body) || [];
  } catch (e) {
    ES.log("recherche : reponse non JSON (" + String(body).slice(0, 60) + ")");
    return { items: [], page: page, hasNextPage: false };
  }

  const items = rows
    .filter((r) => r && r.slug)
    .map((r) => ({
      id: animeUrl(r.slug),
      title: String(r.title || r.slug).trim(),
      // title2 porte les titres alternatifs, separes par des virgules.
      altTitles: String(r.title2 || "")
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean),
      url: animeUrl(r.slug),
      posterUrl: r.cover ? BASE + "/covers/" + r.cover : coverFor(r.slug),
      type: "ANIME",
    }));

  return { items: items, page: page, hasNextPage: false };
}

// ---------------------------------------------------------------------
// 4. Fiche detaillee
// ---------------------------------------------------------------------
async function load(url) {
  const slug = slugOf(url);
  if (!slug) return null;

  const pageUrl = animeUrl(slug);
  const body = await ES.http.get(pageUrl, BASE + "/");
  const d = ES.doc(body, BASE);

  const title = (d.first("h1")?.text || "")
    .replace(/\s*-\s*Tous les épisodes.*$/i, "")
    .trim();

  const synopsis = (
    d.first('meta[property="og:description"]')?.attr("content") ||
    d.first('meta[name="description"]')?.attr("content") ||
    ""
  ).trim();

  // Genres : pastilles de la fiche, avec repli sur le JSON-LD. Deux voies
  // parce que la mise en page change plus souvent que les donnees
  // structurees, et l'inverse arrive aussi.
  let genres = d
    .select(".hero-genres .genre-pill")
    .map((e) => (e.text || "").trim())
    .filter(Boolean);
  if (genres.length === 0) {
    const ld = ES.firstMatch(/"genre"\s*:\s*\[([^\]]*)\]/, body);
    if (ld) {
      genres = ld
        .split(",")
        .map((s) => s.replace(/^\s*"|"\s*$/g, "").trim())
        .filter(Boolean);
    }
  }

  // Les sections sont les liens /anime/<slug>/<section>/ d'un seul segment.
  const sections = [];
  const seenSection = new Set();
  for (const a of d.select('a[href*="/anime/' + slug + '/"]')) {
    const rest = String(a.href).split("/anime/" + slug + "/")[1] || "";
    const parts = rest.split("/").filter(Boolean);
    if (parts.length !== 1) continue;
    const sec = parts[0];
    // "scan" n'est pas de la video : on l'ecarte au lieu de proposer une
    // saison qui ne lira jamais rien.
    if (sec === "scan" || seenSection.has(sec)) continue;
    seenSection.add(sec);
    sections.push(sec);
  }
  if (sections.length === 0) sections.push("vostfr");

  const seasons = [];
  let number = 0;
  for (const sec of sections) {
    number++;
    const episodes = await fetchSectionEpisodes(slug, sec, number);
    if (episodes.length === 0) continue;
    seasons.push({
      number: number,
      name: SECTION_LABELS[sec] || sec.replace(/-/g, " "),
      episodes: episodes,
    });
  }

  return {
    id: pageUrl,
    url: pageUrl,
    title: title || slug.replace(/-/g, " "),
    synopsis: synopsis,
    posterUrl:
      d.first('meta[property="og:image"]')?.attr("content") || coverFor(slug),
    bannerUrl: d.first('meta[property="og:image"]')?.attr("content") || null,
    type: "ANIME",
    genres: genres,
    status: null,
    seasons: seasons,
  };
}

/**
 * Episodes d'une section. Le site publie VF et VOSTFR cote a cote dans la
 * meme page ; on fusionne par numero et on retient les deux adresses, pour
 * que le choix de langue reste possible au moment de la lecture.
 */
async function fetchSectionEpisodes(slug, section, seasonNumber) {
  const url = BASE + "/anime/" + slug + "/" + section + "/";
  let body = "";
  try {
    body = await ES.http.get(url, animeUrl(slug));
  } catch (e) {
    ES.log("section illisible " + section + " : " + e);
    return [];
  }

  const byNumber = new Map();
  for (const a of ES.doc(body, BASE).select('a[href*="/episode-"]')) {
    const href = String(a.href || "");
    if (href.indexOf("/anime/" + slug + "/" + section + "/") === -1) continue;
    const m = href.match(/\/(vf|vostfr)\/episode-(\d+)/i);
    if (!m) continue;
    const lang = m[1].toLowerCase();
    const num = parseInt(m[2], 10);
    if (!num) continue;

    const entry = byNumber.get(num) || { number: num, vf: null, vostfr: null };
    if (lang === "vf") entry.vf = href;
    else entry.vostfr = href;
    byNumber.set(num, entry);
  }

  return [...byNumber.values()]
    .sort((a, b) => a.number - b.number)
    .map((e) => ({
      id: slug + "/" + section + "/" + e.number,
      number: e.number,
      season: seasonNumber,
      title: "Épisode " + e.number,
      data: ES.hex.encode(
        JSON.stringify({ vf: e.vf, vostfr: e.vostfr, slug: slug })
      ),
    }));
}

// ---------------------------------------------------------------------
// 5. Liens de lecture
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

  // On tente les deux langues : l'application regroupe ensuite les pistes
  // par langue audio, donc proposer les deux est un gain, pas un bruit.
  const pages = [];
  if (info.vostfr) pages.push({ url: info.vostfr, lang: "VOSTFR" });
  if (info.vf) pages.push({ url: info.vf, lang: "VF" });
  if (pages.length === 0) return [];

  const out = [];
  for (const page of pages) {
    let body = "";
    try {
      body = await ES.http.get(page.url, animeUrl(info.slug || ""));
    } catch (e) {
      ES.log("page d'episode illisible : " + e);
      continue;
    }

    const d = ES.doc(body, BASE);
    const embeds = [];

    // Voie principale : le selecteur de lecteur de la page.
    for (const opt of d.select("select#epLecteurSelect option[value]")) {
      const v = opt.attr("value") || "";
      if (v.startsWith("http")) {
        embeds.push({ url: v, host: opt.attr("data-raw-host") || "" });
      }
    }

    // Replis : iframe, puis la balise og:video. Utile si le site change son
    // selecteur — on degrade au lieu de ne rien rendre.
    if (embeds.length === 0) {
      for (const f of d.select("iframe[src]")) {
        const v = f.attr("src") || "";
        if (v.startsWith("http")) embeds.push({ url: v, host: "" });
      }
      const og = d.first('meta[property="og:video"]')?.attr("content") || "";
      if (og.startsWith("http")) embeds.push({ url: og, host: "" });
    }

    if (embeds.length === 0) {
      ES.log("aucun lecteur trouvé sur " + page.url);
      continue;
    }

    const urls = [...new Set(embeds.map((e) => e.url))];
    const links = await ES.resolveAll(urls, page.url);
    for (const link of links) {
      out.push(
        Object.assign({}, link, {
          audioLang: page.lang === "VF" ? "VF" : "VOSTFR",
        })
      );
    }
  }

  return out;
}


async function settings() {
  return [{
    key: "hidden_catalogs", title: "Catalogues masqués",
    summary: "Choisir les rubriques à ne pas afficher",
    type: "MULTI_LIST", defaultValue: "",
    options: ANIMOFLIX_CATALOGS.map((catalog) => catalog.title), category: "Catalogues",
  }];
}
