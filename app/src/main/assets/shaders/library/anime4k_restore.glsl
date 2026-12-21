//!HOOK MAIN
//!BIND HOOKED
//!SAVE A4K_LINE
//!COMPONENTS 2
//!DESC Anime4K : detection des traits (gradient Sobel)

// Première passe : repérer où sont les traits.
//
// Anime4K repose entièrement sur cette séparation. Un dessin animé est fait
// de larges aplats et de traits nets ; un filtre de netteté ordinaire traite
// les deux pareil, ce qui accentue le bruit de compression dans les aplats
// tout en laissant les traits baver. En calculant d'abord une carte des
// traits, les passes suivantes peuvent n'agir que là où c'est utile.
//
// Cette passe ne peut pas être fusionnée avec la suivante : la restauration
// a besoin du gradient de ses VOISINS, donc d'une carte déjà complète. C'est
// précisément ce qu'une version à une seule passe ne peut pas faire, et la
// raison pour laquelle l'ancien Anime4K intégré ne ressemblait pas à celui
// de mpv.

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec4 hook() {
    float tl = lum(HOOKED_texOff(vec2(-1.0, -1.0)).rgb);
    float t  = lum(HOOKED_texOff(vec2( 0.0, -1.0)).rgb);
    float tr = lum(HOOKED_texOff(vec2( 1.0, -1.0)).rgb);
    float l  = lum(HOOKED_texOff(vec2(-1.0,  0.0)).rgb);
    float c  = lum(HOOKED_texOff(vec2( 0.0,  0.0)).rgb);
    float r  = lum(HOOKED_texOff(vec2( 1.0,  0.0)).rgb);
    float bl = lum(HOOKED_texOff(vec2(-1.0,  1.0)).rgb);
    float b  = lum(HOOKED_texOff(vec2( 0.0,  1.0)).rgb);
    float br = lum(HOOKED_texOff(vec2( 1.0,  1.0)).rgb);

    float gx = (tr + 2.0 * r + br) - (tl + 2.0 * l + bl);
    float gy = (bl + 2.0 * b + br) - (tl + 2.0 * t + tr);

    float mag = clamp(sqrt(gx * gx + gy * gy), 0.0, 1.0);
    // La luminance locale est conservée dans le canal vert : la passe
    // suivante en a besoin et la relire depuis l'image d'origine coûterait
    // un échantillonnage de plus par pixel.
    return vec4(mag, c, 0.0, 1.0);
}

//!HOOK MAIN
//!BIND HOOKED
//!BIND A4K_LINE
//!DESC Anime4K : restauration des traits

// Deuxième passe : resserrer les traits repérés.
//
// On pousse chaque pixel de trait vers la valeur extrême la plus proche
// — plus sombre si le trait est sombre, plus clair sinon — ce qui réduit la
// zone de transition sans créer le halo caractéristique d'un masque flou.
// L'amplitude est pondérée par le gradient : les aplats ne bougent pas.

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec4 hook() {
    vec4 px = HOOKED_texOff(vec2(0.0, 0.0));
    float edge = A4K_LINE_texOff(vec2(0.0, 0.0)).x;

    // En dessous de ce seuil il n'y a pas de trait, seulement du bruit de
    // compression. L'accentuer serait pire que ne rien faire.
    float gate = smoothstep(0.06, 0.25, edge);
    if (gate <= 0.001) return px;

    float c = lum(px.rgb);
    float mn = c;
    float mx = c;
    for (int i = 0; i < 4; i++) {
        vec2 o = i == 0 ? vec2(0.0, -1.0)
               : i == 1 ? vec2(0.0,  1.0)
               : i == 2 ? vec2(-1.0, 0.0)
                        : vec2( 1.0, 0.0);
        float v = lum(HOOKED_texOff(o).rgb);
        mn = min(mn, v);
        mx = max(mx, v);
    }

    // Vers le voisin le plus proche : c'est ce qui amincit le trait au lieu
    // de le cerner d'un liseré.
    float target = (c - mn) < (mx - c) ? mn : mx;
    float moved = mix(c, target, 0.38 * gate);

    // Correction appliquée en conservant la teinte : agir sur chaque canal
    // séparément décolorerait les traits colorés.
    float delta = moved - c;
    px.rgb = clamp(px.rgb + vec3(delta), 0.0, 1.0);
    return px;
}
