// @manifest {"id":"dev.endlesssea.ext.xvideos","name":"XVideos","version":11,"versionName":"2.0.0","apiVersion":1,"languages":["en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos pour adultes depuis XVideos (18+)","en":"Adult videos from XVideos (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/xvideos.png","sourceUrl":"https://www.xvideos.com"}

// =====================================================================
// XVIDEOS — https://www.xvideos.com   (18+)
//
// Reconnu en direct le 12/12 :
//  - listes   : /new/N, /best/<AAAA-MM>, /c/<categorie>/N
//  - cartes   : div.thumb-block > div.thumb a[href^="/video"]
//  - fiche    : /video<id>/<slug> ou /video.<hash>/<id>/<n>/<slug>
//  - lecture  : la page appelle en clair
//                 setVideoUrlLow('…mp4') / setVideoUrlHigh('…mp4')
//                 setVideoHLS('…m3u8')
//               Aucun chiffrement : les trois sont utilisables tels quels.
// =====================================================================

const BASE = "https://www.xvideos.com";

// Chemins releves sur le site : « /new » seul rend 404, la premiere page
// est « / » et la pagination commence a « /new/2 ». Les categories ont un
// identifiant numerique accole (/c/Amateur-65), un simple nom ne marche pas.
const CATEGORIES = [
  { key: "new", title: "Nouveautés" },
  { key: "best", title: "Les meilleures" },
  { key: "amateur", title: "Amateur" },
  { key: "anal", title: "Anal" },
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

function pathFor(category, page) {
  if (category === "best") return page > 1 ? "/best/" + page : "/best";
  if (category === "amateur") return "/c/Amateur-65" + (page > 1 ? "/" + page : "");
  if (category === "anal") return "/c/Anal-12" + (page > 1 ? "/" + page : "");
  // « /new » n'existe pas : la page 1 est la racine.
  return page > 1 ? "/new/" + page : "/";
}

function pickImage(img) {
  if (!img) return null;
  for (const attr of ["data-src", "data-original", "src"]) {
    const v = (img.attr(attr) || "").trim();
    if (v && v.indexOf("data:") !== 0) return ES.absUrl(BASE, v);
  }
  return null;
}

function cardsFrom(body) {
  const seen = new Set();
  const items = [];
  const d = ES.doc(body, BASE);

  for (const card of d.select("div.thumb-block")) {
    const a = card.first('a[href*="/video"]');
    if (!a) continue;
    const href = String(a.href || "").split("?")[0];
    // Les pages de profil (/profiles/…) et de categorie portent aussi des
    // liens : on exige un chemin de video.
    if (!/\/video[.\d]/.test(href)) continue;
    const url = ES.absUrl(BASE, href);
    if (seen.has(url)) continue;

    const titleEl = card.first("p.title a") || card.first("p.title") || a;
    const title = deEntity(titleEl.attr("title") || titleEl.text);
    if (!title || title.length < 2) continue;

    seen.add(url);
    items.push({
      id: url,
      title: title,
      url: url,
      posterUrl: pickImage(card.first("img")),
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
  const body = await ES.http.get(BASE + pathFor(category, page), BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = encodeUrl(String(query || "").trim());
  if (!q) return { items: [], page: page, hasNextPage: false };

  // La pagination de la recherche commence a 0.
  const url = BASE + "/?k=" + q + (page > 1 ? "&p=" + (page - 1) : "");
  let body = "";
  try {
    body = await ES.http.get(url, BASE + "/");
  } catch (e) {
    ES.log("recherche en échec : " + e);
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
    d.first("h2.page-title")?.text ||
      d.first('meta[property="og:title"]')?.attr("content") ||
      d.first("h1")?.text ||
      ""
  );

  const poster =
    (d.first('meta[property="og:image"]')?.attr("content") || "").trim() ||
    ES.firstMatch(/html5player\.setThumbUrl\('([^']+)'/, body) ||
    null;

  // Les liens /c/<Categorie> sont le MENU du site, identique sur toutes
  // les pages : on ne garde que les etiquettes propres a la video,
  // marquees par la classe `is-keyword`.
  const genres = [
    ...new Set(
      d
        .select("a.is-keyword")
        .map((e) => deEntity(e.text))
        .filter((t) => t && t.length > 1 && t.length < 24)
    ),
  ].slice(0, 6);

  return {
    id: pageUrl,
    url: pageUrl,
    title: title,
    // og:description est vide sur ce site : on retombe sur la description
    // meta classique.
    synopsis: deEntity(
      d.first('meta[property="og:description"]')?.attr("content") ||
        d.first('meta[name="description"]')?.attr("content") ||
        ""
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

  const push = (raw, type, label, server) => {
    const u = String(raw || "").trim();
    if (!u || u.indexOf("http") !== 0 || seen.has(u)) return;
    seen.add(u);
    out.push({
      url: u,
      streamType: type,
      quality: ES.quality(label),
      server: server,
      headers: headers,
      subtitles: [],
      audioLang: "VO",
    });
  };

  push(
    ES.firstMatch(/setVideoHLS\('([^']+)'/, body),
    "HLS",
    "",
    "XVideos (auto)"
  );
  push(
    ES.firstMatch(/setVideoUrlHigh\('([^']+)'/, body),
    "MP4",
    "720p",
    "XVideos HD"
  );
  push(
    ES.firstMatch(/setVideoUrlLow\('([^']+)'/, body),
    "MP4",
    "360p",
    "XVideos SD"
  );

  if (out.length === 0) ES.log("aucune source trouvée sur " + pageUrl);
  return out;
}
