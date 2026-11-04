#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D BeforeSampler;
uniform sampler2D AfterSampler;
uniform sampler2D DepthBeforeSampler;
uniform sampler2D DepthAfterSampler;

layout(std140) uniform MaskData {
    vec4 params;
};

void main() {
    vec3 beforeColor = texture(BeforeSampler, texCoord).rgb;
    vec3 afterColor = texture(AfterSampler, texCoord).rgb;
    float beforeDepth = texture(DepthBeforeSampler, texCoord).r;
    float afterDepth = texture(DepthAfterSampler, texCoord).r;

    float colorDifference = max(max(abs(afterColor.r - beforeColor.r),
                                    abs(afterColor.g - beforeColor.g)),
                                    abs(afterColor.b - beforeColor.b));
    float depthDifference = beforeDepth - afterDepth;

    float colorMask = smoothstep(0.012, 0.045, colorDifference);
    float depthMask = smoothstep(0.000015, 0.00015, depthDifference);
    float mask = max(colorMask, depthMask);

    fragColor = vec4(mask, mask, mask, 1.0);
}
