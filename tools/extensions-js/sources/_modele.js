// @manifest {"id":"dev.endlesssea.ext.monsite","name":"Mon Site","version":1,"versionName":"1.0.0","apiVersion":1,"languages":["fr"],"types":["MOVIE","SERIES"],"permissions":["INTERNET"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321"},"description":{"fr":"Modele minimal d'extension en script","en":"Minimal script extension template"},"nsfw":false}

// =====================================================================
// MODELE MINIMAL — une extension complete en 5 fonctions.
//
// Tout le reste (HTTP, analyse HTML, hexadecimal, TMDB, resolution des
// lecteurs) vient de ES, la bibliotheque partagee ajoutee par build.sh.
// =====================================================================

const BASE = "https://exemple.fr";

// 1. Les rubriques de la page d'accueil.
async function categories() {
  return [
    { key: "films", title: "Films récents" },
    { key: "series", title: "Séries" },
  ];
}

// 2. Le contenu d'une rubrique. `page` commence a 1.
async function getMainPage(page, category) {
  const url = BASE + "/" + (category === "series" ? "series" : "films") + "/page/" + page + "/";
  const body = await ES.http.get(url, BASE + "/");

  const items = ES.doc(body, BASE)
    .select("article.item")                       // une carte par resultat
    .map((card) => {
      const a = card.first("a[href]");
      const img = card.first("img");
      if (!a) return null;
      return {
        id: a.href,                               // identifiant stable
        title: (card.first("h2")?.text || "").trim(),
        url: a.href,
        posterUrl: img?.attr("src") || null,
        type: category === "series" ? "SERIES" : "MOVIE",
      };
    })
    .filter((it) => it && it.title);

  return { items: items, page: page, hasNextPage: items.length > 0 };
}

// 3. La recherche. `filters` peut contenir types, genres, languages, years.
async function search(query, page, filters) {
  const body = await ES.http.get(BASE + "/?s=" + encodeUrl(query), BASE + "/");
  const items = ES.doc(body, BASE)
    .select("article.item")
    .map((card) => {
      const a = card.first("a[href]");
      if (!a) return null;
      return { id: a.href, title: (card.text || "").trim(), url: a.href, type: "MOVIE" };
    })
    .filter((it) => it && it.title);
  return { items: items, page: page, hasNextPage: false };
}

// 4. La fiche detaillee. Pour un film, un seul episode suffit.
async function load(url) {
  const body = await ES.http.get(url, BASE + "/");
  const d = ES.doc(body, BASE);

  return {
    id: url,
    url: url,
    title: (d.first("h1")?.text || "").trim(),
    synopsis: (d.first(".synopsis")?.text || "").trim(),
    posterUrl: d.first(".poster img")?.attr("src") || null,
    type: "MOVIE",
    seasons: [
      {
        number: 1,
        episodes: [
          {
            id: "film",
            number: 1,
            season: 1,
            title: "Film",
            // `data` transporte ce dont loadLinks aura besoin. L'hexadecimal
            // evite tout souci d'echappement entre le script et l'application.
            data: ES.hex.encode(JSON.stringify({ pageUrl: url })),
          },
        ],
      },
    ],
  };
}

// 5. Les liens de lecture. ES.resolveAll fait tout le travail : il passe
//    les adresses d'hebergeurs aux 30 extracteurs integres a l'application.
async function loadLinks(payloadJson) {
  const req = JSON.parse(payloadJson);
  const { pageUrl } = JSON.parse(ES.hex.decode(req.data || ""));
  if (!pageUrl) return [];

  const body = await ES.http.get(pageUrl, BASE + "/");
  const urls = [
    ...new Set(
      ES.doc(body, BASE)
        .select("iframe[src], [data-url]")
        .map((e) => e.attr("src") || e.attr("data-url") || "")
        .filter((u) => u.startsWith("http"))
    ),
  ];

  return await ES.resolveAll(urls, pageUrl);
}
