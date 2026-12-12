#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;

out vec4 fragColor;

// cor do brilho vem como define (um pipeline por cor, ver GlowItems.java)
#ifndef GLOW_R
#define GLOW_R 1.0
#define GLOW_G 1.0
#define GLOW_B 1.0
#endif

// Silhueta do item em cor solida e luminosa (sem luz do mundo): as copias deslocadas formam o contorno por fora.
void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }
    float t = GameTime * 1200.0 * 8.0;
    float pulse = 0.93 + 0.07 * sin(t * 2.5);
    vec3 col = mix(vec3(GLOW_R, GLOW_G, GLOW_B), vec3(1.0), 0.22) * 1.3 * pulse;
    vec4 color = vec4(col, 1.0) * ColorModulator;
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
