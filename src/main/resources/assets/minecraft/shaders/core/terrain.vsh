#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:chunksection.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

// Luz da mao (Witch): centro relativo a camera (xyz) e raio (w); cor (rgb) e intensidade (w)
layout(std140) uniform WitchHeldLight {
    vec4 HeldCenter;
    vec4 HeldColor;
};

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

vec4 minecraft_sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return texture(lightMap, clamp((uv / 256.0) + 0.5 / 16.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
}

void main() {
    vec3 pos = Position + (ChunkPosition - CameraBlockPos) + CameraOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    vertexColor = Color * minecraft_sample_lightmap(Sampler2, UV2);
    // luz da mao: queda suave ate o raio (sem luz quando o raio e 0)
    float held = HeldCenter.w > 0.0 ? clamp(1.0 - distance(pos, HeldCenter.xyz) / HeldCenter.w, 0.0, 1.0) : 0.0;
    vertexColor.rgb += HeldColor.rgb * (HeldColor.w * held * held) * Color.rgb;
    texCoord0 = UV0;
}
