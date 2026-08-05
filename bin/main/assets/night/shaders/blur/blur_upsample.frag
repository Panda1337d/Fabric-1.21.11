#version 330 core
in vec2 vUv;
out vec4 FragColor;

uniform sampler2D uSource;
uniform vec2 uTexelSize;
uniform float uOffset;

void main() {
    vec2 halfpixel = uTexelSize * 0.5 * uOffset;
    vec4 sum = vec4(0.0);

    sum += texture(uSource, vUv + vec2(-halfpixel.x * 2.0, 0.0));
    sum += texture(uSource, vUv + vec2(-halfpixel.x, halfpixel.y)) * 2.0;
    sum += texture(uSource, vUv + vec2(0.0, halfpixel.y * 2.0));
    sum += texture(uSource, vUv + vec2(halfpixel.x, halfpixel.y)) * 2.0;
    sum += texture(uSource, vUv + vec2(halfpixel.x * 2.0, 0.0));
    sum += texture(uSource, vUv + vec2(halfpixel.x, -halfpixel.y)) * 2.0;
    sum += texture(uSource, vUv + vec2(0.0, -halfpixel.y * 2.0));
    sum += texture(uSource, vUv + vec2(-halfpixel.x, -halfpixel.y)) * 2.0;

    FragColor = vec4(sum.rgb / 12.0, 1.0);
}
