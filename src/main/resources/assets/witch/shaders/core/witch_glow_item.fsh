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
#define GLOW_R 0.35
#define GLOW_G 0.95
#define GLOW_B 1.0
#endif

float solid(vec2 uv) {
    return texture(Sampler0, uv).a < 0.1 ? 0.0 : 1.0;
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }

    // linha FINA: so a metade externa (0.45 texel) dos texels que encostam em vazio, por face (4 vizinhos)
    vec2 sz = vec2(textureSize(Sampler0, 0));
    vec2 f = fract(texCoord0 * sz);
    vec2 px = 1.0 / sz;
    float e1 = 0.0;
    if (solid(texCoord0 + vec2( 1.0, 0.0) * px) < 0.5) e1 = max(e1, 1.0 - smoothstep(0.0, 0.45, 1.0 - f.x));
    if (solid(texCoord0 + vec2(-1.0, 0.0) * px) < 0.5) e1 = max(e1, 1.0 - smoothstep(0.0, 0.45, f.x));
    if (solid(texCoord0 + vec2(0.0,  1.0) * px) < 0.5) e1 = max(e1, 1.0 - smoothstep(0.0, 0.45, 1.0 - f.y));
    if (solid(texCoord0 + vec2(0.0, -1.0) * px) < 0.5) e1 = max(e1, 1.0 - smoothstep(0.0, 0.45, f.y));
    float t = GameTime * 1200.0 * 8.0;
    float pulse = 0.9 + 0.1 * sin(t * 2.5 + (texCoord0.x + texCoord0.y) * 40.0);
    vec3 glow = vec3(GLOW_R, GLOW_G, GLOW_B);

    vec3 col = tex.rgb;
    // branco luminoso, so um toque da cor escolhida
    col = mix(col, mix(glow, vec3(1.0), 0.8) * 1.7 * pulse, e1 * 0.97);

    vec4 color = vec4(col, tex.a);
    color *= vertexColor * ColorModulator;
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    // a linha brilha mesmo no escuro: so um pouco do lightmap nela
    vec4 lm = mix(lightMapColor, vec4(1.0), e1 * 0.8);
    color *= lm;

    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
