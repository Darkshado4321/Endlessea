// @manifest {"id":"dev.endlesssea.ext.beeg","name":"Beeg","version":3,"versionName":"1.2.0","apiVersion":1,"languages":["en"],"types":["MOVIE"],"permissions":["INTERNET","DOWNLOAD","WEBSOCKET"],"author":{"name":"Darkshado4321","url":"https://github.com/Darkshado4321/endlesssea-extensions"},"description":{"fr":"Vidéos pour adultes depuis Beeg (18+)","en":"Adult videos from Beeg (18+)"},"nsfw":true,"iconUrl":"https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/icons/beeg.png","sourceUrl":"https://beeg.com","networkHosts":["search.externulls.com"]}

// =====================================================================
// BEEG — l'integralite du site passe par l'API JSON « externulls ».
//
// beeg.com est une application d'une seule page : la page d'accueil ne
// contient aucun contenu, tout est charge ensuite en JSON. Il n'y a donc
// rien a analyser en HTML ici, et c'est tant mieux : l'API est stable et
// bien plus rapide.
//
//   store.externulls.com/tag/videos/<slugs>   catalogue et recherche
//   store.externulls.com/tag/recommends       tags voisins (repli)
//   store.externulls.com/tag/child            sous-tags
//   store.externulls.com/facts/file/<id>      fiche d'une video
//   store.externulls.com/video/play_url/<id>  jeton de lecture
//   video.beeg.com/<jeton>                    master HLS
//
// Trois points verifies sur le site reel :
//  1. Le jeton rendu par play_url contient un marqueur `_TPL_` qu'il NE
//     FAUT PAS substituer : il est signe tel quel. Le remplacer donne un
//     « Wrong key » en 403.
//  2. L'API ne sert PLUS le champ `hls_resources` que cherchent les
//     extracteurs publics (yt-dlp echoue sur beeg depuis aout 2025 pour
//     cette raison) : les flux ne s'obtiennent plus que par play_url.
//  3. `Origin` et `Referer` ne sont pas exiges aujourd'hui — les routes
//     repondent 200 sans aucun entete — mais on les envoie quand meme
//     pour rester aligne sur le navigateur si le filtrage revient.
//     En revanche `limit` doit valoir au moins 10, sinon l'API rend 400.
// =====================================================================

const BASE = "https://beeg.com";
const STORE = "https://store.externulls.com";
const THUMBS = "https://thumbs.externulls.com";
const VIDEO = "https://video.beeg.com";

// Entete d'origine joint a chaque appel, par prudence (cf. note 3 ci-dessus).
const ORIGIN = { Origin: BASE };

// L'API refuse toute limite inferieure a 10 (erreur 400 explicite).
const PAGE_SIZE = 30;

// Les rubriques d'accueil. Ce sont des slugs de tags reels de beeg : le
// site lui-meme n'a pas d'autre notion de categorie.
const CATEGORIES = [
  { key: "index", title: "Tendances" },
  { key: "teengirl", title: "Jeunes (18+)" },
  { key: "milf", title: "MILF" },
  { key: "bigtits", title: "Gros seins" },
  { key: "bigass", title: "Gros fessiers" },
  { key: "amateur", title: "Amateur" },
  { key: "anal", title: "Anal" },
  { key: "lesbian", title: "Lesbiennes" },
  { key: "asian", title: "Asiatiques" },
  { key: "ebony", title: "Ebony" },
  { key: "pov", title: "POV" },
  { key: "hardcore", title: "Hardcore" },
];

// ---------------------------------------------------------------------
// Utilitaires
// ---------------------------------------------------------------------

/** Appel JSON avec les entetes que l'API reclame. Rend null si echec. */
async function api(path) {
  try {
    const body = await ES.http.get(STORE + path, BASE + "/", ORIGIN);
    return JSON.parse(body);
  } catch (e) {
    ES.log("appel API en echec (" + path + ") : " + e);
    return null;
  }
}

/**
 * Transforme une saisie libre en slug de tag beeg.
 * Les slugs du site sont en un seul mot, sans accent ni ponctuation
 * (« big tits » -> « bigtits », « Mia Khalifa » -> « miakhalifa »).
 */
function slugify(text) {
  return String(text || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "");
}

/** Les noms de tags contiennent des accolades decoratives : « Big {Tits} ». */
function cleanTag(name) {
  return String(name || "").replace(/[{}]/g, "").trim();
}

// Tags techniques que beeg melange aux categories : ils decrivent le
// fichier, pas le contenu, et n'ont rien a faire dans les genres.
const TAG_BRUIT = /^(\d{3,4}p|4k|hd|sd|vr|horizontal media|vertical media|square media|over \d+ min|under \d+ min|from other users|new|popular)$/i;

