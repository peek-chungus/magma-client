#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D LastSampler;

layout(std140) uniform MotionBlur {
    float Keep;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 now = texture(InSampler, texCoord);
    if (Keep <= 0.0) {
        fragColor = now;
        return;
    }
    vec3 change = now.rgb - texture(LastSampler, texCoord).rgb;
    // Colors are stored in steps of 1/255. Always moving at least one step stops faint trails from staying forever.
    vec3 left = sign(change) * max(min(abs(change) * Keep, abs(change) - 1.0 / 255.0), 0.0);
    fragColor = vec4(now.rgb - left, now.a);
}
