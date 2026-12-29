// @manifest {"id":"dev.endlesssea.ext.pornone","name":"PornOne","version":12,"versionName":"2.1.1","apiVersion":1,"languages":["en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos pour adultes depuis PornOne (18+)","en":"Adult videos from PornOne (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/pornone.png","sourceUrl":"https://pornone.com"}

// =====================================================================
// PORNONE — https://pornone.com   (18+)
//
// Reconnu en direct le 12/12 :
//  - listes   : /, /newest/, /top-rated/, /most-viewed/  (+ ?page=N)
//  - cartes   : div.thumbcont > a[href] + img
//  - fiche    : /<categorie>/<slug>/<id>/
//  - lecture  : <video id="pornone-video-player"> avec plusieurs
//               <source src="…mp4" label="720p"> — MP4 directs, signes
//               et horodates, aucun dechiffrement.
//
// Attention : le `label` du site ne correspond pas toujours a la
// definition reelle du fichier (un « 720p » servait un 1920x1080). On
// deduit donc la qualite du NOM DE FICHIER (…_1920x1080_4000k.mp4)
// quand il la porte, et on retombe sur le label sinon.
// =====================================================================

const BASE = "https://pornone.com";

// /most-viewed/ et /top-rated/ rendent encore 404. /longest/ est en revanche
// une vraie grille (revérifiée séparément) et peut être exposée.
const CATEGORIES = [
  { key: "home", title: "À la une" },
  { key: "newest", title: "Nouveautés" },
  { key: "longest", title: "Les plus longues" },
  { key: "gay", title: "Gay" },
];

  // Entites nommees accentuees (&egrave;, &eacute;…) et numeriques
  // (&#233;, &#xE9;) : le pont HTML ne les decode pas, et les titres
  // francais en sont pleins.
  const NAMED = {
    agrave: "à", acirc: "â", auml: "ä", ccedil: "ç", egrave: "è",
    eacute: "é", ecirc: "ê", euml: "ë", icirc: "î", iuml: "ï",
    ocirc: "ô", ouml: "ö", ugrave: "ù", ucirc: "û", uuml: "ü",
    Agrave: "À", Eacute: "É", Egrave: "È", Ccedil: "Ç",
    laquo: "«", raquo: "»", hellip: "…", mdash: "—", ndash: "–",
    rsquo: "’", lsquo: "‘", ldquo: "“", rdquo: "”", excl: "!",
    deg: "°", eur: "€", pound: "£", middot: "·", times: "×",
  };

function deEntity(raw) {
  return String(raw || "")
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#0?39;|&apos;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&nbsp;/g, " ")
    .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(parseInt(n, 10)))
    .replace(/&([a-zA-Z]+);/g, (m, name) => (name in NAMED ? NAMED[name] : m))
    .trim();
}

function pickImage(img) {
  if (!img) return null;
  for (const attr of ["data-src", "data-original", "src"]) {
    const v = (img.attr(attr) || "").trim();
    if (v && v.indexOf("data:") !== 0) return ES.absUrl(BASE, v);
  }
  return null;
}

/** Pages de service a ne pas confondre avec une fiche. */
const NOT_VIDEOS = new Set([
  "categories", "pornstars", "channels", "login", "register", "contact",
  "shorts", "search", "tags", "newest", "most-viewed", "top-rated",
  "longest", "random", "upload", "terms", "privacy", "dmca",
]);

function cardsFrom(body) {
  const seen = new Set();
  const items = [];
  const d = ES.doc(body, BASE);

  // ATTENTION : div.thumbcont est l'ENFANT du lien, pas l'inverse. Cibler
  // la vignette puis y chercher un <a> ne trouvait rien du tout.
  for (const a of d.select("a.videocard")) {
    const card = a;
    const url = ES.absUrl(BASE, String(a.href || "")).split("?")[0];
    const parts = url.replace(BASE, "").split("/").filter(Boolean);
    // Une fiche a la forme /<categorie>/<slug>/<id>/ : au moins 2 segments
    // et un premier segment qui n'est pas une page de service.
    if (parts.length < 2 || NOT_VIDEOS.has(parts[0])) continue;
    if (seen.has(url)) continue;

    const img = card.first("img.thumbimg") || card.first("img");
    const title = deEntity(
      card.first("div.videotitle")?.text || a.attr("title") || img?.attr("alt")
    );
    if (!title || title.length < 3) continue;

    seen.add(url);
    items.push({
      id: url,
      title: title,
      url: url,
      posterUrl: pickImage(img),
      type: "MOVIE",
    });
  }

  return items;
}

// ---------------------------------------------------------------------
async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return CATEGORIES.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

