#version 150

in vec2 texCoord;
in vec2 texelSize;
in float offset;
in vec4 sampleBounds;

out vec4 fragColor;

uniform sampler2D Sampler0;

void main() {
    vec2 low = max(sampleBounds.xy, texelSize * 0.5);
    vec2 high = min(sampleBounds.zw, vec2(1.0) - texelSize * 0.5);
    vec2 uv = clamp(texCoord, low, high);
    vec2 halfpixel = texelSize * 0.5 * offset;

    vec4 sum = texture(Sampler0, uv) * 4.0;
    sum += texture(Sampler0, clamp(uv - halfpixel.xy, low, high));
    sum += texture(Sampler0, clamp(uv + halfpixel.xy, low, high));
    sum += texture(Sampler0, clamp(uv + vec2(halfpixel.x, -halfpixel.y), low, high));
    sum += texture(Sampler0, clamp(uv - vec2(halfpixel.x, -halfpixel.y), low, high));

    fragColor = sum / 8.0;
}