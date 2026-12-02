// hdr-toys/gamut-mapping/bottosson.glsl — Perceptual gamut compression
vec3 gamut_map_bottosson(vec3 rgb) {
    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 chroma = rgb - vec3(luma);
    float maxDev = max(max(abs(chroma.r), abs(chroma.g)), abs(chroma.b));
    if (maxDev <= 1e-5) return clamp(rgb, 0.0, 1.0);
    float compress = 1.0 / (1.0 + 0.25 * max(0.0, maxDev - 0.75));
    return clamp(vec3(luma) + chroma * compress, 0.0, 1.0);
}
