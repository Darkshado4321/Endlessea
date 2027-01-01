// @manifest {"id":"dev.endlesssea.ext.hqporner","name":"HQPorner","version":12,"versionName":"2.0.0","apiVersion":1,"languages":["en","fr"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos HD pour adultes depuis HQPorner (18+)","en":"HD adult videos from HQPorner (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/hqporner.png","sourceUrl":"https://hqporner.com"}

// =====================================================================
// HQPORNER — https://hqporner.com   (18+)
//
// Chaine VALIDEE EN DIRECT (gabarit mobile) :
//  1. liste  `/`, `/hdporn/N`, `/top/N`, `/category/<nom>/N`
//     cartes `<div class="img-container"><a href="/hdporn/*.html">
//     <img src="//fastporndelivery.hqporner.com/..." alt="Titre"/>` ;
//  2. fiche  `/hdporn/{id}-{slug}.html` -> `<iframe src="//mydaddy.cc/
//     video/{hash}/">` ;
//  3. lecteur -> `//s1.bigcdn.cc/pubs/{hash}/{360|720|1080}.mp4`.
//
// ★ L'AGENT UTILISATEUR DECIDE DE TOUT. Avec un agent Chrome de bureau
// le site rend un 403 Cloudflare, et c'est ce qui avait fait croire au
// portage que le site etait inaccessible. Avec l'agent Android de
// l'application (HttpClients.USER_AGENT) il rend 200 et SERT UN AUTRE
// GABARIT : pas de `<section class="box feature">` ni de
// `meta-data-title`, qui sont les selecteurs de bureau herites du
// Kotlin. Ces anciens selecteurs ne trouvaient donc RIEN sur mobile.
// Les selecteurs ci-dessous sont ceux du gabarit mobile, verifies sur
// la page d'accueil, une fiche, le lecteur et la recherche.
//
// On conserve ES.http.getOrChallenge : si Cloudflare se durcit, le defi
// est detecte et le WebView de resolution est arme, au lieu d'un
// catalogue vide et muet.
//
// ★ RECHERCHE : une requete sans resultat rend 200 AVEC 24 vignettes
// de suggestion. Seul le titre de page distingue les deux cas :
// « <Terme> Porn HD Videos » quand il y a des resultats, « Can't find »
// quand il n'y en a pas. Teste : nurse 46, librarian 12, yoga 46,
// kitchen 46, "bella noir" 4 ; zzzznopequery et qwxkzjf -> 24
// suggestions + « Can't find ».
// =====================================================================

const BASE = "https://hqporner.com";

const CATEGORIES = [
  { key: "recent", title: "Récentes" },
  { key: "top", title: "Les mieux notées" },
  { key: "1080p-porn", title: "1080p Full HD" },
  { key: "4k-porn", title: "4K Ultra HD" },
  { key: "amateur", title: "Amateur" },
  { key: "milf", title: "MILF" },
  { key: "anal", title: "Anal" },
  { key: "french", title: "Français" },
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

/** `//hote/chemin` et `/chemin` -> adresse absolue. */
function normalize(u) {
  const s = String(u || "").trim();
  if (!s) return "";
  if (s.indexOf("//") === 0) return "https:" + s;
  if (s.indexOf("/") === 0) return BASE + s;
  return s;
}

function pathFor(category, page) {
  const cat = category || "recent";
  if (cat === "recent" || cat === "main") {
    return page <= 1 ? "/" : "/hdporn/" + page;
  }
  if (cat === "top") return page <= 1 ? "/top" : "/top/" + page;
  return page <= 1 ? "/category/" + cat : "/category/" + cat + "/" + page;
}

/**
 * Gabarit mobile : chaque vignette est
 *   <div class="img-container"><a href="/hdporn/..."><img src="..."
 *        alt="Titre"/></a></div>
 * Le titre repete dans le <h2> voisin est identique a l'attribut alt,
 * qu'on prend parce qu'il est dans la meme balise que le lien : aucun
 * risque de desappariement si une vignette publicitaire s'intercale.
 */
function cardsFrom(html) {
  const out = [];
  const seen = new Set();

  for (const anchor of ES.allMatches(
    /<a\s+href="(\/hdporn\/[^"]+\.html)"[^>]*>\s*<img[^>]*>/g,
    html,
    0
  )) {
    const href = ES.firstMatch(/href="(\/hdporn\/[^"]+\.html)"/, anchor);
    if (!href) continue;

    const url = BASE + href;
    if (seen.has(url)) continue;

    const title = deEntity(ES.firstMatch(/alt="([^"]*)"/, anchor) || "");
    if (!title) continue;

    seen.add(url);

    // `src` peut etre un pixel transparent en chargement differe : on
    // prefere data-src quand il existe, et on refuse les data: URI.
    let poster =
      ES.firstMatch(/data-src="([^"]+)"/, anchor) ||
      ES.firstMatch(/<img[^>]+src="([^"]+)"/, anchor) ||
      "";
    if (poster.indexOf("data:") === 0) poster = "";

    out.push({
      id: url,
      title: title.charAt(0).toUpperCase() + title.slice(1),
      url: url,
      posterUrl: poster ? normalize(poster) : null,
      type: "MOVIE",
    });
  }

  return out;
}

