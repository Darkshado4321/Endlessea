#version 100
precision highp float;
uniform sampler2D uTexSampler;
uniform float uTexelW, uTexelH, uBrightness, uSaturation, uHue;
uniform float uContrast, uGamma, uTemperature, uSharpness;
uniform float uDebandStrength, uDebandThreshold, uDebandGrain;
uniform float uHdrToneMapMode, uHdrBoost, uAstraShadowWeight, uAstraExposure, uGamutMode;
varying vec2 vTexSamplingCoord;

float luma(vec3 rgb) {
    return dot(rgb, vec3(0.2126, 0.7152, 0.0722));
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec3 applyDeband(vec2 uv, vec3 base) {
    float r = 2.2 * uDebandStrength;
    vec3 s1 = texture2D(uTexSampler, uv + vec2( uTexelW * r,  uTexelH * r)).rgb;
    vec3 s2 = texture2D(uTexSampler, uv + vec2(-uTexelW * r,  uTexelH * r)).rgb;
    vec3 s3 = texture2D(uTexSampler, uv + vec2( uTexelW * r, -uTexelH * r)).rgb;
    vec3 s4 = texture2D(uTexSampler, uv + vec2(-uTexelW * r, -uTexelH * r)).rgb;
    vec3 avg = (s1 + s2 + s3 + s4) * 0.25;
    vec3 diff = abs(base - avg);
    float maxDiff = max(max(diff.r, diff.g), diff.b);
    float thresh = clamp(uDebandThreshold / 1024.0, 0.004, 0.20);
    float w = 1.0 - smoothstep(thresh * 0.4, thresh * 1.4, maxDiff);
    vec3 smoothCol = mix(base, avg, w * 0.85);
    float n = (hash12(uv * vec2(1920.0, 1080.0)) - 0.5) * (uDebandGrain / 4096.0);
    return clamp(smoothCol + vec3(n), 0.0, 1.0);
}

vec3 applyHdrToneMap(vec3 col) {
    vec3 lin = pow(max(col, vec3(0.0)), vec3(2.2));
    if (uHdrBoost > 0.001) {
        float y = luma(lin);
        lin *= (1.0 + uHdrBoost * 0.55 * smoothstep(0.35, 1.0, y));
    }
    int mode = int(uHdrToneMapMode + 0.5);
    if (mode == 1) {
        // ASTRA perceptual curve
        float ev = exp2(clamp(uAstraExposure, -4.0, 4.0));
        lin *= ev;
        float y = max(luma(lin), 1e-5);
        float shadowLift = 1.0 + clamp(uAstraShadowWeight, 0.0, 1.0) * 0.40 * exp(-y * 4.5);
        float yOut = (y * shadowLift) / (1.0 + 0.55 * y * shadowLift);
        lin *= (yOut / y);
    } else if (mode == 2) {
        // BT.2390 Hermite-like shoulder
        float y = max(luma(lin), 1e-5);
        float yOut = (y < 0.5) ? y : 0.5 + 0.5 * ((y - 0.5) / (0.5 + (y - 0.5)));
        lin *= (yOut / y);
    } else if (mode == 3) {
        // Reinhard
        lin = lin / (1.0 + lin * 0.85);
    } else if (mode == 4) {
        // Linear stretch/clamp
        lin = clamp(lin, 0.0, 1.0);
    }

    int gMode = int(uGamutMode + 0.5);
    if (gMode == 1) {
        // Bottosson perceptual chroma compression
        float y = luma(lin);
        vec3 chroma = lin - vec3(y);
        float mc = max(max(abs(chroma.r), abs(chroma.g)), abs(chroma.b));
        float comp = 1.0 / (1.0 + 0.25 * max(0.0, mc - 0.65));
        lin = vec3(y) + chroma * comp;
    } else if (gMode == 3) {
        // Jedypod desaturate highlights slightly
        float y = luma(lin);
        lin = mix(lin, vec3(y), smoothstep(0.65, 1.0, y) * 0.28);
    }
    return pow(clamp(lin, 0.0, 1.0), vec3(1.0 / 2.2));
}

void main() {
    vec2 uv = vTexSamplingCoord;
    vec4 source = texture2D(uTexSampler, uv);
    vec3 c = source.rgb;

    if (uDebandStrength > 0.01) {
        c = applyDeband(uv, c);
    }

    // Contrast Adaptive Sharpening (CAS-inspired) + anime edge clarity with minimal haloing
    if (uSharpness > 0.001) {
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
        c = clamp(c + delta * uSharpness, 0.0, 1.0);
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
    gl_FragColor = vec4(clamp(c, 0.0, 1.0), source.a);
}