function estBruit(name) {
  return TAG_BRUIT.test(String(name || "").trim());
}

/** Un identifiant beeg est purement numerique ; les URL le prefixent de « -0 ». */
function idOf(value) {
  const raw = String(value || "");
  const digits = ES.firstMatch(/(\d{6,})/, raw);
  return digits ? digits.replace(/^0+/, "") : "";
}

/** La valeur d'une colonne de la table `data` d'un fichier. */
function column(file, name) {
  const rows = (file && file.data) || [];
  for (const row of rows) {
    if (row && row.cd_column === name && row.cd_value) return String(row.cd_value);
  }
  return "";
}

/**
 * Convertit un element de catalogue en vignette de resultat.
 * La forme est identique pour /tag/videos et /facts/file.
 */
function toItem(entry) {
  const file = (entry && entry.file) || {};
  const id = String(file.id || "");
  if (!id) return null;

  const title = column(file, "sf_name").trim();
  const fact = ((entry.fc_facts || [])[0]) || {};
  const thumbs = fact.fc_thumbs || [];
  const poster =
    thumbs.length > 0
      ? THUMBS + "/videos/" + id + "/" + thumbs[0] + ".webp?size=480x270"
      : null;

  return {
    id: id,
    title: title || "Video " + id,
    url: BASE + "/-0" + id,
    posterUrl: poster,
    type: "MOVIE",
  };
}

/** Liste les videos d'un ou plusieurs slugs de tags. */
async function videosForSlugs(slugs, page) {
  const list = (Array.isArray(slugs) ? slugs : [slugs]).filter(Boolean);
  if (list.length === 0) return [];

  const offset = Math.max(0, (Number(page) || 1) - 1) * PAGE_SIZE;
  const path =
    "/tag/videos/" +
    list.join(",").toLowerCase() +
    "?limit=" + PAGE_SIZE +
    "&offset=" + offset;

  const data = await api(path);
  if (!Array.isArray(data)) return [];
  return data.map(toItem).filter((it) => it !== null);
}

// ---------------------------------------------------------------------
// 1. Rubriques
// ---------------------------------------------------------------------
async function categories() {
  const hidden = new Set(
    String(setting("hidden_catalogs", "") || "")
      .split(",")
      .map((value) => value.trim())
      .filter(Boolean)
  );
  return CATEGORIES
    .filter((category) => !hidden.has(category.title))
    .map((category) => ({ key: category.key, title: category.title }));
}

// ---------------------------------------------------------------------
// 2. Contenu d'une rubrique
// ---------------------------------------------------------------------
async function getMainPage(page, category) {
  const slug = slugify(category) || "index";
  const items = await videosForSlugs(slug, page);
  return { items: items, page: page, hasNextPage: items.length >= PAGE_SIZE };
}

// ---------------------------------------------------------------------
// 3. Recherche
//
// La recherche de beeg est une recherche de TAGS, pas de titres : le site
// envoie la saisie a `wss://search.externulls.com` (message JSON
// {type:"search", payload:{Search_string,offset,limit}}) qui rend une liste
// de tags, puis il liste les videos de ces tags.
//
// Le pont WebSocket natif reproduit maintenant cette recherche particulière.
// L'hôte secondaire est déclaré dans networkHosts et ne peut pas être choisi
// librement par le script. Si la socket est indisponible, les replis HTTP
// conservent le comportement hors ligne/ancien client.
// ---------------------------------------------------------------------
async function websocketTags(query) {
  if (typeof http === "undefined" || !http.websocketOnce) return [];
  try {
    const message = JSON.stringify({
      type: "search",
      payload: { Search_string: String(query || "").trim(), offset: 0, limit: 20 },
    });
    if (setting("search_transport", "WebSocket + replis HTTP") === "Replis HTTP seulement") {
      return [];
    }
    const raw = await http.websocketOnce(
      "wss://search.externulls.com",
      message,
      JSON.stringify({ Origin: BASE }),
      1
    );
    const frames = JSON.parse(raw || "[]");
    const tags = frames.length > 0 ? JSON.parse(frames[0] || "[]") : [];
    return (Array.isArray(tags) ? tags : [])
      .filter((tag) => tag && tag.tg_slug && Number(tag.tg_videos_count || 0) > 0)
      .sort((a, b) => Number(b.tg_videos_count || 0) - Number(a.tg_videos_count || 0))
      .slice(0, Math.max(1, Math.min(8, Number(setting("search_tag_limit", "4")) || 4)));
  } catch (e) {
    ES.log("recherche WebSocket indisponible, repli HTTP");
    return [];
  }
}