/**
 * Vrai quand la page de recherche est un « aucun resultat » deguise :
 * le site repond 200 et garnit la page de 24 suggestions sans le
 * moindre message d'erreur.
 *
 * Le temoin est le titre `<h1 class="main-h1 title">Can't find ...</h1>`,
 * remplace par « <Terme> Porn HD Videos » quand il y a des resultats.
 * On vise ce h1 precis : le PREMIER h1/h2 de la page est le logo
 * (`<h2 class="logo">m.hqporner</h2>`), qui masquerait le temoin.
 */
function isNoResult(html) {
  for (const h of ES.allMatches(
    /<h1[^>]*class="[^"]*main-h1[^"]*"[^>]*>([\s\S]{0,120}?)<\/h1>/g,
    html,
    1
  )) {
    if (/can'?t\s*find/i.test(deEntity(String(h).replace(/<[^>]+>/g, "")))) {
      return true;
    }
  }
  return false;
}

// ---------------------------------------------------------------------
async function categories() {
  return CATEGORIES.map((c) => ({ key: c.key, title: c.title }));
}

async function getMainPage(page, category) {
  let body = "";
  try {
    // getOrChallenge, pas get : sinon un defi Cloudflare rend un
    // catalogue vide sans le moindre message.
    body = await ES.http.getOrChallenge(BASE + pathFor(category, page), BASE + "/");
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("catalogue indisponible : " + e);
    return { items: [], page: page, hasNextPage: false };
  }
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = String(query || "").trim();
  if (!q) return { items: [], page: page, hasNextPage: false };

  const url =
    BASE + "/?q=" + encodeUrl(q) + (page > 1 ? "&p=" + page : "");
  let body = "";
  try {
    body = await ES.http.getOrChallenge(url, BASE + "/");
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("recherche en échec : " + e);
    return { items: [], page: page, hasNextPage: false };
  }

  // Sans ce controle, une recherche infructueuse renverrait 24 videos
  // sans rapport et passerait pour un succes.
  if (isNoResult(body)) {
    return { items: [], page: page, hasNextPage: false };
  }

  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// ---------------------------------------------------------------------
async function load(url) {
  const pageUrl = String(url || "").split("?")[0];
  if (!pageUrl) return null;

  let body = "";
  try {
    body = await ES.http.getOrChallenge(pageUrl, BASE + "/");
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("fiche indisponible : " + e);
    return null;
  }

  const rawTitle = ES.firstMatch(/<h1[^>]*>([\s\S]*?)<\/h1>/, body);
  let title = deEntity(String(rawTitle || "").replace(/<[^>]+>/g, ""));
  if (!title) title = "HQPorner";
  title = title.charAt(0).toUpperCase() + title.slice(1);

  // Le lecteur est un iframe mydaddy / flyflv / hqcdn ; a defaut, le
  // premier iframe de la page.
  const player =
    ES.firstMatch(
      /<iframe[^>]+src="((?:\/\/|https?:\/\/)[^"]*(?:mydaddy|flyflv|hqcdn)[^"]*)"/,
      body
    ) || ES.firstMatch(/<iframe[^>]+src="([^"]+)"/, body);

  const actresses = [
    ...new Set(
      ES.allMatches(/href="\/actress\/[^"]+"[^>]*>([^<]{2,40})</g, body).map(
        (x) => deEntity(x)
      )
    ),
  ]
    .filter(Boolean)
    .slice(0, 8);

  const genres = [
    ...new Set(
      ES.allMatches(/href="\/category\/([a-z0-9-]+)"/g, body).map((x) =>
        String(x).replace(/-/g, " ")
      )
    ),
  ].slice(0, 6);

  // `<span class="meta_data">29m 26s</span>` : on ne retient que la
  // valeur qui ressemble a une duree, les autres meta_data portant la
  // date (« today ») ou du vide.
  const duration =
    ES.allMatches(/<span class="meta_data">([^<]{1,24})<\/span>/g, body, 1)
      .map((x) => deEntity(x))
      .find((x) => /^\d+\s*[hms]/i.test(x) || /\d+m\s*\d+s/i.test(x)) || "";

  const episodes = player
    ? [
        {
          id: pageUrl,
          number: 1,
          season: 1,
          title: title,
          data: ES.hex.encode(JSON.stringify({ player: normalize(player) })),
        },
      ]
    : [];

  return {
    id: pageUrl,
    url: pageUrl,
    title: title,
    synopsis: [
      actresses.length ? "Avec " + actresses.join(", ") + "." : "",
      duration ? "Durée : " + duration + "." : "",
      genres.length ? "Catégories : " + genres.join(", ") + "." : "",
    ]
      .filter(Boolean)
      .join(" "),
    posterUrl: null,
    bannerUrl: null,
    type: "MOVIE",
    genres: genres,
    seasons: episodes.length
      ? [{ number: 1, name: "Vidéo", episodes: episodes }]
      : [],
  };
}

