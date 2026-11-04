#version 150
layout(std140) uniform RefractionData {
    vec4 area;
    vec4 viewport;
    vec4 sourceInfo;
    vec4 effect;
    vec4 maskInfo;
};
out vec2 screenPosition;
out vec2 sourceUV;
void main() {
    vec2 quad[6] = vec2[](
        vec2(0,0), vec2(1,0), vec2(1,1),
        vec2(0,0), vec2(1,1), vec2(0,1)
    );
    vec2 p = quad[gl_VertexID];
    screenPosition = area.xy + p * area.zw;
    vec2 ndc = screenPosition / viewport.xy * 2.0 - 1.0;
    gl_Position = vec4(ndc.x, -ndc.y, 0.0, 1.0);
    sourceUV = vec2(screenPosition.x * viewport.z / sourceInfo.x,
                    1.0 - screenPosition.y * viewport.w / sourceInfo.y);
}
