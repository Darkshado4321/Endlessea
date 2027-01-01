// @manifest {"id":"dev.endlesssea.ext.cinetimes","name":"Cinetimes","version":3,"versionName":"1.1.1","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES"],"permissions":["INTERNET"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Films du domaine public et libres de droits, lus depuis Internet Archive","en":"Public-domain and freely licensed films, served from the Internet Archive"},"nsfw":false,"sourceUrl":"https://cinetimes.org"}

// =====================================================================
// CINETIMES — films du domaine public et libres de droits.
//
// Le site ne stocke aucune video : chaque fiche integre un lecteur
// Internet Archive (`archive.org/embed/<id>`). On remonte donc jusqu'a
// l'API de metadonnees d'Archive, qui rend les fichiers reels, et on
// joue le MP4 directement. Pas d'hote intermediaire, pas de captcha.
// =====================================================================

const BASE = "https://cinetimes.org";
const IA = "https://archive.org";

// Le site sert la meme fiche sous /fr/, /en/, /es/... On reste en francais.
const LANG = "fr";

// Cinetimes sert désormais plusieurs catalogues éditoriaux en HTML, en plus
// des sélections /s/<slug>. Chaque route est déclarée explicitement : aucune
// catégorie synthétique n'est fabriquée à partir d'une API externe.
const CATALOGS = [
  { key: "staff-picks", title: "Sélection de la semaine", path: "/en/staff-picks", type: "MOVIE" },
  { key: "popular", title: "Les plus populaires", path: "/en/popular", type: "MOVIE" },
  { key: "tv-shows", title: "Séries TV", path: "/en/tv-shows", type: "SERIES" },
  { key: "youtube-views", title: "Populaires sur YouTube", path: "/en/youtube-views", type: "MOVIE" },
  { key: "films-comiques", title: "Films comiques", path: "/s/films-comiques", type: "MOVIE" },
  { key: "guerre", title: "Guerre", path: "/s/guerre", type: "MOVIE" },
  { key: "louis-de-funes", title: "Louis de Funès", path: "/s/louis-de-funes", type: "MOVIE" },
  { key: "jean-gabin", title: "Jean Gabin", path: "/s/jean-gabin", type: "MOVIE" },
];

async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return CATALOGS.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

// ---------------------------------------------------------------------
// Analyse d'une grille de cartes. La meme structure sert la recherche,
// l'accueil et les pages de genre.
// ---------------------------------------------------------------------
function parseCards(html, mediaType) {
  return ES.doc(html, BASE)
    .select(".movie-list-item-container")
    .map((card) => {
      const a = card.first('a[href]');
      if (!a) return null;
      const href = ES.absUrl(BASE, a.attr("href"));
      if (!href || href.indexOf("/t/") === -1) return null;

      const img = card.first("img");
      // Le titre est porte par l'attribut `title` du lien, plus propre
      // que le texte, qui traine des espaces et parfois l'annee.
      const title = (a.attr("title") || card.first("img")?.attr("title") || "").trim();
      if (!title) return null;

      return {
        id: href,
        title: title,
        url: href,
        posterUrl: img?.attr("src") || null,
        type: mediaType || "MOVIE",
      };
    })
    .filter((it) => it);
}

async function getMainPage(page, category) {
  const catalog = CATALOGS.find((entry) => entry.key === category) || CATALOGS[0];
  const url = BASE + catalog.path + (page > 1 ? "?page=" + page : "");
  const body = await ES.http.get(url, BASE + "/");
  const items = parseCards(body, catalog.type);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
// Garde-fou de pertinence.
//
// Le moteur du site est volontairement approximatif : interroge avec un
// mot inexistant, il rend quand meme une soixantaine de suggestions. Sans
// filtre, une recherche sans resultat remonterait des films sans aucun
// rapport. On ne garde donc les suggestions que si au moins un titre
// partage un mot avec la requete.
// ---------------------------------------------------------------------
function fold(s) {
  return String(s || "")
    .toLowerCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[^a-z0-9 ]+/g, " ");
}

function looksRelevant(query, items) {
  const words = fold(query).split(/\s+/).filter((w) => w.length >= 3);
  if (!words.length) return true;             // requete trop courte : on fait confiance au site
  return items.some((it) => {
    const t = fold(it.title);
    return words.some((w) => t.indexOf(w) >= 0);
  });
}

