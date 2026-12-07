#version 330

// Shaders: Clean - nitidez, clareza (contraste local), vibrancia, curva filmica suave, tom dividido
// (sombra fria / luz quente), brilho suave e vinheta. Post effect do jogo: o HUD nao e afetado.
uniform sampler2D InSampler;

in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform CleanConfig {
    vec4 A; // x nitidez, y vibrancia, z contraste, w vinheta
    vec4 B; // x brilho suave (bloom), y tom dividido, z exposicao, w clareza
    vec4 C; // reservado
};

out vec4 fragColor;

const vec3 LUM = vec3(0.2126, 0.7152, 0.0722);

void main() {
    vec2 px = 1.0 / InSize;
    vec3 c = texture(InSampler, texCoord).rgb;

    // nitidez fina (4 vizinhos), limitada para nao criar halo
    vec3 n4 = texture(InSampler, texCoord + vec2( px.x, 0.0)).rgb
            + texture(InSampler, texCoord + vec2(-px.x, 0.0)).rgb
            + texture(InSampler, texCoord + vec2(0.0,  px.y)).rgb
            + texture(InSampler, texCoord + vec2(0.0, -px.y)).rgb;
    c += clamp(c - n4 * 0.25, vec3(-0.08), vec3(0.08)) * A.x;

    // clareza: contraste local (desvio da media num anel de 2.5 px), so nos tons medios
    if (B.w > 0.0) {
        vec3 ring = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398;
            ring += texture(InSampler, texCoord + vec2(cos(a), sin(a)) * px * 2.5).rgb;
        }
        ring *= 0.125;
        float l0 = dot(c, LUM);
        float mid = 1.0 - abs(l0 * 2.0 - 1.0);
        c += clamp(c - ring, vec3(-0.12), vec3(0.12)) * B.w * mid;
    }

    // brilho suave das luzes (anel largo de 6 px, so acima de 0.72)
    if (B.x > 0.0) {
        vec3 glow = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398 + 0.39;
            glow += max(texture(InSampler, texCoord + vec2(cos(a), sin(a)) * px * 6.0).rgb - vec3(0.72), vec3(0.0));
        }
        c += glow * 0.125 * B.x * vec3(1.0, 0.97, 0.9);
    }

    c *= B.z;

    // vibrancia: satura mais o que esta apagado, preserva cores ja fortes e tons de pele
    float l = dot(c, LUM);
    float sat = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    c = mix(vec3(l), c, 1.0 + A.y * (1.0 - clamp(sat * 1.6, 0.0, 1.0)));

    // contraste em curva S suave
    c = clamp(c, 0.0, 1.0);
    c = mix(c, c * c * (3.0 - 2.0 * c), A.z);

    // curva filmica: comprime so as luzes acima de 0.8 (sem estourar o branco)
    vec3 over = max(c - vec3(0.8), vec3(0.0));
    c = min(c, vec3(0.8)) + 0.2 * (1.0 - exp(-over * 5.0));

    // tom dividido: sombras levemente frias, luzes levemente quentes
    float lt = dot(c, LUM);
    c *= mix(vec3(1.0 - 0.03 * B.y, 1.0, 1.0 + 0.045 * B.y), vec3(1.0 + 0.05 * B.y, 1.0 + 0.015 * B.y, 1.0 - 0.04 * B.y), smoothstep(0.15, 0.85, lt));

    float r = length((texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0));
    c *= 1.0 - A.w * smoothstep(0.45, 1.15, r);

    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
