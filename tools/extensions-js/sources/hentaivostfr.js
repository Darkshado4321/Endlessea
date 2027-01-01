// @manifest {"id":"dev.endlesssea.ext.hentaivostfr","name":"Hentai VostFR","version":9,"versionName":"2.0.0","apiVersion":1,"languages":["fr"],"types":["ANIME"],"permissions":["INTERNET","DOWNLOAD"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Hentai en VOSTFR depuis Hentai-VostFR (18+)","en":"Hentai subtitled in French (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/hentaivostfr.png","sourceUrl":"https://hentai-vostfr.com"}

// =====================================================================
// HENTAI-VOSTFR — https://hentai-vostfr.com   (18+)
//
// Le site tourne sous WordPress et expose son API REST : on l'utilise
// plutot que d'analyser le HTML du theme, qui change a chaque mise a
// jour de l'habillage.
//
//   GET /wp-json/wp/v2/posts?per_page=&page=&_embed=1[&categories=&search=]
//     -> [ { id, slug, link, title.rendered, content.rendered,
//            _embedded: { "wp:featuredmedia":[{source_url}],
//                         "wp:term":[[{name}]] } } ]
//   GET /wp-json/wp/v2/categories?orderby=count&order=desc
//
// La lecture est directe : le contenu de l'article porte une adresse
// MP4 sur cdn.hentaivostfr.tv. Pas d'hebergeur tiers, pas d'iframe.
//
// Les rubriques sont les categories reelles du site, relevees en direct
// le 12/12 (Creampie 284, Poitrine genereuse 258, Ecolieres 139...).
// =====================================================================

const BASE = "https://hentai-vostfr.com";
const API = BASE + "/wp-json/wp/v2";
const PER_PAGE = 24;

/** Categories du site, avec leur identifiant WordPress. */
const CATEGORIES = [
  { key: "0", title: "Tout" },
  { key: "1", title: "Créampie" },
  { key: "20", title: "Poitrine généreuse" },
  { key: "24", title: "Écolières" },
  { key: "25", title: "Jeunes" },
  { key: "22", title: "Femmes mûres" },
  { key: "21", title: "Anal" },
  { key: "23", title: "Monstres" },
  { key: "26", title: "Sans censure" },
];

/**
 * WordPress rend du HTML echappe dans les champs `rendered`.
 * On enleve les balises et on retablit les entites courantes, sinon on
 * afficherait « Class de Otoko &#8211; 1 ».
 */
function clean(raw) {
  let s = String(raw || "").replace(/<[^>]*>/g, " ");
  s = s
    .replace(/&#8211;/g, "–")
    .replace(/&#8217;/g, "’")
    .replace(/&#8230;/g, "…")
    .replace(/&nbsp;/g, " ")
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#0?39;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">");
  return s.replace(/\s+/g, " ").trim();
}

function posterOf(post) {
  const emb = post && post._embedded;
  const media = emb && emb["wp:featuredmedia"];
  const first = Array.isArray(media) ? media[0] : null;
  return (first && first.source_url) || null;
}

function termsOf(post) {
  const emb = post && post._embedded;
  const groups = (emb && emb["wp:term"]) || [];
  const out = [];
  for (const grp of groups) {
    if (!Array.isArray(grp)) continue;
    for (const t of grp) {
      if (t && t.name) out.push(String(t.name));
    }
  }
  return out.slice(0, 6);
}

function itemFrom(post) {
  const link = String((post && post.link) || "").trim();
  if (!link) return null;
  return {
    id: link,
    title: clean(post.title && post.title.rendered) || link,
    url: link,
    posterUrl: posterOf(post),
    type: "ANIME",
  };
}

async function apiPosts(query) {
  let raw = "";
  try {
    raw = await ES.http.get(API + "/posts?" + query + "&_embed=1", BASE + "/");
  } catch (e) {
    ES.log("API WordPress injoignable : " + e);
    return [];
  }
  try {
    const d = JSON.parse(raw);
    return Array.isArray(d) ? d : [];
  } catch (e) {
    ES.log("réponse WordPress non JSON : " + String(raw).slice(0, 80));
    return [];
  }
}

// ---------------------------------------------------------------------
async function categories() {
  return CATEGORIES.map((c) => ({ key: c.key, title: c.title }));
}

async function getMainPage(page, category) {
  const cat = String(category || "0");
  const q =
    "per_page=" + PER_PAGE + "&page=" + page +
    (cat && cat !== "0" ? "&categories=" + cat : "");

  const posts = await apiPosts(q);
  const items = posts.map(itemFrom).filter(Boolean);
  return { items: items, page: page, hasNextPage: items.length >= PER_PAGE };
}

async function search(query, page, filters) {
  const posts = await apiPosts(
    "per_page=" + PER_PAGE + "&page=" + page + "&search=" + encodeUrl(query)
  );
  const items = posts.map(itemFrom).filter(Boolean);
  return { items: items, page: page, hasNextPage: items.length >= PER_PAGE };
}

// ---------------------------------------------------------------------
async function load(url) {
  const link = String(url || "").trim();
  if (!link) return null;

  // On retrouve l'article par son identifiant d'adresse plutot que de
  // charger la page : l'API rend deja tout ce dont on a besoin.
  const slug = link.replace(/\/+$/, "").split("/").pop();
  const posts = await apiPosts("slug=" + encodeUrl(slug) + "&per_page=1");
  const post = posts[0];

  if (!post) {
    ES.log("article introuvable pour « " + slug + " »");
    return null;
  }

  const content = (post.content && post.content.rendered) || "";
  const mp4 = ES.firstMatch(/(https?:\/\/[^"'\s<>]+\.mp4)/, content);

  const excerpt = clean(post.excerpt && post.excerpt.rendered);

  return {
    id: link,
    url: link,
    title: clean(post.title && post.title.rendered),
    synopsis: excerpt,
    posterUrl: posterOf(post),
    bannerUrl: posterOf(post),
    type: "ANIME",
    genres: termsOf(post),
    seasons: [
      {
        number: 1,
        name: "Épisode",
        episodes: [
          {
            id: String(post.id || slug),
            number: 1,
            season: 1,
            title: "Épisode",
            data: ES.hex.encode(
              JSON.stringify({ mp4: mp4 || "", pageUrl: link })
            ),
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

  const pageUrl = info.pageUrl || BASE + "/";
  let mp4 = String(info.mp4 || "");

  // Repli : si l'article ne portait pas d'adresse, on relit la page.
  // Elle peut contenir un lecteur integre que l'API n'expose pas.
  if (!mp4) {
    let body = "";
    try {
      body = await ES.http.get(pageUrl, BASE + "/");
    } catch (e) {
      ES.log("page illisible : " + e);
      return [];
    }
    mp4 = ES.firstMatch(/(https?:\/\/[^"'\s<>]+\.mp4)/, body) || "";

    if (!mp4) {
      // Dernier recours : un hebergeur tiers en iframe.
      const embeds = ES.doc(body, BASE)
        .select("iframe[src]")
        .map((e) => e.attr("src") || "")
        .filter((u) => u.indexOf("http") === 0);
      if (embeds.length > 0) return await ES.resolveAll(embeds, pageUrl);

      ES.log("ni MP4 ni lecteur trouvé sur " + pageUrl);
      return [];
    }
  }

  return [
    {
      url: mp4,
      streamType: "MP4",
      quality: ES.quality(mp4),
      server: "CDN",
      headers: { Referer: pageUrl },
      subtitles: [],
      audioLang: "VOSTFR",
    },
  ];
}
