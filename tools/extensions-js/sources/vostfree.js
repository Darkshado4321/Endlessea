// @manifest {"id":"dev.endlesssea.ext.vostfree","name":"VostFree","version":15,"versionName":"2.1.1","apiVersion":1,"languages":["fr"],"types":["ANIME","MOVIE","SERIES"],"permissions":["INTERNET","DOWNLOAD","WEBVIEW"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Animes et films en VF et VOSTFR depuis VostFree","en":"Anime and movies in French from VostFree"},"nsfw":false,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/vostfree.png","sourceUrl":"https://vostfree.ws"}

// =====================================================================
// VOSTFREE — https://vostfree.ws (redirige vers ipv4.vostfree.ws)
//
// Site DLE classique. Structure reconnue en direct (12/12) :
//  - rubriques : /animes-vostfr/, /animes-vf/, /films-vf-vostfr/
//  - cartes    : div.shortstory-in, lien a.short-images-link
//  - recherche : POST /index.php?do=search (do, subaction, story)
//  - episodes  : select.new_player_selector > option[value^=buttons_]
//  - lecteurs  : div.button_box#buttons_N contient des div#player_M ;
//                l'ADRESSE n'est PAS dans ces div, elle est dans un
//                div#content_player_M separe, souvent sous forme de simple
//                code a recomposer selon la classe du bouton.
//
// C'est le piege de ce site : lire player_M donne le NOM de l'hebergeur,
// pas son lien. Il faut croiser avec content_player_M.
// =====================================================================

const BASE = "https://vostfree.ws";

/**
 * Recompose l'adresse d'un hebergeur a partir de la classe du bouton et du
 * code brut. Les adresses completes passent telles quelles.
 */
function playerUrl(classAttr, content) {
  const code = String(content || "").trim();
  if (!code) return null;
  if (code.startsWith("http://") || code.startsWith("https://")) return code;
  if (code.startsWith("//")) return "https:" + code;

  const c = String(classAttr || "").toLowerCase();
  const table = [
    ["new_player_uqload", "https://uqload.to/embed-" + code + ".html"],
    ["new_player_sibnet", "https://video.sibnet.ru/shell.php?videoid=" + code],
    ["new_player_vudeo", "https://vudeo.ws/embed-" + code + ".html"],
    ["new_player_ok", "https://www.ok.ru/videoembed/" + code],
    ["new_player_myvi", "https://www.myvi.tv/embed/" + code],
    ["new_player_mp4", "https://www.mp4upload.com/embed-" + code + ".html"],
    ["new_player_doodstream", "https://dood.to/e/" + code],
    ["new_player_streamtape", "https://streamtape.com/e/" + code],
    ["new_player_voe", "https://voe.sx/e/" + code],
    ["new_player_filemoon", "https://filemoon.sx/e/" + code],
    ["new_player_mail", "https://my.mail.ru/video/embed/" + code],
    ["new_player_rutube", "https://rutube.ru/play/embed/" + code],
    [
      "new_player_dailymotion",
      "https://www.dailymotion.com/embed/video/" + code,
    ],
  ];
  for (const [key, built] of table) {
    if (c.indexOf(key) !== -1) return built;
  }
  // Classe inconnue avec un code non-URL : on le signale plutot que de
  // fabriquer une adresse au hasard qui echouerait silencieusement.
  ES.log("lecteur non reconnu (classe=" + c + ", code=" + code.slice(0, 24) + ")");
  return null;
}

/**
 * Lecture des cartes.
 *
 * ATTENTION : le site sert DEUX gabarits selon l'agent utilisateur. Un
 * navigateur mobile recoit `div.shortstory-in`, mais l'agent de
 * l'application recoit `div.movie-poster`. On gere les deux, sinon le
 * catalogue est vide sans la moindre erreur.
 */
