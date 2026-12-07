#version 330

// Shaders: Clean - mundo mais limpo e bonito: nitidez leve, cor viva sem exagero, contraste suave,
// brilho suave nas luzes e vinheta discreta. Post effect do jogo: o HUD nao e afetado.
uniform sampler2D InSampler;

in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform CleanConfig {
    vec4 A; // x nitidez, y saturacao, z contraste, w vinheta
    vec4 B; // x brilho suave (bloom), y calor (tinta quente), z reservado, w reservado
};

out vec4 fragColor;

const vec3 LUM = vec3(0.2126, 0.7152, 0.0722);

void main() {
    vec2 px = 1.0 / InSize;
    vec3 c = texture(InSampler, texCoord).rgb;

    // nitidez (unsharp mask com 4 vizinhos), limitada para nao criar halo
    vec3 n = texture(InSampler, texCoord + vec2( px.x, 0.0)).rgb
           + texture(InSampler, texCoord + vec2(-px.x, 0.0)).rgb
           + texture(InSampler, texCoord + vec2(0.0,  px.y)).rgb
           + texture(InSampler, texCoord + vec2(0.0, -px.y)).rgb;
    vec3 detail = c - n * 0.25;
    c += clamp(detail, vec3(-0.08), vec3(0.08)) * A.x;

    // brilho suave: so o que passa de 0.75 de luminancia, borrado com 8 amostras em anel
    vec3 glow = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 0.785398;
        vec2 o = vec2(cos(a), sin(a)) * px * 3.0;
        vec3 s = texture(InSampler, texCoord + o).rgb;
        glow += max(s - vec3(0.75), vec3(0.0));
    }
    c += glow * 0.125 * B.x;

    // saturacao + contraste em curva suave (S leve, sem esmagar sombras)
    float l = dot(c, LUM);
    c = mix(vec3(l), c, A.y);
    c = mix(c, c * c * (3.0 - 2.0 * c), A.z);
    c *= vec3(1.0 + 0.04 * B.y, 1.0 + 0.015 * B.y, 1.0 - 0.03 * B.y);

    float r = length((texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0));
    c *= 1.0 - A.w * smoothstep(0.45, 1.15, r);

    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
