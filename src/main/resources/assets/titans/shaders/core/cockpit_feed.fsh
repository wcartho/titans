#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 0) out vec4 fragColor;

void main() {
    float power = vertexColor.r;
    float sync = vertexColor.g;
    float disturbance = vertexColor.b;
    float time = GameTime * 1200.0;
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 screen = gl_FragCoord.xy / size;
    // Scanlines and grain run in screen space, so every display shares one uniform pattern.
    vec2 pixel = floor(gl_FragCoord.xy / max(size.y / 248.0, 1.0));
    float grain = fract(sin(dot(pixel + floor(time * 24.0), vec2(127.1, 311.7))) * 43758.5453) - 0.5;
    float raster = gl_FragCoord.y / max(size.y / 240.0, 1.0);
    float row = fract(raster);
    float resolution = 1.0 - smoothstep(0.27, 0.9, fwidth(raster));
    float scanlines = 1.0 - (1.0 - smoothstep(0.14, 0.62, row)) * resolution
                            * (0.048 + (1.0 - sync) * 0.10 + disturbance * 0.11);
    float sweep = 1.0 - smoothstep(0.0, 0.10, abs(texCoord0.y - sync));
    float nudge = (1.0 - sync) * (0.009 * sin(pixel.y * 0.21 + time * 17.0));
    vec2 sampleUv = clamp(screen + vec2(nudge, (1.0 - sync) * 0.015), vec2(0.001), vec2(0.999));
    vec3 outside = texture(Sampler0, sampleUv).rgb;
    outside *= vec3(0.93, 0.98, 1.02) * scanlines;
    outside += grain * (0.018 + 0.072 * (1.0 - sync) + 0.055 * disturbance);
    outside += (1.0 - sync) * sweep * vec3(0.022, 0.062, 0.071);
    vec3 glass = vec3(0.018, 0.034, 0.041)
               + vec3(0.008, 0.015, 0.017) * (1.0 - texCoord0.y);
    float lockedRows = mix(smoothstep(texCoord0.y - 0.06, texCoord0.y + 0.06, sync), 1.0, sync);
    vec3 color = mix(glass, outside, power * lockedRows);
    if (vertexColor.a > 0.5) {
        // The aim mark is carried by the feed and stays tied to the center of the outside image.
        vec2 p = abs(gl_FragCoord.xy - size * 0.5);
        float unit = clamp(size.y / 720.0, 1.0, 2.8);
        bool line = p.y < unit && p.x > 7.0 * unit && p.x < 13.0 * unit;
        bool dotMark = max(p.x, p.y) < unit;
        bool outline = p.y < 2.2 * unit && p.x > 6.0 * unit && p.x < 14.0 * unit
                    || max(p.x, p.y) < 2.1 * unit;
        // A hit marker: four diagonal ticks around the reticle while the alpha is lowered.
        float hit = clamp((1.0 - vertexColor.a) * 2.0, 0.0, 1.0);
        if (hit > 0.02) {
            float diag = abs(p.x - p.y);
            float reach = max(p.x, p.y);
            bool tick = diag < 1.2 * unit && reach > 10.0 * unit && reach < 19.0 * unit;
            if (tick) color = mix(color, vec3(1.0, 0.93, 0.8), hit);
        }
        if (outline) color = vec3(0.025, 0.065, 0.069);
        if (line || dotMark) color = vec3(0.49, 0.93, 0.82);
    }
    fragColor = vec4(color, 1.0);
}
