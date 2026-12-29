// @manifest {"id":"dev.endlesssea.ext.missav","name":"MissAV","version":11,"versionName":"2.0.0","apiVersion":1,"languages":["ja","en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos JAV depuis MissAV (18+)","en":"JAV videos from MissAV (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/missav.png","sourceUrl":"https://missav.live"}

// =====================================================================
// MISSAV — https://missav.live   (18+)
//
// Reconnu en direct le 12/12 :
//  - listes   : /en/<rubrique>?page=N  (uncensored-leak, new, today-hot…)
//  - cartes   : div.thumbnail > a[href^="https://missav.live/en/"]
//               affiche dans `data-src` (lozad), `src` portant un GIF
//               transparent en base64.
//  - fiche    : /en/<slug>
//  - lecture  : un bloc `eval(function(p,a,c,k,e,d){...})` reconstruit
//               l'adresse du manifeste HLS.
//
// LE PIEGE DU DEPAQUETEUR — ce qui m'a fait perdre une passe :
// le tableau `k` contient une case VIDE. Dans la boucle d'origine le
// test `if(k[c])` est alors faux et le jeton reste TEL QUEL. Pour cette
// video, le jeton `c` n'est donc pas remplace et l'hote est
// « c.surrit.com ». En remplacant naivement chaque jeton par k[i] j'ai
// obtenu « video.surrit.com », qui n'existe meme pas (NXDOMAIN) —
// autrement dit un echec silencieux qui ressemble a « le site est
// mort ». Le depaqueteur ci-dessous reproduit fidelement ce test.
//
// Le manifeste rend 360p / 480p / 720p / 1080p.
// =====================================================================

const BASE = "https://missav.live";

const CATEGORIES = [
  { key: "uncensored-leak", title: "Sans censure" },
  { key: "new", title: "Nouveautés" },
  { key: "today-hot", title: "Populaires du jour" },
  { key: "weekly-hot", title: "Populaires de la semaine" },
  { key: "chinese-subtitle", title: "Sous-titres chinois" },
];

function deEntity(raw) {
  return String(raw || "")
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#0?39;|&apos;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&nbsp;/g, " ")
    .trim();
}

/** Pages de service a ne jamais confondre avec une fiche. */
const NOT_VIDEOS = new Set([
  "actresses", "ads", "clive", "contact", "dm22", "genres", "makers",
  "new", "today-hot", "weekly-hot", "monthly-hot", "uncensored-leak",
  "chinese-subtitle", "siro", "luxu", "gana", "maan", "scute",
  "search", "labels", "series", "login", "register", "dmm", "about",
  "terms", "privacy", "random", "playlists", "history", "en",
]);

function pickImage(el) {
  const img = el.first("img");
  if (!img) return null;
  for (const attr of ["data-src", "data-original", "src"]) {
    const v = (img.attr(attr) || "").trim();
    if (v && v.indexOf("data:") !== 0 && v.indexOf("http") === 0) return v;
  }
  return null;
}

