#version 100
// Palier intermediaire.
//
// Pourquoi il existe : le shader complet est refuse par certains pilotes, et
// on tombait alors directement sur le repli « couleur seule », qui ne sait
// PAS agrandir. Consequence observee sur appareil : l'agrandissement et les
// modes image restaient sans effet visible, sans le moindre message.
//
// Celui-ci garde ce qui compte le plus — l'agrandissement et la nettete — en
// laissant de cote les traitements lourds (lissage de degrades, modes anime,
// tonemap HDR, bloom, lignes de balayage, vignette). Il reste court pour
// passer la ou le complet casse.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif

uniform sampler2D uTexSampler;
uniform float uTexelW, uTexelH, uScaleRatio;
uniform float uBrightness, uSaturation, uHue, uContrast, uGamma, uTemperature;
uniform float uSharpness;
varying vec2 vTexSamplingCoord;

float luma(vec3 rgb) {
    return dot(rgb, vec3(0.2126, 0.7152, 0.0722));
}

void main() {
    vec2 uv = vTexSamplingCoord;
    vec2 texel = vec2(uTexelW, uTexelH);

    vec3 c = texture2D(uTexSampler, uv).rgb;

    // Nettete par masque flou, sur une croix de 4 echantillons. Quand l'image
    // est agrandie, on elargit legerement le rayon : un rayon d'un texel
    // source devient invisible une fois l'image etiree.
    float amount = uSharpness;
    if (amount > 0.001) {
        float r = 1.0 + 0.5 * clamp(uScaleRatio - 1.0, 0.0, 2.0);
        vec3 blur = texture2D(uTexSampler, uv + vec2(texel.x * r, 0.0)).rgb
                  + texture2D(uTexSampler, uv - vec2(texel.x * r, 0.0)).rgb
                  + texture2D(uTexSampler, uv + vec2(0.0, texel.y * r)).rgb
                  + texture2D(uTexSampler, uv - vec2(0.0, texel.y * r)).rgb;
        blur *= 0.25;
        // Le gain est borne pour eviter les halos sur les contours francs.
        c = clamp(c + (c - blur) * clamp(amount, 0.0, 2.0), 0.0, 1.0);
    }

    // Luminosite puis contraste autour du gris moyen.
    c = c + uBrightness;
    c = (c - 0.5) * uContrast + 0.5;

    // Saturation par rapport a la luminance.
    // uSaturation est un ecart (-1..1, neutre 0), pas un facteur :
    // sans le 1+, le neutre donnait du noir et blanc.
    c = mix(vec3(luma(c)), c, 1.0 + uSaturation);

    // Teinte : rotation dans le plan chroma.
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
