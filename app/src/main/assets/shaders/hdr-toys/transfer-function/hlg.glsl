// hdr-toys/transfer-function/hlg.glsl — Hybrid Log-Gamma EOTF helper
const float HLG_A = 0.17883277;
const float HLG_B = 0.28466892;
const float HLG_C = 0.55991073;

float hlg_oetf_inv(float e) {
    return (e <= 0.5) ? (e * e / 3.0) : ((exp((e - HLG_C) / HLG_A) + HLG_B) / 12.0);
}

vec3 hlg_to_linear(vec3 e) {
    return vec3(hlg_oetf_inv(e.r), hlg_oetf_inv(e.g), hlg_oetf_inv(e.b));
}
