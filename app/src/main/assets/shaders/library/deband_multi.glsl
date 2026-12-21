//!HOOK MAIN
//!BIND HOOKED
//!SAVE DB_FLAT
//!DESC Debanding : carte des zones plates

// Le debanding en deux passes, comme mpv.
//
// Le debanding intégré au gros shader faisait tout d'un coup : il
// échantillonnait quelques voisins et lissait si l'écart était faible. Le
// problème est qu'il ne peut pas distinguer un dégradé en bandes d'une
// texture fine — les deux ont de petits écarts locaux. Résultat : les
// bandes subsistaient dans les dégradés larges, et les textures fines
// perdaient leur grain.
//
// Première passe : mesurer la planéité sur un voisinage large. Une bande,
// c'est une zone plate ÉTENDUE bordée d'une marche. Cette information ne
// peut pas être obtenue en même temps que le lissage, puisqu'il faut
// l'avoir pour décider s'il faut lisser.

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec4 hook() {
    vec2 ps = HOOKED_pt;
    vec2 uv = HOOKED_pos;
    float c = lum(HOOKED_tex(uv).rgb);

    float maxDev = 0.0;
    // Trois rayons : une bande large reste plate à grande distance, une
    // texture fine ne l'est qu'à très courte distance. C'est ce contraste
    // d'échelles qui les sépare.
    for (int i = 1; i <= 3; i++) {
        float r = float(i) * 4.0;
        float a = lum(HOOKED_tex(uv + vec2( r * ps.x, 0.0)).rgb);
        float b = lum(HOOKED_tex(uv + vec2(-r * ps.x, 0.0)).rgb);
        float d = lum(HOOKED_tex(uv + vec2(0.0,  r * ps.y)).rgb);
        float e = lum(HOOKED_tex(uv + vec2(0.0, -r * ps.y)).rgb);
        maxDev = max(maxDev, abs(a - c));
        maxDev = max(maxDev, abs(b - c));
        maxDev = max(maxDev, abs(d - c));
        maxDev = max(maxDev, abs(e - c));
    }

    // Plate à grande échelle mais pas uniforme : exactement le profil d'un
    // dégradé en bandes.
    float flat_ = 1.0 - smoothstep(0.004, 0.045, maxDev);
    return vec4(flat_, c, 0.0, 1.0);
}

//!HOOK MAIN
//!BIND HOOKED
//!BIND DB_FLAT
//!DESC Debanding : lissage puis grain

// Deuxième passe : lisser là où la première a vu une bande, puis réinjecter
// un grain très faible.
//
// Le grain n'est pas une coquetterie. Un dégradé parfaitement lissé sur 8
// bits se requantifie à l'affichage et les bandes réapparaissent. Un bruit
// d'amplitude inférieure au pas de quantification casse cette
// requantification — c'est du tramage, et c'est la seule façon d'obtenir un
// dégradé propre sur un écran 8 bits.

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec4 hook() {
    vec2 ps = HOOKED_pt;
    vec2 uv = HOOKED_pos;
    vec4 px = HOOKED_tex(uv);
    float flat_ = DB_FLAT_tex(uv).x;

    if (flat_ <= 0.01) return px;

    // Moyenne sur un anneau plutôt qu'un carré plein : à coût égal, un
    // anneau couvre un rayon bien plus large, et c'est le rayon qui compte
    // pour effacer une bande.
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 0.785398;
        vec2 o = vec2(cos(a), sin(a)) * 6.0;
        sum += HOOKED_tex(uv + o * ps).rgb;
    }
    vec3 smoothed = sum / 8.0;

    vec3 outc = mix(px.rgb, smoothed, flat_ * 0.85);

    // Tramage : amplitude sous le pas de quantification 8 bits (1/255).
    float noise = hash12(uv * 1024.0) - 0.5;
    outc += vec3(noise * (1.0 / 255.0) * 1.4 * flat_);

    return vec4(clamp(outc, 0.0, 1.0), px.a);
}
