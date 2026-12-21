//!HOOK MAIN
//!BIND HOOKED
//!SAVE FSR_EASU
//!WIDTH OUTPUT.w
//!HEIGHT OUTPUT.h
//!DESC FSR : agrandissement EASU

// FidelityFX Super Resolution, adapté en deux passes comme l'original.
//
// EASU agrandit, RCAS raffûte. Les fusionner donnerait un résultat
// différent et moins bon : RCAS est conçu pour opérer À LA RÉSOLUTION DE
// SORTIE, sur une image déjà reconstruite. C'est encore un cas où la
// séparation en passes n'est pas un détail d'organisation mais une partie
// de l'algorithme — et donc un cas qu'un unique fragment shader ne pouvait
// pas rendre correctement.
//
// `WIDTH OUTPUT.w` fait rendre cette passe directement à la taille de
// l'écran, quel que soit le facteur d'agrandissement. Contrairement à
// Anime4K qui double, FSR vise la cible en une fois.

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

// Noyau de reconstruction d'EASU : une lentille elliptique orientée selon
// le gradient local, ce qui conserve les bords obliques là où un filtre
// séparable les escalierait.
float fsrWeight(vec2 d, vec2 dir, float stretch) {
    // Rotation dans le repère du bord.
    vec2 r = vec2(dot(d, dir), dot(d, vec2(-dir.y, dir.x)));
    r.x *= stretch;
    float d2 = min(dot(r, r), 1.0);
    // Lobe de Lanczos approché par une parabole : moins cher, et sans le
    // dépassement qui provoque les halos.
    float base = (0.4 * d2 - 1.0) * d2 + 1.0;
    return base * base;
}

vec4 hook() {
    vec2 ps = HOOKED_pt;
    vec2 uv = HOOKED_pos;

    vec3 b = HOOKED_tex(uv + vec2( 0.0, -ps.y)).rgb;
    vec3 d = HOOKED_tex(uv + vec2(-ps.x,  0.0)).rgb;
    vec3 e = HOOKED_tex(uv).rgb;
    vec3 f = HOOKED_tex(uv + vec2( ps.x,  0.0)).rgb;
    vec3 h = HOOKED_tex(uv + vec2( 0.0,  ps.y)).rgb;

    float lb = lum(b), ld = lum(d), le = lum(e), lf = lum(f), lh = lum(h);

    // Direction et force du bord.
    float dx = lf - ld;
    float dy = lh - lb;
    float len = sqrt(dx * dx + dy * dy);
    vec2 dir = len > 1e-4 ? vec2(dx, dy) / len : vec2(1.0, 0.0);

    // Un bord franc justifie un noyau très étiré le long du trait ; une
    // zone douce doit rester isotrope, sinon on invente de la structure.
    float stretch = mix(1.0, 2.6, clamp(len * 4.0, 0.0, 1.0));

    vec3 sum = vec3(0.0);
    float wsum = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 off = vec2(float(x), float(y));
            vec3 s = HOOKED_tex(uv + off * ps).rgb;
            float w = fsrWeight(off, dir, stretch);
            sum += s * w;
            wsum += w;
        }
    }
    vec3 outc = wsum > 1e-5 ? sum / wsum : e;

    // Garde-fou anti-dépassement : la valeur reste dans l'enveloppe des
    // quatre voisins cardinaux, comme dans l'EASU d'origine.
    vec3 mn = min(min(b, d), min(f, h));
    vec3 mx = max(max(b, d), max(f, h));
    return vec4(clamp(outc, min(mn, e), max(mx, e)), 1.0);
}

//!HOOK MAIN
//!BIND FSR_EASU
//!WIDTH FSR_EASU.w
//!HEIGHT FSR_EASU.h
//!DESC FSR : nettete adaptative RCAS

// RCAS à la résolution de sortie. Le gain est calculé par pixel à partir du
// contraste local : une zone déjà contrastée reçoit peu, une zone molle
// reçoit plus. C'est ce qui évite de bruiter les aplats tout en redonnant
// du mordant aux textures.

vec4 hook() {
    vec2 ps = FSR_EASU_pt;
    vec2 uv = FSR_EASU_pos;

    vec3 c = FSR_EASU_tex(uv).rgb;
    vec3 n = FSR_EASU_tex(uv + vec2(0.0, -ps.y)).rgb;
    vec3 s = FSR_EASU_tex(uv + vec2(0.0,  ps.y)).rgb;
    vec3 w = FSR_EASU_tex(uv + vec2(-ps.x, 0.0)).rgb;
    vec3 e = FSR_EASU_tex(uv + vec2( ps.x, 0.0)).rgb;

    vec3 mn = min(c, min(min(n, s), min(w, e)));
    vec3 mx = max(c, max(max(n, s), max(w, e)));

    // Lobe de netteté borné par la marge disponible avant écrêtage, canal
    // par canal : c'est la différence entre RCAS et un masque flou, et la
    // raison pour laquelle il ne produit pas de liseré blanc.
    vec3 hitMin = mn / max(4.0 * mx, vec3(1e-4));
    vec3 hitMax = (1.0 - mx) / max(4.0 * mn - 4.0, vec3(-1e-4));
    vec3 lobe = max(-hitMin, hitMax);
    float amount = clamp(max(lobe.r, max(lobe.g, lobe.b)), -0.1875, 0.0) * 0.87;

    vec3 outc = (c + amount * (n + s + w + e)) / max(1.0 + 4.0 * amount, 1e-3);
    return vec4(clamp(outc, mn, mx), 1.0);
}
