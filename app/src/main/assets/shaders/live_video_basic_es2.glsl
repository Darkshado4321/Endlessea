#version 100
// Repli minimal : uniquement les reglages de couleur, sans deband, sans
// anime4k, sans bloom. Objectif = compiler sur TOUS les pilotes, y compris
// ceux qui refusent le shader complet (295 lignes, 7 blocs d'uniformes).
//
// La precision haute n'est pas garantie en fragment shader ES 2.0 : on la
// demande seulement si le pilote l'annonce, sinon on retombe en mediump.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif

uniform sampler2D uTexSampler;
uniform float uBrightness, uSaturation, uHue, uContrast, uGamma, uTemperature;
varying vec2 vTexSamplingCoord;

float luma(vec3 rgb) {
    return dot(rgb, vec3(0.2126, 0.7152, 0.0722));
}

void main() {
    vec3 c = texture2D(uTexSampler, vTexSamplingCoord).rgb;

    // Luminosite puis contraste autour du gris moyen.
    c = c + uBrightness;
    c = (c - 0.5) * uContrast + 0.5;

    // Saturation par rapport a la luminance.
    // uSaturation est un ecart (-1..1, neutre 0), pas un facteur :
    // sans le 1+, le neutre donnait du noir et blanc.
    c = mix(vec3(luma(c)), c, 1.0 + uSaturation);

    // Teinte : rotation simple dans le plan chroma.
    if (abs(uHue) > 0.0001) {
        float s = sin(uHue);
        float co = cos(uHue);
        mat3 hueM = mat3(
            0.299 + 0.701 * co + 0.168 * s, 0.587 - 0.587 * co + 0.330 * s, 0.114 - 0.114 * co - 0.497 * s,
            0.299 - 0.299 * co - 0.328 * s, 0.587 + 0.413 * co + 0.035 * s, 0.114 - 0.114 * co + 0.292 * s,
            0.299 - 0.300 * co + 1.250 * s, 0.587 - 0.588 * co - 1.050 * s, 0.114 + 0.886 * co - 0.203 * s
        );
        c = hueM * c;
    }

    // Temperature : balance chaud/froid.
    c.r = c.r + uTemperature * 0.10;
    c.b = c.b - uTemperature * 0.10;

    c = clamp(c, 0.0, 1.0);
    if (abs(uGamma - 1.0) > 0.0001) {
        c = pow(c, vec3(1.0 / max(uGamma, 0.01)));
    }

    gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
