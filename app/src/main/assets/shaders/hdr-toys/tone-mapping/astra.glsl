// hdr-toys/tone-mapping/astra.glsl — Adaptive perceptual ASTRA tone mapper
vec3 tone_map_astra(vec3 rgb, float refWhite, float contrastRatio, float shadowWeight, float exposureEv) {
    float expScale = exp2(exposureEv);
    vec3 lin = max(rgb * expScale, vec3(0.0));
    float y = dot(lin, vec3(0.2126, 0.7152, 0.0722));
    if (y <= 1e-6) return lin;
    float whiteNorm = max(refWhite / 203.0, 0.25);
    float shadowLift = 1.0 + shadowWeight * 0.35 * exp(-y * 4.0);
    float knee = (y * shadowLift) / (1.0 + (y / (whiteNorm * max(1.0, log(max(contrastRatio, 2.0))))));
    float mapped = knee / (1.0 + 0.18 * knee);
    return lin * (mapped / y);
}
