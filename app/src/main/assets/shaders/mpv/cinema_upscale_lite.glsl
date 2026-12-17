//!HOOK LUMA
//!BIND HOOKED
//!SAVE ES_LUMA_SHARP
//!DESC Endless Sea Cinema Upscale Lite (Fast Edge Enhancement for libmpv)

vec4 hook() {
    float c  = HOOKED_texOff(vec2( 0.0,  0.0)).x;
    float nw = HOOKED_texOff(vec2(-1.0, -1.0)).x;
    float ne = HOOKED_texOff(vec2( 1.0, -1.0)).x;
    float sw = HOOKED_texOff(vec2(-1.0,  1.0)).x;
    float se = HOOKED_texOff(vec2( 1.0,  1.0)).x;
    float n  = HOOKED_texOff(vec2( 0.0, -1.0)).x;
    float s  = HOOKED_texOff(vec2( 0.0,  1.0)).x;
    float w  = HOOKED_texOff(vec2(-1.0,  0.0)).x;
    float e  = HOOKED_texOff(vec2( 1.0,  0.0)).x;

    float blur = (n + s + w + e) * 0.15 + (nw + ne + sw + se) * 0.10;
    float mn = min(c, min(min(n, s), min(w, e)));
    float mx = max(c, max(max(n, s), max(w, e)));
    float detail = clamp((c - blur) * 0.52, -0.10, 0.10);

    vec4 px = HOOKED_texOff(vec2(0.0, 0.0));
    px.x = clamp(c + detail, mn, mx);
    return px;
}