function cardsFrom(body) {
  const d = ES.doc(body, BASE);
  const seen = new Set();
  const items = [];

  const push = (url, title, poster, quality) => {
    if (!url || !title) return;
    // Les cartes contiennent aussi des liens de date et de genre : on ne
    // garde que les fiches, qui finissent par .html.
    if (url.indexOf(".html") === -1) return;
    if (seen.has(url)) return;
    seen.add(url);
    items.push({
      id: url,
      title: title,
      url: url,
      posterUrl: poster || null,
      type: url.indexOf("/films-") !== -1 ? "MOVIE" : "ANIME",
    });
  };

  // Gabarit principal (celui que recoit l'application).
  for (const card of d.select("div.movie-poster")) {
    const a = card.first("div.play a[href]") || card.first("a[href]");
    const img = card.first("img");
    const title = (
      a?.attr("alt") ||
      img?.attr("alt") ||
      card.first("span")?.text ||
      ""
    ).trim();
    push(a?.href, title, img?.attr("src"));
  }

  // Gabarit mobile, au cas ou le site bascule.
  if (items.length === 0) {
    for (const card of d.select("div.shortstory-in")) {
      const a = card.first("a.short-images-link") || card.first("a[href]");
      const img = card.first("img");
      const title = (a?.attr("title") || img?.attr("alt") || "").trim();
      push(a?.href, title, img?.attr("src"));
    }
  }

  return items;
}

// ---------------------------------------------------------------------
const VOSTFREE_CATALOGS = [
  { key: "home", title: "À la une", path: "/", paged: false },
  { key: "recent-vostfr", title: "Ajouts récents VOSTFR", path: "/animes-vostfr-recement-ajoutees.html", paged: false },
  { key: "animes-vostfr", title: "Animés VOSTFR", path: "/animes-vostfr/", paged: true },
  { key: "animes-vf", title: "Animés VF", path: "/animes-vf/", paged: true },
  { key: "films-vf-vostfr", title: "Films", path: "/films-vf-vostfr/", paged: true },
];

async function categories() {
  const hidden = new Set(String(typeof setting === "function" ? setting("hidden_catalogs", "") : "")
    .split(",").map((value) => value.trim()).filter(Boolean));
  return VOSTFREE_CATALOGS.filter((catalog) => !hidden.has(catalog.title))
    .map((catalog) => ({ key: catalog.key, title: catalog.title }));
}

async function getMainPage(page, category) {
  const catalog = VOSTFREE_CATALOGS.find((entry) => entry.key === category) || VOSTFREE_CATALOGS[2];
  if (!catalog.paged && page > 1) {
    return { items: [], page: page, hasNextPage: false };
  }
  const pagePath = catalog.paged && page > 1
    ? catalog.path.replace(/\/$/, "/page/" + page + "/")
    : catalog.path;
  const body = await ES.http.get(BASE + pagePath, BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: catalog.paged && items.length > 0 };
}

/**
 * Recherche.
 *
 * Le moteur du site est INACCESSIBLE sans compte : le POST du formulaire
 * (do/subaction/story/submit) et la variante `?s=` renvoient tous deux la
 * page d'accueil, a l'identique pour « bleach » comme pour une requete
 * absurde. Verifie en direct le 12/12 — c'est un faux positif classique :
 * 15 cartes qui ressemblent a un resultat, mais ne filtrent rien.
 *
 * On balaye donc les premieres pages du catalogue et on filtre nous-memes.
 * Couverture limitee aux titres recents, mais le resultat est VRAI.
 */
async function search(query, page, filters) {
  if (page > 1) return { items: [], page: page, hasNextPage: false };

  const needle = normalize(query);
  if (!needle) return { items: [], page: page, hasNextPage: false };

  const sections = ["animes-vostfr", "animes-vf", "films-vf-vostfr"];
  const PAGES_PER_SECTION = 3;
  const seen = new Set();
  const found = [];

  for (const section of sections) {
    for (let p = 1; p <= PAGES_PER_SECTION; p++) {
      const url =
        p > 1
          ? BASE + "/" + section + "/page/" + p + "/"
          : BASE + "/" + section + "/";
      let body = "";
      try {
        body = await ES.http.get(url, BASE + "/");
      } catch (e) {
        ES.log("page de catalogue illisible : " + url);
        break;
      }
      for (const item of cardsFrom(body)) {
        if (seen.has(item.url)) continue;
        seen.add(item.url);
        if (normalize(item.title).indexOf(needle) !== -1) found.push(item);
      }
    }
  }

  return { items: found, page: page, hasNextPage: false };
}

