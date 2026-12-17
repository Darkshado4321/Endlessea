//!HOOK LUMA
//!BIND HOOKED
//!DESC Endless Sea Cinema RCAS (Adaptive Sharpening for libmpv)

#define SHARPNESS 0.42

float luma_val(vec4 v) { return v.x; }

vec4 hook() {
    float c = luma_val(HOOKED_texOff(vec2( 0.0,  0.0)));
    float n = luma_val(HOOKED_texOff(vec2( 0.0, -1.0)));
    float s = luma_val(HOOKED_texOff(vec2( 0.0,  1.0)));
    float w = luma_val(HOOKED_texOff(vec2(-1.0,  0.0)));
    float e = luma_val(HOOKED_texOff(vec2( 1.0,  0.0)));

    float mn = min(c, min(min(n, s), min(w, e)));
    float mx = max(c, max(max(n, s), max(w, e)));
    float range = mx - mn;

    // Anti-halo RCAS lobe
    float hitMin = mn / max(4.0 * mx, 1e-4);
    float hitMax = (1.0 - mx) / max(4.0 * mn - 4.0, -1e-4);
    float lobe = max(-0.1875, min(0.0, -0.5 * min(hitMin, abs(hitMax))));

    // Suppress sharpening on flat compression noise
    float gate = smoothstep(0.008, 0.04, range);
    float outL = (c + lobe * (n + s + w + e)) / max(1.0 + 4.0 * lobe, 1e-3);
    outL = clamp(mix(c, outL, SHARPNESS * gate), mn, mx);

    vec4 px = HOOKED_texOff(vec2(0.0, 0.0));
    px.x = outL;
    return px;
}