async function search(query, page) {
  const url = BASE + "/search?query=" + encodeURIComponent(query) + "&page=" + page;
  const body = await ES.http.get(url, BASE + "/");
  const items = parseCards(body).map((item) => {
    if (/-s(?:-|$|\/)/i.test(item.url)) item.type = "SERIES";
    return item;
  });
  if (!looksRelevant(query, items)) return { items: [], page: page, hasNextPage: false };
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
// Fiche : titre, affiche, synopsis, et surtout l'identifiant Archive.
// ---------------------------------------------------------------------
async function load(url) {
  const body = await ES.http.get(url, BASE + "/");
  const doc = ES.doc(body, BASE);

  const ogTitle = doc.first('meta[property="og:title"]')?.attr("content") || "";
  const h1 = (doc.first("h1")?.text || "").trim();

  // og:title vaut « Titre (1910) - Cinetimes » : l'annee s'y lit bien.
  const year = ES.intOf(ES.firstMatch(/\((\d{4})\)/, ogTitle));
  const title = h1 || ogTitle.replace(/\s*\(\d{4}\)\s*-\s*Cinetimes\s*$/, "").trim();

  const poster = doc.first('meta[property="og:image"]')?.attr("content") || null;
  const synopsis = doc.first('meta[property="og:description"]')?.attr("content") || null;

  // Deux formes de lecteur coexistent sur le site :
  //  - une iframe Internet Archive (`archive.org/embed/<id>`) ;
  //  - un lecteur Plyr alimente par un <source src="..."> direct, le plus
  //    souvent un fichier Wikimedia Commons.
  // On releve les deux ici, pour que loadLinks n'ait pas a recharger la page.
  const iaId = ES.firstMatch(/archive\.org\/embed\/([^"'?&\/]+)/, body);
  const direct = ES.firstMatch(/<source[^>]+src="([^"]+)"/, body);

  return {
    id: url,
    url: url,
    title: title,
    synopsis: synopsis,
    posterUrl: poster,
    type: "MOVIE",
    year: year,
    episodes: [
      {
        id: url,
        number: 1,
        title: title,
        // `iaId` peut manquer si la fiche n'a pas encore de copie en ligne :
        // loadLinks le signalera plutot que de planter ici.
        data: ES.hex.encode(JSON.stringify({ iaId: iaId, direct: direct, pageUrl: url })),
      },
    ],
  };
}

// ---------------------------------------------------------------------
// Lecture : l'API de metadonnees d'Archive rend la liste des fichiers.
// On garde les pistes video, on les classe de la meilleure a la moindre.
// ---------------------------------------------------------------------
async function loadLinks(payloadJson) {
  const payload = JSON.parse(payloadJson);
  const data = JSON.parse(ES.hex.decode(payload.data || payload));
  // Lecteur direct : un seul fichier, deja pret a jouer.
  if (!data.iaId && data.direct) {
    const h = ES.intOf(ES.firstMatch(/(\d{3,4})p/, data.direct));
    return [
      {
        url: data.direct,
        streamType: "PROGRESSIVE",
        quality: ES.quality(h ? h + "p" : ""),
        server: ES.http.hostOf(data.direct) || "Direct",
        headers: {},
        audioLang: "VO",
      },
    ];
  }

  if (!data.iaId) return [];

  const raw = await ES.http.get(IA + "/metadata/" + data.iaId, BASE + "/");
  let meta;
  try {
    meta = JSON.parse(raw);
  } catch (e) {
    ES.log("cinetimes: metadonnees Archive illisibles pour " + data.iaId);
    return [];
  }

  const files = meta.files || [];
  const out = [];

  for (const f of files) {
    const name = f.name || "";
    if (!/\.(mp4|m4v|ogv|mkv|webm)$/i.test(name)) continue;

    // La hauteur est donnee par Archive quand elle est connue ; sinon on
    // retombe sur le nom du fichier, qui porte souvent « 480p ».
    const h = ES.intOf(f.height) || ES.intOf(ES.firstMatch(/(\d{3,4})[pP]/, name));

    out.push({
      url: IA + "/download/" + data.iaId + "/" + encodeURIComponent(name),
      streamType: "PROGRESSIVE",
      quality: ES.quality(h ? h + "p" : ""),
      server: "Internet Archive",
      headers: {},
      // Archive ne protege pas ses fichiers : pas de referer a forger.
      audioLang: "VO",
    });
  }

  // Meilleure definition en tete.
  out.sort((a, b) => (b.quality?.pixels || 0) - (a.quality?.pixels || 0));
  return out;
}

async function settings() {
  return [{
    key: "hidden_catalogs", title: "Catalogues masqués",
    summary: "Choisir les rubriques à ne pas afficher",
    type: "MULTI_LIST", defaultValue: "",
    options: CATALOGS.map((catalog) => catalog.title), category: "Catalogues",
  }];
}

globalThis.categories = categories;
globalThis.getMainPage = getMainPage;
globalThis.search = search;
globalThis.load = load;
globalThis.loadLinks = loadLinks;
globalThis.settings = settings;