function beegSearchEntity(tag) {
  const slug = String(tag.tg_slug || "");
  const rawType = String(tag.tg_type || tag.type || "").toLowerCase();
  let resultKind = "GENRE";
  let label = "Genre";
  if (/channel/.test(rawType)) {
    resultKind = "CHANNEL";
    label = "Chaîne";
  } else if (tag.is_owner || /owner|studio/.test(rawType)) {
    resultKind = "STUDIO";
    label = "Studio";
  } else if (tag.is_person || /person|actress|actor|performer/.test(rawType)) {
    resultKind = "PERFORMER";
    label = "Interprète";
  }
  const count = Number(tag.tg_videos_count || 0);
  return {
    id: "beeg-tag:" + slug,
    url: BASE + "/tag/" + encodeURIComponent(slug),
    title: cleanTag(tag.tg_name) || slug.replace(/-/g, " "),
    type: "MOVIE",
    resultKind: resultKind,
    actionQuery: "tag:" + slug,
    genres: [label],
    // Le sous-titre est construit par l'application depuis resultKind ; le
    // compteur reste dans altTitles pour les clients futurs sans inventer de fiche.
    altTitles: count > 0 ? [count + " vidéos"] : [],
  };
}

async function search(query, page, filters) {
  const brut = String(query || "").trim();

  // Une facette choisie dans les résultats ouvre son catalogue. Elle ne passe
  // jamais par load() : ce n'est pas une fiche média.
  if (/^tag:/i.test(brut)) {
    const selectedSlug = brut.replace(/^tag:/i, "").trim();
    const selected = selectedSlug ? await videosForSlugs(selectedSlug, page) : [];
    return { items: selected, page: page, hasNextPage: selected.length >= PAGE_SIZE };
  }

  // Certains tags (interpretes recents) n'ont pour slug qu'un identifiant
  // numerique ; une saisie entierement chiffree est donc prise telle quelle.
  if (/^\d{4,}$/.test(brut)) {
    const direct = await videosForSlugs(brut, page);
    if (direct.length > 0) {
      return { items: direct, page: page, hasNextPage: direct.length >= PAGE_SIZE };
    }
  }

  const slug = slugify(query);
  if (!slug) return { items: [], page: page, hasNextPage: false };

  // a. moteur officiel de tags : gère les correspondances partielles,
  // marques, interprètes et catégories comme le site lui-même.
  const socketTags = await websocketTags(brut);
  if (socketTags.length > 0 && page === 1) {
    return {
      items: socketTags.map(beegSearchEntity),
      page: 1,
      hasNextPage: false,
    };
  }
  let items = [];

  // b. slug direct — compatible avec les anciens clients sans WebSocket.
  if (items.length === 0) items = await videosForSlugs(slug, page);

  // c. repli : les tags que beeg associe à cette saisie.
  if (items.length === 0) {
    const near = await api("/tag/recommends?slug=" + encodeURIComponent(slug));
    if (Array.isArray(near)) {
      const slugs = near
        .map((t) => t && t.tg_slug)
        .filter(Boolean)
        .slice(0, 4);
      if (slugs.length > 0) items = await videosForSlugs(slugs, page);
    }
  }

  // d. dernier repli : singulier, puis les mots pris un par un.
  if (items.length === 0) {
    const tries = [];
    if (slug.length > 3 && slug.endsWith("s")) tries.push(slug.slice(0, -1));
    for (const word of String(query || "").split(/\s+/)) {
      const w = slugify(word);
      if (w.length > 2 && w !== slug) tries.push(w);
    }
    for (const candidate of tries) {
      items = await videosForSlugs(candidate, page);
      if (items.length > 0) break;
    }
  }

  return { items: items, page: page, hasNextPage: items.length >= PAGE_SIZE };
}

async function settings() {
  return [
    {
      key: "search_transport",
      title: "Recherche Beeg",
      summary: "Utiliser le moteur WebSocket officiel ou uniquement les replis HTTP",
      type: "LIST",
      defaultValue: "WebSocket + replis HTTP",
      options: ["WebSocket + replis HTTP", "Replis HTTP seulement"],
      category: "Recherche",
    },
    {
      key: "search_tag_limit",
      title: "Tags combinés dans la recherche",
      summary: "Plus de tags donne davantage de résultats, mais élargit la recherche",
      type: "SLIDER",
      defaultValue: "4",
      min: 1,
      max: 8,
      step: 1,
      category: "Recherche",
    },
    {
      key: "hidden_catalogs",
      title: "Catalogues masqués",
      summary: "Masquer les rubriques que vous ne souhaitez pas afficher",
      type: "MULTI_LIST",
      defaultValue: "",
      options: CATEGORIES.map((category) => category.title),
      category: "Catalogues",
    },
  ];
}