async function getMainPage(page, category) {
  const key = category || "home";
  const path = key === "home" ? "/" : "/" + key + "/";
  const url = BASE + path + (page > 1 ? "?page=" + page : "");
  const body = await ES.http.get(url, BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = encodeUrl(String(query || "").trim());
  if (!q) return { items: [], page: page, hasNextPage: false };

  // Le formulaire du site poste sur /search?q= ; « /search/<terme>/ »
  // servait silencieusement la page d'accueil.
  const url =
    BASE + "/search?q=" + q + (page > 1 ? "&page=" + page : "");
  let res = null;
  try {
    res = await ES.http.getFull(url, BASE + "/");
  } catch (e) {
    ES.log("recherche en échec : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  const body = res.body || "";

  // Le site rend 200 et affiche « Popular Videos » quand il n'a rien
  // trouve : sans ce controle, « zzzznope » ramenait 53 videos sans
  // aucun rapport. Le marqueur est explicite dans la page.
  if (/No results found for this criteria/i.test(body)) {
    ES.log("aucun résultat pour « " + query + " »");
    return { items: [], page: page, hasNextPage: false };
  }

  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
async function load(url) {
  const pageUrl = String(url || "").split("?")[0];
  if (!pageUrl) return null;

  const body = await ES.http.get(pageUrl, BASE + "/");
  const d = ES.doc(body, BASE);

  const title = deEntity(
    d.first("h1")?.text ||
      d.first('meta[property="og:title"]')?.attr("content") ||
      ""
  );

  const poster =
    (d.first('meta[property="og:image"]')?.attr("content") || "").trim() ||
    (d.first("video#pornone-video-player")?.attr("poster") || "").trim() ||
    null;

  // La fiche ne porte AUCUN lien de categorie : les seuls liens
  // /categories/ sont ceux du menu, tous libelles « Categories ». Les
  // etiquettes utiles sont ailleurs — la meta keywords, et le premier
  // segment de l'adresse qui est la rubrique de la video
  // (/threesome/interracial-threesome/<id>/).
  const fromUrl = pageUrl
    .replace(BASE + "/", "")
    .split("/")
    .filter(Boolean)[0];

  const genres = [
    ...new Set(
      [fromUrl ? fromUrl.replace(/-/g, " ") : null]
        .concat(
          deEntity(d.first('meta[name="keywords"]')?.attr("content") || "")
            .split(",")
            .map((t) => t.trim())
        )
        .filter((t) => t && t.length > 1 && t.length < 24)
    ),
  ].slice(0, 6);

  return {
    id: pageUrl,
    url: pageUrl,
    title: title,
    synopsis: deEntity(
      d.first('meta[property="og:description"]')?.attr("content") || ""
    ),
    posterUrl: poster,
    bannerUrl: poster,
    type: "MOVIE",
    genres: genres,
    seasons: [
      {
        number: 1,
        name: "Vidéo",
        episodes: [
          {
            id: pageUrl,
            number: 1,
            season: 1,
            title: title || "Vidéo",
            data: ES.hex.encode(JSON.stringify({ pageUrl: pageUrl })),
          },
        ],
      },
    ],
  };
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

  const pageUrl = info.pageUrl;
  if (!pageUrl) return [];

  let body = "";
  try {
    body = await ES.http.get(pageUrl, BASE + "/");
  } catch (e) {
    ES.log("page vidéo illisible : " + e);
    return [];
  }

  const headers = { Referer: pageUrl, Origin: BASE };
  const out = [];
  const seen = new Set();

  for (const el of ES.doc(body, BASE).select("source[src]")) {
    const u = String(el.attr("src") || "").trim();
    if (!u || u.indexOf("http") !== 0 || seen.has(u)) continue;
    if (!/\.mp4/i.test(u)) continue;
    seen.add(u);

    // La hauteur reelle est dans le nom de fichier : …_1920x1080_4000k.mp4
    const height = ES.firstMatch(/_\d{3,4}x(\d{3,4})_/, u);
    const label = height ? height + "p" : el.attr("label") || "";

    out.push({
      url: u,
      streamType: "MP4",
      quality: ES.quality(label),
      server: "PornOne " + (label || "?"),
      headers: headers,
      subtitles: [],
      audioLang: "VO",
      _px: ES.intOf(height || el.attr("label") || "", 0),
    });
  }

  if (out.length === 0) {
    ES.log("aucune balise source exploitable sur " + pageUrl);
    return [];
  }

  out.sort((a, b) => b._px - a._px);
  return out.map(({ _px, ...link }) => link);
}


async function settings() {
  return [{
    key: "hidden_catalogs", title: "Catalogues masqués",
    summary: "Choisir les rubriques à ne pas afficher",
    type: "MULTI_LIST", defaultValue: "",
    options: CATEGORIES.map((catalog) => catalog.title), category: "Catalogues",
  }];
}
