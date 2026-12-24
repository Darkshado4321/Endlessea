#version 100
// La precision haute n'est pas garantie en fragment shader ES 2.0 : certains
// pilotes refusent de compiler sur ce seul mot-cle. On la demande donc sous
// condition, au lieu de l'imposer.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexSampler;
uniform float uTexelW, uTexelH, uInputW, uInputH, uOutputW, uOutputH, uScaleRatio;
uniform float uBrightness, uSaturation, uHue;
uniform float uContrast, uGamma, uTemperature, uSharpness;
uniform float uDebandStrength, uDebandThreshold, uDebandGrain, uDebandRange;
uniform float uHdrToneMapMode, uHdrBoost, uAstraShadowWeight, uAstraExposure, uGamutMode;
uniform float uAnime4kMode, uAnime4kStrength, uFxMode, uBloomStrength, uScanlines, uVignette;
varying vec2 vTexSamplingCoord;

float luma(vec3 rgb) {
    return dot(rgb, vec3(0.2126, 0.7152, 0.0722));
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

// Fast anti-ringing bicubic-sharpened reconstruction for GPU upscaling (eliminates hardware bilinear softness).
vec3 sampleSharpUpscaled(vec2 uv) {
    vec3 center = texture2D(uTexSampler, uv).rgb;
    if (uScaleRatio <= 1.04) {
        return center;
    }
    vec2 texSize = vec2(max(uInputW, 1.0), max(uInputH, 1.0));
    vec2 texPos = uv * texSize - 0.5;
    vec2 f = fract(texPos);
    // Sharp Mitchell/Catmull-like curve weights around bilinear lattice
    vec2 w = f * f * (3.0 - 2.0 * f);
    vec2 alignedUv = (floor(texPos) + w + 0.5) / texSize;
    vec3 s0 = texture2D(uTexSampler, alignedUv).rgb;

    // 4-axis detail extraction at native source texel spacing
    vec3 n = texture2D(uTexSampler, uv + vec2(0.0, -uTexelH)).rgb;
    vec3 s = texture2D(uTexSampler, uv + vec2(0.0,  uTexelH)).rgb;
    vec3 l = texture2D(uTexSampler, uv + vec2(-uTexelW, 0.0)).rgb;
    vec3 r = texture2D(uTexSampler, uv + vec2( uTexelW, 0.0)).rgb;
    vec3 mn = min(s0, min(min(n, s), min(l, r)));
    vec3 mx = max(s0, max(max(n, s), max(l, r)));
    vec3 blur = (n + s + l + r) * 0.25;
    float boost = clamp((uScaleRatio - 1.0) * 0.85, 0.25, 1.25);
    return clamp(s0 + (s0 - blur) * boost, mn, mx);
}

vec3 applyDeband(vec2 uv, vec3 base) {
    // Portee utilisateur (1..64, defaut 16) : rayon d'echantillonnage.
    float rangeScale = clamp(uDebandRange / 16.0, 0.25, 4.0);
    float rOuter = 2.6 * uDebandStrength * rangeScale;
    float rInner = 1.25 * uDebandStrength * rangeScale;
    vec3 s1 = texture2D(uTexSampler, uv + vec2( uTexelW * rOuter,  uTexelH * rOuter * 0.45)).rgb;
    vec3 s2 = texture2D(uTexSampler, uv + vec2(-uTexelW * rOuter,  uTexelH * rOuter * 0.45)).rgb;
    vec3 s3 = texture2D(uTexSampler, uv + vec2( uTexelW * rOuter * 0.45, -uTexelH * rOuter)).rgb;
    vec3 s4 = texture2D(uTexSampler, uv + vec2(-uTexelW * rOuter * 0.45, -uTexelH * rOuter)).rgb;
    vec3 s5 = texture2D(uTexSampler, uv + vec2( uTexelW * rInner, -uTexelH * rInner)).rgb;
    vec3 s6 = texture2D(uTexSampler, uv + vec2(-uTexelW * rInner,  uTexelH * rInner)).rgb;
    vec3 s7 = texture2D(uTexSampler, uv + vec2( 0.0,  uTexelH * rInner)).rgb;
    vec3 s8 = texture2D(uTexSampler, uv + vec2( 0.0, -uTexelH * rInner)).rgb;
    vec3 avg = (s1 + s2 + s3 + s4 + s5 + s6 + s7 + s8) * 0.125;
    vec3 diff = abs(base - avg);
    float maxDiff = max(max(diff.r, diff.g), diff.b);
    float thresh = clamp(uDebandThreshold / 1024.0, 0.004, 0.20);
    float w = 1.0 - smoothstep(thresh * 0.35, thresh * 1.45, maxDiff);
    vec3 smoothCol = mix(base, avg, w * 0.88);
    vec2 grainCoord = uv * vec2(max(uOutputW, 1920.0), max(uOutputH, 1080.0));
    float triDither = (hash12(grainCoord) - hash12(grainCoord + vec2(17.3, 9.7))) * (uDebandGrain / 4096.0);
    return clamp(smoothCol + vec3(triDither), 0.0, 1.0);
}

// Anime4K-inspired gradient push + line thinning + bilateral denoise on GPU
vec3 applyAnime4K(vec2 uv, vec3 c, int mode) {
    float stepScale = mix(1.0, 0.72, clamp(uScaleRatio - 1.0, 0.0, 1.0));
    float dx = uTexelW * stepScale;
    float dy = uTexelH * stepScale;
    vec3 n  = texture2D(uTexSampler, uv + vec2(0.0, -dy)).rgb;
    vec3 s  = texture2D(uTexSampler, uv + vec2(0.0,  dy)).rgb;
    vec3 w  = texture2D(uTexSampler, uv + vec2(-dx, 0.0)).rgb;
    vec3 e  = texture2D(uTexSampler, uv + vec2( dx, 0.0)).rgb;
    vec3 nw = texture2D(uTexSampler, uv + vec2(-dx, -dy)).rgb;
    vec3 ne = texture2D(uTexSampler, uv + vec2( dx, -dy)).rgb;
    vec3 sw = texture2D(uTexSampler, uv + vec2(-dx,  dy)).rgb;
    vec3 se = texture2D(uTexSampler, uv + vec2( dx,  dy)).rgb;

    float lc = luma(c);
    float ln = luma(n);
    float ls = luma(s);
    float lw = luma(w);
    float le = luma(e);

    // Line-thinning directional darken toward ink strokes
    float gx = abs(le - lw);
    float gy = abs(ls - ln);
    float grad = clamp(sqrt(gx * gx + gy * gy) * 3.2, 0.0, 1.0);

    vec3 minNb = min(c, min(min(n, s), min(w, e)));
    vec3 maxNb = max(c, max(max(n, s), max(w, e)));
    vec3 avg8 = (n + s + w + e + nw + ne + sw + se) * 0.125;

    float gain = clamp(uAnime4kStrength, 0.35, 1.65) * (1.0 + 0.25 * clamp(uScaleRatio - 1.0, 0.0, 1.5));
    vec3 res = c;

    if (mode == 3 || mode == 5 || mode == 6) {
        // C / B+ / C+ : denoise flat cel regions first while keeping ink
        // crisp. B+ (5) etait auparavant identique a A+ (4), au pixel pres.
        float flatMask = 1.0 - smoothstep(0.025, 0.16, grad);
        float denoiseAmt = (mode == 6) ? 0.62 : ((mode == 5) ? 0.30 : 0.42);
        res = mix(res, avg8, flatMask * denoiseAmt * min(gain, 1.3));
    }

    // Dark line thinning & anti-ringing clamp
    float isDarkLine = step(lc, luma(avg8) - 0.015);
    vec3 sharpened = mix(
        res,
        clamp(res + (res - avg8) * (1.15 * gain), minNb, maxNb),
        smoothstep(0.04, 0.28, grad)
    );
    if (mode == 1 || mode == 4 || mode == 5 || mode == 6) {
        float pushAmt = (mode == 4 || mode == 5 || mode == 6) ? 0.58 * min(gain, 1.4) : 0.42 * min(gain, 1.4);
        sharpened = mix(sharpened, minNb, isDarkLine * pushAmt * grad);
    }
    return clamp(sharpened, 0.0, 1.0);
}

vec3 applyHdrToneMap(vec3 col) {
    vec3 lin = pow(max(col, vec3(0.0)), vec3(2.2));
    if (uHdrBoost > 0.001) {
        float y = luma(lin);
        lin *= (1.0 + uHdrBoost * 0.55 * smoothstep(0.35, 1.0, y));
    }
    int mode = int(uHdrToneMapMode + 0.5);
    if (mode == 1) {
        float ev = exp2(clamp(uAstraExposure, -4.0, 4.0));
        lin *= ev;
        float y = max(luma(lin), 1e-5);
        float shadowLift = 1.0 + clamp(uAstraShadowWeight, 0.0, 1.0) * 0.40 * exp(-y * 4.5);
        float yOut = (y * shadowLift) / (1.0 + 0.55 * y * shadowLift);
        lin *= (yOut / y);
    } else if (mode == 2) {
        float y = max(luma(lin), 1e-5);
        float yOut = (y < 0.5) ? y : 0.5 + 0.5 * ((y - 0.5) / (0.5 + (y - 0.5)));
        lin *= (yOut / y);
    } else if (mode == 3) {
        lin = lin / (1.0 + lin * 0.85);
    } else if (mode == 4) {
        lin = clamp(lin, 0.0, 1.0);
    }

    int gMode = int(uGamutMode + 0.5);
    if (gMode == 1) {
        float y = luma(lin);
        vec3 chroma = lin - vec3(y);
        float mc = max(max(abs(chroma.r), abs(chroma.g)), abs(chroma.b));
        float comp = 1.0 / (1.0 + 0.25 * max(0.0, mc - 0.65));
        lin = vec3(y) + chroma * comp;
    } else if (gMode == 2) {
        // Clip : borne franchement chaque canal (avant, aucune branche :
        // le reglage ne faisait rien).
        lin = clamp(lin, 0.0, 1.0);
    } else if (gMode == 3) {
        float y = luma(lin);
        lin = mix(lin, vec3(y), smoothstep(0.65, 1.0, y) * 0.28);
    }
    return pow(clamp(lin, 0.0, 1.0), vec3(1.0 / 2.2));
}

vec3 applyPostFx(vec2 uv, vec3 c, int fx) {
    if (fx == 1) {
        // Natural
        return mix(vec3(luma(c)), c, 1.05);
    } else if (fx == 2) {
        // Vivid
        vec3 v = mix(vec3(luma(c)), c, 1.28);
        return clamp((v - 0.5) * 1.08 + 0.5, 0.0, 1.0);
    } else if (fx == 3) {
        // Anime
        return applyAnime4K(uv, mix(vec3(luma(c)), c, 1.16), 2);
    } else if (fx == 4) {
        // Clean
        vec3 b = (texture2D(uTexSampler, uv + vec2(uTexelW, 0.0)).rgb +
                  texture2D(uTexSampler, uv - vec2(uTexelW, 0.0)).rgb +
                  texture2D(uTexSampler, uv + vec2(0.0, uTexelH)).rgb +
                  texture2D(uTexSampler, uv - vec2(0.0, uTexelH)).rgb) * 0.25;
        return mix(b, c, smoothstep(0.02, 0.14, length(c - b)));
    } else if (fx == 5) {
        // Cel-shaded
        vec3 q = floor(c * 14.0 + 0.5) / 14.0;
        return mix(c, q, 0.38);
    } else if (fx == 6) {
        // Cartoon contour + pop
        vec3 nb = texture2D(uTexSampler, uv + vec2(uTexelW, uTexelH)).rgb;
        float edge = smoothstep(0.12, 0.35, abs(luma(c) - luma(nb)));
        vec3 pop = mix(vec3(luma(c)), c, 1.25);
        return mix(pop, vec3(0.05), edge * 0.55);
    } else if (fx == 7) {
        // Cinematic teal-orange slight push
        float y = luma(c);
        vec3 tint = mix(vec3(0.92, 0.99, 1.06), vec3(1.06, 1.01, 0.94), smoothstep(0.25, 0.85, y));
        return clamp((c * tint - 0.5) * 1.10 + 0.5, 0.0, 1.0);
    } else if (fx == 8 || fx == 10) {
        // Dreamy / Bloom glow
        vec3 b = (texture2D(uTexSampler, uv + vec2(uTexelW * 3.0, uTexelH * 3.0)).rgb +
                  texture2D(uTexSampler, uv + vec2(-uTexelW * 3.0, uTexelH * 3.0)).rgb +
                  texture2D(uTexSampler, uv + vec2(uTexelW * 3.0, -uTexelH * 3.0)).rgb +
                  texture2D(uTexSampler, uv + vec2(-uTexelW * 3.0, -uTexelH * 3.0)).rgb) * 0.25;
        float hi = smoothstep(0.58, 1.0, luma(b));
        return clamp(c + b * hi * (fx == 8 ? 0.35 : 0.45), 0.0, 1.0);
    } else if (fx == 9) {
        // Retro warm fade
        vec3 sepia = vec3(dot(c, vec3(0.393, 0.769, 0.189)), dot(c, vec3(0.349, 0.686, 0.168)), dot(c, vec3(0.272, 0.534, 0.131)));
        return clamp(mix(c, sepia, 0.45) + 0.03, 0.0, 1.0);
    } else if (fx == 11) {
        // Scanlines
        float sLine = 0.88 + 0.12 * sin(uv.y / max(uTexelH, 1e-5) * 3.14159);
        return c * sLine;
    } else if (fx == 12) {
        // White balance D65 neutral lift
        return clamp(c * vec3(1.02, 1.0, 0.98), 0.0, 1.0);
    } else if (fx == 13) {
        // Film grain
        float n = (hash12(uv * vec2(1280.0, 720.0)) - 0.5) * 0.06;
        return clamp((c - 0.5) * 1.06 + 0.5 + vec3(n), 0.0, 1.0);
    } else if (fx == 14) {
        // Vignette
        float dist = distance(uv, vec2(0.5, 0.5));
        return c * (1.0 - smoothstep(0.38, 0.85, dist) * 0.42);
    }
    return c;
}

void main() {
    vec2 uv = vTexSamplingCoord;
    vec3 c = sampleSharpUpscaled(uv);

    if (uDebandStrength > 0.01) {
        c = applyDeband(uv, c);
    }

    int a4k = int(uAnime4kMode + 0.5);
    if (a4k > 0) {
        c = applyAnime4K(uv, c, a4k);
    }

    float effectiveSharpness = uSharpness * (1.0 + 0.45 * clamp(uScaleRatio - 1.0, 0.0, 2.0));
    if (effectiveSharpness > 0.001) {
        vec3 n = texture2D(uTexSampler, uv + vec2(0.0, -uTexelH)).rgb;
        vec3 s = texture2D(uTexSampler, uv + vec2(0.0,  uTexelH)).rgb;
        vec3 w = texture2D(uTexSampler, uv + vec2(-uTexelW, 0.0)).rgb;
        vec3 e = texture2D(uTexSampler, uv + vec2( uTexelW, 0.0)).rgb;

        vec3 mnRGB = min(c, min(min(n, s), min(w, e)));
        vec3 mxRGB = max(c, max(max(n, s), max(w, e)));
        vec3 rcpMax = 1.0 / max(mxRGB, vec3(0.0001));
        vec3 amp = clamp(min(mnRGB, 2.0 - mxRGB) * rcpMax, 0.0, 1.0);
        amp = sqrt(amp);

        float localContrast = luma(mxRGB - mnRGB);
        float edgeGate = smoothstep(0.012, 0.16, localContrast);
        vec3 blur = (n + s + w + e) * 0.25;
        vec3 delta = (c - blur) * amp * (0.45 + 0.55 * edgeGate);
        c = clamp(c + delta * effectiveSharpness, 0.0, 1.0);
    }

    int fx = int(uFxMode + 0.5);
    if (fx > 0) {
        c = applyPostFx(uv, c, fx);
    }
    if (uBloomStrength > 0.01) {
        vec3 b = (texture2D(uTexSampler, uv + vec2(uTexelW * 2.5, uTexelH * 2.5)).rgb +
                  texture2D(uTexSampler, uv - vec2(uTexelW * 2.5, uTexelH * 2.5)).rgb) * 0.5;
        c = clamp(c + b * smoothstep(0.60, 1.0, luma(b)) * uBloomStrength * 0.5, 0.0, 1.0);
    }
    if (uScanlines > 0.01) {
        float sLine = 1.0 - uScanlines * 0.25 * (0.5 + 0.5 * sin(uv.y / max(uTexelH, 1e-5) * 3.14159));
        c *= sLine;
    }
    if (uVignette > 0.01) {
        float dist = distance(uv, vec2(0.5, 0.5));
        c *= (1.0 - smoothstep(0.35, 0.88, dist) * uVignette * 0.55);
    }

    if (uHdrToneMapMode > 0.5 || uHdrBoost > 0.001 || uGamutMode > 0.5) {
        c = applyHdrToneMap(c);
    }

    if (abs(uHue) > 0.0001) {
        vec3 axis = vec3(0.57735027);
        float co = cos(uHue), si = sin(uHue);
        c = c * co + cross(axis, c) * si + axis * dot(axis, c) * (1.0 - co);
    }
    if (abs(uSaturation) > 0.0001) {
        float gray = luma(c);
        c = mix(vec3(gray), c, 1.0 + uSaturation);
    }
    if (abs(uContrast - 1.0) > 0.0001) {
        c = (c - 0.5) * uContrast + 0.5;
    }
    if (abs(uTemperature) > 0.0001) {
        c *= vec3(1.0 + 0.15 * uTemperature, 1.0, 1.0 - 0.15 * uTemperature);
    }
    if (abs(uGamma - 1.0) > 0.0001) {
        c = pow(max(c, vec3(0.0)), vec3(1.0 / uGamma));
    }
    if (abs(uBrightness) > 0.0001) {
        c += uBrightness;
    }
    gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
