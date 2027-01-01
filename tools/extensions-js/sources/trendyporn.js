// @manifest {"id":"dev.endlesssea.ext.trendyporn","name":"TrendyPorn","version":10,"versionName":"2.0.0","apiVersion":1,"languages":["en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos pour adultes depuis TrendyPorn (18+)","en":"Adult videos from TrendyPorn (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/trendyporn.png","sourceUrl":"https://www.trendyporn.com"}

// =====================================================================
// TRENDYPORN — https://www.trendyporn.com   (18+)
//
// Reconnu en direct le 12/12 :
//  - listes   : /, /most-viewed/, /top-rated/, /latest-updates/ (+ /N/)
//  - cartes   : a.video-link[href][title] + img.lazy
//  - fiche    : /video/<slug>-<id>.html
//  - lecture  : <source src="https://videos.trendyporn.com/…mp4?md5=…
//               &expires=…"> — MP4 direct, signe et horodate.
//
// L'adresse de lecture EXPIRE (parametre `expires`, environ une heure).
// On la relit donc a chaque lecture plutot que de la memoriser dans la
// charge utile de l'episode : un lien mis en cache donnerait un echec
// de lecture quelques minutes plus tard.
// =====================================================================

const BASE = "https://www.trendyporn.com";

// Rubriques relevees dans le menu du site ; « latest-updates » n'existe
// pas, c'est « most-recent ».
const CATEGORIES = [
  { key: "most-recent", title: "Les plus récentes" },
  { key: "most-viewed", title: "Les plus vues" },
  { key: "top-rated", title: "Les mieux notées" },
  { key: "longest", title: "Les plus longues" },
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
  // Le theme utilise `class="lazy"` : la vraie adresse est dans data-src.
  for (const attr of ["data-src", "data-original", "src"]) {
    const v = (img.attr(attr) || "").trim();
    if (v && v.indexOf("data:") !== 0) return ES.absUrl(BASE, v);
  }
  return null;
}

function cardsFrom(body) {
  const seen = new Set();
  const items = [];

  for (const a of ES.doc(body, BASE).select("a.video-link")) {
    const url = ES.absUrl(BASE, String(a.href || "")).split("?")[0];
    if (url.indexOf("/video/") === -1 || seen.has(url)) continue;

    const img = a.first("img");
    const title = deEntity(a.attr("title") || img?.attr("alt") || a.text);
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
  return CATEGORIES.map((c) => ({ key: c.key, title: c.title }));
}

async function getMainPage(page, category) {
  const key = category || "most-recent";
  const url = BASE + "/" + key + "/" + (page > 1 ? page + "/" : "");
  const body = await ES.http.get(url, BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  if (!q) return { items: [], page: page, hasNextPage: false };

  const slug = encodeUrl(q.replace(/\s+/g, "-").toLowerCase());
  const url = BASE + "/search/" + slug + "/" + (page > 1 ? page + "/" : "");

  let res = null;
  try {
    res = await ES.http.getFull(url, BASE + "/");
  } catch (e) {
    ES.log("recherche en échec : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  if (res.code && res.code >= 400) {
    ES.log("aucun résultat pour « " + q + " » (statut " + res.code + ")");
    return { items: [], page: page, hasNextPage: false };
  }

  const items = cardsFrom(res.body || "");
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
async function load(url) {
  const pageUrl = String(url || "").split("?")[0];
  if (!pageUrl) return null;

  const body = await ES.http.get(pageUrl, BASE + "/");
  const d = ES.doc(body, BASE);

  // og:title EN PREMIER : le <h1> de ce gabarit contient le nom du site
  // (« Trendy Porn »), pas le titre de la video — toutes les fiches
  // s'appelaient pareil.
  const title = deEntity(
    d.first('meta[property="og:title"]')?.attr("content") ||
      d.first("h1")?.text ||
      ""
  );

  const poster =
    (d.first("video#video")?.attr("poster") || "").trim() ||
    (d.first('meta[property="og:image"]')?.attr("content") || "").trim() ||
    null;

  // Les etiquettes sont des liens /tag/<nom>/ ; quand le gabarit ne les
  // rend pas, la balise meta keywords porte la meme liste.
  let genres = [
    ...new Set(
      d
        .select('a[href*="/tag/"]')
        .map((e) => deEntity(e.text))
        .filter((t) => t && t.length > 1 && t.length < 24)
    ),
  ].slice(0, 6);

  if (genres.length === 0) {
    genres = deEntity(d.first('meta[name="keywords"]')?.attr("content") || "")
      .split(",")
      .map((t) => t.trim())
      .filter((t) => t && t.length < 24)
      .slice(0, 6);
  }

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
            // On ne retient que l'adresse de la PAGE : le lien de lecture
            // porte un `expires` et serait perime s'il etait memorise.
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

    const label = el.attr("label") || el.attr("res") || "";
    out.push({
      url: u,
      streamType: "MP4",
      quality: ES.quality(label || u),
      server: "TrendyPorn" + (label ? " " + label : ""),
      headers: headers,
      subtitles: [],
      audioLang: "VO",
    });
  }

  // Repli : un MP4 en clair ailleurs dans la page.
  if (out.length === 0) {
    const mp4 = ES.firstMatch(
      /(https?:\/\/videos\.trendyporn\.com\/[^"'\s]+\.mp4[^"'\s]*)/,
      body
    );
    if (mp4) {
      out.push({
        url: deEntity(mp4),
        streamType: "MP4",
        quality: ES.quality(mp4),
        server: "TrendyPorn",
        headers: headers,
        subtitles: [],
        audioLang: "VO",
      });
    }
  }

  if (out.length === 0) ES.log("aucune source trouvée sur " + pageUrl);
  return out;
}
