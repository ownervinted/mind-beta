#version 150
uniform sampler2D Sampler0;
layout(std140) uniform RefractionData {
    vec4 area;
    vec4 viewport;
    vec4 sourceInfo;
    vec4 effect;
    vec4 maskInfo;
};
in vec2 screenPosition;
in vec2 sourceUV;
out vec4 fragColor;

float roundBox(vec2 pos, vec2 halfSize, float radius) {
    vec2 q = abs(pos) - (halfSize - radius);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

void main() {
    vec2 center = area.xy + area.zw * 0.5;
    vec2 local = screenPosition - center;
    vec2 halfSize = max(area.zw * 0.5, vec2(0.01));
    float dist;
    if (sourceInfo.w < 0.5) {
        dist = (length(local / halfSize) - 1.0) * min(halfSize.x, halfSize.y);
    } else {
        float radius = clamp(maskInfo.x, 0.0, min(halfSize.x, halfSize.y));
        dist = roundBox(local, halfSize, radius);
    }
    float aa = max(fwidth(dist), 0.65);
    float coverage = 1.0 - smoothstep(-aa, aa, dist);
    if (coverage < 0.002) discard;

    float inside = smoothstep(0.0, 8.0, max(-dist, 0.0));
    float t = sourceInfo.z * effect.y;
    vec2 p = screenPosition * 0.065;
    float wave1 = sin(p.y * 1.37 - t * 2.1 + sin(p.x * 0.6 + t) * 1.1);
    float wave2 = cos(p.x * 0.92 + p.y * 0.48 + t * 1.6);
    float wave3 = sin(p.x * 1.9 - p.y * 0.7 - t * 1.3);
    vec2 offsetPx = vec2(wave1 * 0.67 + wave3 * 0.33,
                         wave2 * 0.70 + wave1 * 0.30) * effect.x * inside;
    // Displacement is in physical framebuffer pixels.
    vec2 uv = clamp(sourceUV + offsetPx * vec2(1.0, -1.0) / sourceInfo.xy,
                    vec2(0.001), vec2(0.999));
    vec2 shift = vec2(effect.w / sourceInfo.x, 0.0);
    vec3 color = vec3(
        texture(Sampler0, clamp(uv + shift, 0.001, 0.999)).r,
        texture(Sampler0, uv).g,
        texture(Sampler0, clamp(uv - shift, 0.001, 0.999)).b
    );
    // Alpha compositing keeps normal scene pixels at the soft boundary.
    fragColor = vec4(color, coverage * effect.z);
}
