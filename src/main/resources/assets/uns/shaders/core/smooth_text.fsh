#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;
layout(location = 0) out vec4 fragColor;

void main() {
    // Average four subpixel samples, staying inside the one-texel atlas gutter.
    vec2 texel = 1.0 / vec2(textureSize(Sampler0, 0));
    vec2 d = min(0.25 * fwidth(texCoord0), 0.5 * texel);
    float coverage = 0.25 * (
        texture(Sampler0, texCoord0 + d).r +
        texture(Sampler0, texCoord0 - d).r +
        texture(Sampler0, texCoord0 + vec2(d.x, -d.y)).r +
        texture(Sampler0, texCoord0 + vec2(-d.x, d.y)).r
    );
    vec4 ink = vertexColor * ColorModulator;
    fragColor = vec4(ink.rgb, ink.a * coverage);
}
