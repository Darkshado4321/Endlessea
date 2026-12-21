//!HOOK MAIN
//!BIND HOOKED
//!SAVE A4K_BIG
//!WIDTH HOOKED.w 2 *
//!HEIGHT HOOKED.h 2 *
//!DESC Anime4K : agrandissement x2 directionnel

// C'est la passe qui prouve que le format est lu pour de bon.
//
// `WIDTH HOOKED.w 2 *` demande une cible deux fois plus large. Tant que
// cette directive était transformée en commentaire, la passe rendait à la
// taille d'entrée : on payait le coût du filtre sans jamais gagner un seul
// pixel. L'agrandissement était annulé en silence.
//
// L'agrandissement lui-même suit la direction du trait plutôt que la grille
// de pixels. Un agrandissement bilinéaire moyenne perpendiculairement au
// trait et le rend flou ; un agrandissement au plus proche voisin crée des
// marches. En moyennant LE LONG du trait, on garde le bord franc tout en
// évitant l'escalier.

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec4 hook() {
    vec2 ps = HOOKED_pt;
    vec2 uv = HOOKED_pos;

    vec3 c  = HOOKED_tex(uv).rgb;
    vec3 n  = HOOKED_tex(uv + vec2(0.0, -ps.y)).rgb;
    vec3 s  = HOOKED_tex(uv + vec2(0.0,  ps.y)).rgb;
    vec3 w  = HOOKED_tex(uv + vec2(-ps.x, 0.0)).rgb;
    vec3 e  = HOOKED_tex(uv + vec2( ps.x, 0.0)).rgb;
    vec3 nw = HOOKED_tex(uv + vec2(-ps.x, -ps.y)).rgb;
    vec3 ne = HOOKED_tex(uv + vec2( ps.x, -ps.y)).rgb;
    vec3 sw = HOOKED_tex(uv + vec2(-ps.x,  ps.y)).rgb;
    vec3 se = HOOKED_tex(uv + vec2( ps.x,  ps.y)).rgb;

    // Direction dominante du trait, par les dérivées croisées.
    float gx = lum(e) - lum(w);
    float gy = lum(s) - lum(n);
    float gd1 = lum(se) - lum(nw);
    float gd2 = lum(sw) - lum(ne);

    float strength = sqrt(gx * gx + gy * gy);
    if (strength < 0.02) {
        // Aplat : la moyenne pondérée classique est le meilleur choix, et
        // la moins coûteuse.
        return vec4(clamp((c * 4.0 + n + s + w + e) / 8.0, 0.0, 1.0), 1.0);
    }

    // Moyenne le long du trait, donc perpendiculairement au gradient.
    vec3 along;
    float ax = abs(gx), ay = abs(gy), a1 = abs(gd1), a2 = abs(gd2);
    if (ax >= ay && ax >= a1 && ax >= a2) {
        along = (n + s) * 0.5;          // trait vertical : moyenner en Y
    } else if (ay >= a1 && ay >= a2) {
        along = (w + e) * 0.5;          // trait horizontal : moyenner en X
    } else if (a1 >= a2) {
        along = (ne + sw) * 0.5;        // diagonale
    } else {
        along = (nw + se) * 0.5;
    }

    // Anti-rebond : la valeur produite reste dans l'enveloppe du voisinage,
    // sinon un trait très contrasté se borde d'un halo.
    vec3 mn = min(c, min(min(n, s), min(w, e)));
    vec3 mx = max(c, max(max(n, s), max(w, e)));
    vec3 outc = clamp(mix(c, along, 0.42), mn, mx);
    return vec4(outc, 1.0);
}

//!HOOK MAIN
//!BIND A4K_BIG
//!WIDTH A4K_BIG.w
//!HEIGHT A4K_BIG.h
//!DESC Anime4K : affinage apres agrandissement

// Troisième passe, à la résolution déjà doublée. Agrandir puis affiner
// donne un résultat nettement meilleur qu'affiner puis agrandir : dans le
// second cas, l'agrandissement réétale le détail qu'on vient d'ajouter.

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec4 hook() {
    vec2 ps = A4K_BIG_pt;
    vec2 uv = A4K_BIG_pos;

    vec3 c = A4K_BIG_tex(uv).rgb;
    vec3 n = A4K_BIG_tex(uv + vec2(0.0, -ps.y)).rgb;
    vec3 s = A4K_BIG_tex(uv + vec2(0.0,  ps.y)).rgb;
    vec3 w = A4K_BIG_tex(uv + vec2(-ps.x, 0.0)).rgb;
    vec3 e = A4K_BIG_tex(uv + vec2( ps.x, 0.0)).rgb;

    vec3 blur = (n + s + w + e) * 0.25;
    vec3 detail = c - blur;

    // L'accentuation est coupée dans les zones plates, où « détail » ne
    // décrit que le bruit du codec.
    float activity = smoothstep(0.01, 0.06, abs(lum(detail)));
    vec3 mn = min(c, min(min(n, s), min(w, e)));
    vec3 mx = max(c, max(max(n, s), max(w, e)));
    return vec4(clamp(c + detail * 0.55 * activity, mn, mx), 1.0);
}
