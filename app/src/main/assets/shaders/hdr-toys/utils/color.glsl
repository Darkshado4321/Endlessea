// hdr-toys/utils/color.glsl — BT.709 / BT.2020 color space matrices & luminance helpers
const mat3 BT709_TO_XYZ = mat3(
    0.4124564, 0.2126729, 0.0193339,
    0.3575761, 0.7151522, 0.1191920,
    0.1804375, 0.0721750, 0.9503041
);

const mat3 BT2020_TO_BT709 = mat3(
    1.6604910, -0.1245505, -0.0181508,
    -0.5876411, 1.1328999, -0.1005789,
    -0.0728499, -0.0083494, 1.1187297
);

float bt2020_luma(vec3 rgb) {
    return dot(rgb, vec3(0.2627, 0.6780, 0.0593));
}

float bt709_luma(vec3 rgb) {
    return dot(rgb, vec3(0.2126, 0.7152, 0.0722));
}
