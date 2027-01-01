// @manifest {"id":"dev.endlesssea.ext.noodlemagazine","name":"Noodle Magazine","version":11,"versionName":"2.0.0","apiVersion":1,"languages":["en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos pour adultes depuis Noodle Magazine (18+)","en":"Adult videos from Noodle Magazine (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/noodlemagazine.png","sourceUrl":"https://noodlemagazine.com"}

// =====================================================================
// NOODLE MAGAZINE — https://noodlemagazine.com   (18+)
//
// Reconnu en direct le 12/12 :
//  - listes   : /video/<terme>?p=N  et la page d'accueil
//  - cartes   : a.item_link[href^="/watch/"] + img.lazyload
//  - fiche    : /watch/<id>
//  - lecture  : la page porte `window.playlist = { sources: [ … ] }`
//               avec un MP4 signe par qualite (240 / 360 / 480 / 720…)
//               servi par cdn.pvvstream.pro.
//
// PIEGE : le JSON est insere dans du JavaScript, donc les esperluettes
// y sont echappees en \u0026. Sans les retablir, l'adresse perd ses
// parametres `rs`, `rb` et `secure` — le CDN repond alors 403 et on
// croit a tort que la source est morte.
// =====================================================================

const BASE = "https://noodlemagazine.com";

const CATEGORIES = [
  { key: "new", title: "Nouveautés" },
  { key: "popular", title: "Populaires" },
  { key: "amateur", title: "Amateur" },
  { key: "asian", title: "Asiatiques" },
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
  // Le theme utilise lazyload : la vraie adresse est dans data-src.
  for (const attr of ["data-src", "data-original", "src"]) {
    const v = (img.attr(attr) || "").trim();
    if (v && v.indexOf("data:") !== 0) return ES.absUrl(BASE, v);
  }
  return null;
}

function cardsFrom(body) {
  const seen = new Set();
  const items = [];

  for (const a of ES.doc(body, BASE).select('a[href^="/watch/"]')) {
    const url = ES.absUrl(BASE, String(a.href || "")).split("?")[0];
    if (url.indexOf("/watch/") === -1 || seen.has(url)) continue;

    const img = a.first("img");
    const title = deEntity(
      a.attr("title") || img?.attr("alt") || a.first("div.title")?.text || a.text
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
  return CATEGORIES.map((c) => ({ key: c.key, title: c.title }));
}

async function getMainPage(page, category) {
  const key = category || "new";
  // Le site n'a pas de rubriques a proprement parler : /video/<terme>
  // sert aussi bien de liste thematique que de recherche.
  const url = BASE + "/video/" + encodeUrl(key) + (page > 1 ? "?p=" + page : "");
  const body = await ES.http.get(url, BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  if (!q) return { items: [], page: page, hasNextPage: false };

  const url =
    BASE + "/video/" + encodeUrl(q) + (page > 1 ? "?p=" + page : "");
  let body = "";
  try {
    body = await ES.http.get(url, BASE + "/");
  } catch (e) {
    ES.log("recherche en échec : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  // Sans resultat, le site rend 200 avec 24 vignettes de suggestion et le
  // meme titre « <Terme> - found videos » : rien ne distingue l'echec du
  // succes, sauf le conteneur de resultats #list_videos, present uniquement
  // quand il y a VRAIMENT des resultats. On vise l'ATTRIBUT id : le mot
  // « list_videos » figure aussi dans la feuille de style des deux pages.
  if (body.indexOf(`id="list_videos"`) === -1) {
    ES.log("aucun résultat pour « " + q + " »");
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
    null;

  const genres = d
    .select('a[href^="/video/"]')
    .map((e) => deEntity(e.text))
    .filter((t) => t && t.length > 1 && t.length < 24)
    .slice(0, 6);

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

  // Les adresses vivent dans window.playlist, insere dans du JavaScript :
  // les esperluettes y sont echappees en \u0026. Les retablir est
  // OBLIGATOIRE, sinon l'adresse perd sa signature et le CDN rend 403.
  const unescaped = body.replace(/\\u0026/g, "&").replace(/\\\//g, "/");

  const files = ES.allMatches(
    /"file"\s*:\s*"([^"]+\.mp4[^"]*)"/g,
    unescaped
  );
  const labels = ES.allMatches(/"label"\s*:\s*"(\d{3,4})"/g, unescaped);

  for (let i = 0; i < files.length; i++) {
    const u = String(files[i] || "").trim();
    if (!u || u.indexOf("http") !== 0 || seen.has(u)) continue;
    seen.add(u);

    const label = labels[i] ? labels[i] + "p" : "";
    out.push({
      url: u,
      streamType: "MP4",
      quality: ES.quality(label),
      server: "Noodle " + (label || "?"),
      headers: headers,
      subtitles: [],
      audioLang: "VO",
      _px: ES.intOf(labels[i] || "", 0),
    });
  }

  if (out.length === 0) {
    ES.log("window.playlist introuvable ou vide sur " + pageUrl);
    return [];
  }

  out.sort((a, b) => b._px - a._px);
  return out.map(({ _px, ...link }) => link);
}