// ---------------------------------------------------------------------
async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);
  let info = {};
  try {
    info = JSON.parse(ES.hex.decode(req.data || "")) || {};
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("charge utile illisible : " + e);
    return [];
  }

  const player = info.player;
  if (!player) return [];

  let body = "";
  try {
    body = await ES.http.getOrChallenge(player, BASE + "/");
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("page du lecteur illisible : " + e);
    return [];
  }

  // Les balises <source> sont ecrites depuis du JavaScript : les quotes
  // et les barres obliques y sont echappees.
  const page = body.replace(/\\"/g, '"').replace(/\\\//g, "/");

  const referer = (ES.http.originOf(player) || BASE) + "/";
  const out = [];
  const seen = new Set();

  for (const raw of ES.allMatches(
    /((?:\/\/|https?:\/\/)[^\s"'<>\\]+?\/(\d{3,4})\.mp4)/g,
    page,
    1
  )) {
    const u = normalize(raw);
    if (!u || seen.has(u)) continue;
    seen.add(u);

    const height = ES.intOf(ES.firstMatch(/\/(\d{3,4})\.mp4/, u) || "", 0);
    out.push({
      url: u,
      streamType: "MP4",
      quality: ES.quality(height + "p"),
      server: "HQPorner " + height + "p",
      headers: { Referer: referer },
      subtitles: [],
      audioLang: "VO",
      _px: height,
    });
  }

  if (out.length > 0) {
    out.sort((a, b) => b._px - a._px);
    return out.map(({ _px, ...link }) => link);
  }

  // Repli : confier l'iframe aux extracteurs integres.
  ES.log("aucun <source> dans le lecteur, repli sur les extracteurs");
  try {
    return await ES.resolveAll([player], BASE + "/");
  } catch (e) {
    // Ne jamais avaler une demande de verification : c'est elle
    // qui declenche le WebView. L'avaler rend un ecran vide.
    if (ES.http.isChallenge(e)) throw e;
    ES.log("repli en échec : " + e);
    return [];
  }
}