function cardsFrom(body) {
  const seen = new Set();
  const items = [];

  for (const card of ES.doc(body, BASE).select("div.thumbnail")) {
    const a = card.first('a[href*="/en/"]');
    if (!a) continue;
    const url = String(a.href || "").split("?")[0].replace(/\/$/, "");
    const slug = url.split("/en/")[1] || "";
    if (!slug || slug.indexOf("/") !== -1 || NOT_VIDEOS.has(slug)) continue;
    if (seen.has(slug)) continue;
    seen.add(slug);

    // Le titre lisible vit dans l'attribut alt de l'image ; `alt` sur le
    // lien ne porte que le slug.
    const img = card.first("img");
    const title =
      deEntity(img?.attr("alt")) ||
      deEntity(a.attr("alt")) ||
      slug.toUpperCase();

    items.push({
      id: url,
      title: title,
      url: url,
      posterUrl: pickImage(card),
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
  const key = category || "uncensored-leak";
  const url = BASE + "/en/" + key + (page > 1 ? "?page=" + page : "");
  const body = await ES.http.get(url, BASE + "/");
  const items = cardsFrom(body);
  return { items: items, page: page, hasNextPage: items.length > 0 };
}

async function search(query, page, filters) {
  const q = encodeUrl(String(query || "").trim());
  if (!q) return { items: [], page: page, hasNextPage: false };

  const url = BASE + "/en/search/" + q + (page > 1 ? "?page=" + page : "");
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
  const pageUrl = String(url || "").split("?")[0].replace(/\/$/, "");
  if (!pageUrl) return null;

  const body = await ES.http.get(pageUrl, BASE + "/");
  const d = ES.doc(body, BASE);

  // h1 EN PREMIER : la page porte plusieurs balises og:title et la
  // premiere est le libelle generique « Watch Uncensored Leak AV Online ».
  const title = deEntity(
    d.first("h1")?.text ||
      d.first('meta[property="og:title"]')?.attr("content") ||
      ""
  );

  const poster = (
    d.first('meta[property="og:image"]')?.attr("content") || ""
  ).trim() || null;

  const genres = d
    .select('a[href*="/en/genres/"]')
    .map((e) => deEntity(e.text))
    .filter((t) => t && t.length < 30)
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
/**
 * Depaqueteur `eval(function(p,a,c,k,e,d){...})`.
 *
 * Reproduit la boucle d'origine, test `if (k[c])` COMPRIS : quand la
 * case du dictionnaire est vide, le jeton doit rester tel quel. C'est
 * exactement ce qui distingue « c.surrit.com » (bon) de
 * « video.surrit.com » (inexistant).
 */
function unpack(payload, radix, count, words) {
  // Un radix hors de 2..36 ferait lever toString() : la page porte un
  // second bloc packe (variante a base > 36) qui n'est pas le notre.
  if (!(radix >= 2 && radix <= 36)) return "";
  let out = payload;
  for (let i = count - 1; i >= 0; i--) {
    const token = i.toString(radix);
    const word = words[i];
    if (!word) continue; // case vide : on ne remplace pas
    out = out.replace(new RegExp("\\b" + token + "\\b", "g"), word);
  }
  return out;
}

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

  const headers = { Referer: BASE + "/", Origin: BASE };
  let master = null;

  // La page porte PLUSIEURS blocs packes (publicite comprise) : on les
  // depaquete tous et on garde le premier qui rend un manifeste.
  //
  // ATTENTION : ES.allMatches ne rend QU'UN SEUL groupe de capture (le 1er
  // par defaut), pas le tableau de capture complet. On recupere donc le
  // bloc entier avec le groupe 0, puis on relit ses quatre arguments
  // separement dans chaque bloc.
  const blockRe =
    /\}\s*\(\s*'(?:\\'|[^'])*'\s*,\s*\d+\s*,\s*\d+\s*,\s*'[^']*'\s*\.split\('\|'\)/g;

  for (const block of ES.allMatches(blockRe, body, 0)) {
    const payload = ES.firstMatch(/\}\s*\(\s*'((?:\\'|[^'])*)'/, block);
    const nums = ES.allMatches(/,\s*(\d+)\s*,/, block);
    const radix = ES.intOf(ES.firstMatch(/'\s*,\s*(\d+)\s*,/, block) || "", 0);
    const count = ES.intOf(
      ES.firstMatch(/'\s*,\s*\d+\s*,\s*(\d+)\s*,/, block) || "",
      0
    );
    const words = ES.firstMatch(/'([^']*)'\s*\.split\('\|'\)/, block);
    if (!payload || !radix || !count || words == null) continue;

    const text = unpack(
      payload.replace(/\\'/g, "'").replace(/\\\\/g, "\\"),
      radix,
      count,
      words.split("|")
    );
    const found = ES.firstMatch(/(https?:\/\/[^\s'"]+\.m3u8)/, text);
    if (found) {
      master = found;
      break;
    }
  }

  // Repli : un manifeste en clair dans la page.
  if (!master) master = ES.firstMatch(/(https?:\/\/[^\s'"]+\.m3u8)/, body);

  if (!master) {
    ES.log("aucun manifeste HLS trouvé sur " + pageUrl);
    return [];
  }

  return [
    {
      url: master,
      streamType: "HLS",
      quality: "UNKNOWN",
      server: "MissAV",
      headers: headers,
      subtitles: [],
      audioLang: "VO",
    },
  ];
}