/** Minuscules sans accents : « Comédie » et « comedie » doivent se croiser. */
function normalize(s) {
  return String(s || "")
    .toLowerCase()
    .replace(/[àâä]/g, "a")
    .replace(/[éèêë]/g, "e")
    .replace(/[îï]/g, "i")
    .replace(/[ôö]/g, "o")
    .replace(/[ùûü]/g, "u")
    .replace(/ç/g, "c")
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

// ---------------------------------------------------------------------
async function load(url) {
  const body = await ES.http.get(url, BASE + "/");
  const d = ES.doc(body, BASE);

  const rawTitle = (d.first("h1")?.text || "").trim();
  const title = rawTitle
    .replace(/\s*(VOSTFR|VF)\s*$/i, "")
    .replace(/\s*-\s*(DDL|Streaming).*$/i, "")
    .trim();

  const synopsis = (
    d.first('meta[property="og:description"]')?.attr("content") ||
    d.first(".shortstory-content, .fstory-content")?.text ||
    ""
  ).trim();

  const genres = d
    .select('a[href*="/genre/"], ul.slide-top li.type a')
    .map((e) => (e.text || "").trim())
    .filter(Boolean)
    .slice(0, 8);

  // La fiche n'a ni og:image ni conteneur d'affiche nomme : la premiere
  // image sous /uploads/posts/ est l'affiche (les suivantes sont les
  // suggestions de bas de page, et la toute premiere image est le logo).
  let poster = null;
  for (const im of d.select("img")) {
    const src = im.attr("src") || "";
    if (src.indexOf("/uploads/posts/") !== -1) {
      poster = src;
      break;
    }
  }

  // Langue dominante de la page : sert d'etiquette audio par defaut.
  const lang = /\bVF\b/i.test(rawTitle) || url.indexOf("-vf-") !== -1 ? "VF" : "VOSTFR";

  // Titres d'episodes depuis le selecteur.
  const epTitles = new Map();
  for (const opt of d.select("select.new_player_selector option")) {
    const v = opt.attr("value") || "";
    if (v.indexOf("buttons_") !== 0) continue;
    const n = parseInt(v.slice("buttons_".length), 10);
    if (n) epTitles.set(n, (opt.text || "").trim());
  }

  // Adresses : on croise chaque div#player_M de la boite avec le
  // div#content_player_M correspondant.
  const episodes = [];
  for (const box of d.select("div.button_box")) {
    const id = box.attr("id") || "";
    if (id.indexOf("buttons_") !== 0) continue;
    const num = parseInt(id.slice("buttons_".length), 10);
    if (!num) continue;

    const urls = [];
    for (const btn of box.select('div[id^="player_"]')) {
      const pid = (btn.attr("id") || "").slice("player_".length);
      if (!pid) continue;
      const holder = d.first("div#content_player_" + pid);
      const built = playerUrl(btn.attr("class"), holder?.text || "");
      if (built) urls.push(built);
    }
    if (urls.length === 0) continue;

    episodes.push({
      id: url + "#ep" + num,
      number: num,
      season: 1,
      title: epTitles.get(num) || "Épisode " + num,
      data: ES.hex.encode(
        JSON.stringify({ pageUrl: url, urls: [...new Set(urls)], lang: lang })
      ),
    });
  }

  const isMovie = url.indexOf("/films-") !== -1;

  return {
    id: url,
    url: url,
    title: title || rawTitle,
    synopsis: synopsis,
    posterUrl: poster,
    bannerUrl: poster,
    type: isMovie ? "MOVIE" : "ANIME",
    genres: genres,
    seasons:
      episodes.length > 0
        ? [{ number: 1, name: lang, episodes: episodes }]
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
    ES.log("charge utile illisible : " + e);
    return [];
  }

  const urls = Array.isArray(info.urls) ? info.urls.filter(Boolean) : [];
  if (urls.length === 0) {
    ES.log("aucun hébergeur enregistré pour cet épisode");
    return [];
  }

  const links = await ES.resolveAll(urls, info.pageUrl || BASE + "/");
  return links.map((l) =>
    Object.assign({}, l, { audioLang: info.lang === "VF" ? "VF" : "VOSTFR" })
  );
}


async function settings() {
  return [{
    key: "hidden_catalogs", title: "Catalogues masqués",
    summary: "Choisir les rubriques à ne pas afficher",
    type: "MULTI_LIST", defaultValue: "",
    options: VOSTFREE_CATALOGS.map((catalog) => catalog.title), category: "Catalogues",
  }];
}
