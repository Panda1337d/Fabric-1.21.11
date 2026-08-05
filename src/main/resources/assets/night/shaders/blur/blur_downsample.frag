#version 330 core
in vec2 vUv;
out vec4 FragColor;

uniform sampler2D uSource;
uniform vec2 uTexelSize;
uniform float uOffset;

void main() {
    vec2 halfpixel = uTexelSize * 0.5 * uOffset;

    vec4 sum = texture(uSource, vUv) * 4.0;
    sum += texture(uSource, vUv - halfpixel);
    sum += texture(uSource, vUv + halfpixel);
    sum += texture(uSource, vUv + vec2(halfpixel.x, -halfpixel.y));
    sum += texture(uSource, vUv - vec2(halfpixel.x, -halfpixel.y));

    FragColor = vec4(sum.rgb / 8.0, 1.0);
}
