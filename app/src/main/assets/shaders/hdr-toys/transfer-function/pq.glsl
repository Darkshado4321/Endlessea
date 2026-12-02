// hdr-toys/transfer-function/pq.glsl — ST.2084 PQ EOTF / OETF helpers
const float PQ_M1 = 0.1593017578125;
const float PQ_M2 = 78.84375;
const float PQ_C1 = 0.8359375;
const float PQ_C2 = 18.8515625;
const float PQ_C3 = 18.6875;

vec3 pq_eotf(vec3 N) {
    vec3 Np = pow(max(N, vec3(0.0)), vec3(1.0 / PQ_M2));
    vec3 num = max(Np - PQ_C1, vec3(0.0));
    vec3 den = PQ_C2 - PQ_C3 * Np;
    return pow(num / max(den, vec3(1e-6)), vec3(1.0 / PQ_M1));
}

vec3 pq_oetf(vec3 L) {
    vec3 Lp = pow(max(L, vec3(0.0)), vec3(PQ_M1));
    return pow((PQ_C1 + PQ_C2 * Lp) / (1.0 + PQ_C3 * Lp), vec3(PQ_M2));
}