// ---------------------------------------------------------------------
// 4. Fiche detaillee
// ---------------------------------------------------------------------
async function load(url) {
  const id = idOf(url);
  if (!id) return null;

  const data = await api("/facts/file/" + id);
  const file = (data && data.file) || {};

  const title = column(file, "sf_name").trim() || "Video " + id;

  // beeg melange dans `tags` les interpretes, le studio deposant et les
  // vraies categories. `is_person` et `is_owner` permettent de les trier.
  const allTags = (data && data.tags) || [];
  const noms = (list) => list.map((t) => cleanTag(t.tg_name)).filter(Boolean);

  const studios = noms(allTags.filter((t) => t && t.is_owner));
  const interpretes = noms(
    allTags.filter((t) => t && t.is_person && !t.is_owner)
  );
  const genres = noms(
    allTags.filter((t) => t && !t.is_person && !estBruit(t.tg_name))
  ).slice(0, 6);

  const fact = (((data && data.fc_facts) || [])[0]) || {};
  const thumbs = fact.fc_thumbs || [];
  const poster =
    thumbs.length > 0
      ? THUMBS + "/videos/" + id + "/" + thumbs[0] + ".webp?size=480x270"
      : null;

  const seconds = Number(file.fl_duration || 0);

  // beeg ne stocke AUCUN texte de presentation : la seule colonne servie
  // par l'API est `sf_name`, le titre (verifie sur un echantillon de
  // fiches — aucune autre colonne n'apparait jamais). Plutot que de
  // laisser la fiche vide, on redige un resume a partir des metadonnees
  // reelles. Rien n'est invente ici : tout vient de la reponse.
  const phrases = [];
  if (interpretes.length > 0) phrases.push("Avec " + interpretes.join(", ") + ".");
  if (genres.length > 0) phrases.push("Catégories : " + genres.join(", ") + ".");
  const format = [];
  if (seconds > 0) format.push(Math.round(seconds / 60) + " min");
  if (file.fl_height) format.push(file.fl_height + "p");
  if (format.length > 0) phrases.push(format.join(" — ") + ".");
  if (studios.length > 0) phrases.push("Publié par " + studios.join(", ") + ".");
  const synopsis = phrases.join(" ");

  return {
    id: id,
    url: BASE + "/-0" + id,
    title: title,
    synopsis: synopsis,
    posterUrl: poster,
    bannerUrl: poster,
    type: "MOVIE",
    genres: genres,
    studios: studios,
    durationMin: seconds > 0 ? Math.round(seconds / 60) : null,
    seasons: [
      {
        number: 1,
        episodes: [
          {
            id: id,
            number: 1,
            season: 1,
            title: title,
            thumbnailUrl: poster,
            durationMs: seconds > 0 ? seconds * 1000 : null,
            data: ES.hex.encode(JSON.stringify({ id: id })),
          },
        ],
      },
    ],
  };
}

// ---------------------------------------------------------------------
// 5. Liens de lecture
//
// play_url rend un jeton signe, valable une dizaine de minutes, qui porte
// deja toutes les qualites. On le colle tel quel derriere video.beeg.com :
// le resultat est un master HLS que le lecteur sait exploiter seul.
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

  const id = idOf(info.id || req.url || "");
  if (!id) return [];

  let token = "";
  try {
    token = String(
      await ES.http.get(STORE + "/video/play_url/" + id, BASE + "/", ORIGIN)
    ).trim();
  } catch (e) {
    ES.log("jeton de lecture refuse : " + e);
    return [];
  }

  // Le jeton est rendu en texte brut ; une reponse JSON signale une erreur.
  if (!token || token.charAt(0) === "{" || token.indexOf("key=") !== 0) {
    ES.log("jeton de lecture inattendu");
    return [];
  }

  const master = VIDEO + "/" + token;

  // La qualite reelle est annoncee dans le master ; on remonte la plus
  // haute pour l'affichage, le lecteur fera son choix selon le debit.
  let best = "1080p";
  const labels = ES.allMatches(/\d{3,4}x\d{3,4}:(\d{3,4}p)/g, token, 1);
  if (labels && labels.length > 0) best = labels[labels.length - 1] || best;

  return [
    {
      url: master,
      streamType: "HLS",
      quality: ES.quality(best),
      server: "Beeg",
      headers: { Referer: BASE + "/", Origin: BASE },
      subtitles: [],
      audioLang: "VO",
    },
  ];
}

globalThis.categories = categories;
globalThis.getMainPage = getMainPage;
globalThis.search = search;
globalThis.load = load;
globalThis.loadLinks = loadLinks;
