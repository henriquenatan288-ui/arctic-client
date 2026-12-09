#version 330

// Shaders: Clean - nitidez, clareza (contraste local), vibrancia, curva filmica suave, tom dividido
// (sombra fria / luz quente), brilho suave e vinheta. Post effect do jogo: o HUD nao e afetado.
uniform sampler2D InSampler;
uniform sampler2D DepthSampler; // profundidade do mundo (use_depth_buffer)

in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform CleanConfig {
    vec4 A; // x nitidez, y vibrancia, z contraste, w vinheta
    vec4 B; // x brilho suave (bloom), y tom dividido, z exposicao, w clareza
    vec4 C; // x oclusao ambiente (SSAO), y raio da oclusao (blocos), z neblina de profundidade, w luz indireta (cor vizinha)
    vec4 D; // rgb tinta do estilo, w forca da tinta
    vec4 E; // rgb elevacao das sombras (cor do estilo), w forca
};

out vec4 fragColor;

const vec3 LUM = vec3(0.2126, 0.7152, 0.0722);

const float NEAR = 0.05;
const float TAN_HALF = 0.70; // ~FOV 70 (a reconstrucao 3D so precisa ser aproximada)

float linZ(float d) {
    return NEAR / max(1.0 - d * 0.9999, 1e-6);
}

vec3 viewPos(vec2 uv, float z, float aspect) {
    vec2 ndc = uv * 2.0 - 1.0;
    return vec3(ndc.x * aspect * TAN_HALF * z, ndc.y * TAN_HALF * z, -z);
}

float ign(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}


void main() {
    vec2 px = 1.0 / InSize;
    vec3 c = texture(InSampler, texCoord).rgb;


    // ---- Shader real (usa a profundidade do mundo) ----
    float d0 = texture(DepthSampler, texCoord).r;
    if (d0 < 0.99999 && (C.x > 0.0 || C.z > 0.0)) {
        float aspect = InSize.x / InSize.y;
        float z0 = linZ(d0);
        vec3 p0 = viewPos(texCoord, z0, aspect);
        float far0 = smoothstep(0.6, 1.6, z0); // some na mao e em blocos colados na camera

        if (C.x > 0.0) {
            // normal a partir da profundidade: escolhe o vizinho de menor diferenca (sem borda falsa)
            vec2 ox = vec2(px.x, 0.0), oy = vec2(0.0, px.y);
            vec3 pr = viewPos(texCoord + ox, linZ(texture(DepthSampler, texCoord + ox).r), aspect);
            vec3 pl = viewPos(texCoord - ox, linZ(texture(DepthSampler, texCoord - ox).r), aspect);
            vec3 pu = viewPos(texCoord + oy, linZ(texture(DepthSampler, texCoord + oy).r), aspect);
            vec3 pd = viewPos(texCoord - oy, linZ(texture(DepthSampler, texCoord - oy).r), aspect);
            vec3 dx = abs(pr.z - p0.z) < abs(p0.z - pl.z) ? pr - p0 : p0 - pl;
            vec3 dy = abs(pu.z - p0.z) < abs(p0.z - pd.z) ? pu - p0 : p0 - pd;
            vec3 n = normalize(cross(dx, dy));
            if (n.z < 0.0) n = -n; // aponta para a camera

            // raio da oclusao em pixels (C.y blocos no mundo), limitado para nao estourar o cache de texturas
            float rPix = clamp(C.y * (InSize.y * 0.5 / TAN_HALF) / z0, 3.0, 64.0);
            float rot = ign(gl_FragCoord.xy) * 6.2831853;
            float occ = 0.0;
            vec3 bleed = vec3(0.0);
            const int N = 12;
            for (int i = 0; i < N; i++) {
                float t = (float(i) + 0.5) / float(N);
                float ang = rot + float(i) * 2.39996;
                vec2 uv = texCoord + vec2(cos(ang), sin(ang)) * sqrt(t) * rPix * px;
                float zs = linZ(texture(DepthSampler, uv).r);
                vec3 v = viewPos(uv, zs, aspect) - p0;
                float dv = dot(v, v);
                float facing = max(dot(n, v) / sqrt(dv + 1e-4) - 0.12, 0.0);   // bloqueia so o que esta "acima" da superficie
                float range = 1.0 - smoothstep(C.y, C.y * 2.2, sqrt(dv));      // ignora objetos muito distantes em profundidade
                float o = facing * range;
                occ += o;
                bleed += texture(InSampler, uv).rgb * o;
            }
            occ /= float(N);
            float ao = clamp(1.0 - C.x * occ * 2.2, 0.0, 1.0);
            ao = mix(1.0, ao, far0);
            c *= ao;
            // luz indireta: a cor das superficies vizinhas que tapam a luz "vaza" um pouco nas dobras
            c += bleed / float(N) * C.w * (1.0 - ao) * 0.9;
        }

        if (C.z > 0.0) {
            // neblina de profundidade: afasta o fundo, cor do ceu aproximada pela luminosidade geral da tela
            float amb = 0.0;
            amb += dot(texture(InSampler, vec2(0.5, 0.5)).rgb, LUM);
            amb += dot(texture(InSampler, vec2(0.25, 0.7)).rgb, LUM);
            amb += dot(texture(InSampler, vec2(0.75, 0.7)).rgb, LUM);
            amb += dot(texture(InSampler, vec2(0.5, 0.85)).rgb, LUM);
            amb = clamp(amb * 0.25, 0.0, 1.0);
            vec3 hazeCol = mix(vec3(0.66, 0.74, 0.92), D.w > 0.0 ? D.rgb : vec3(0.66, 0.74, 0.92), 0.6) * (0.25 + amb * 0.9);
            float haze = 1.0 - exp(-max(z0 - 24.0, 0.0) * 0.0045 * C.z);
            c = mix(c, hazeCol, clamp(haze, 0.0, 0.55));
        }
    }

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

    // brilho das luzes: espiral de 12 amostras (sem padrao de estrela), so luz forte (joelho suave),
    // mantem a cor da propria luz (tocha laranja, lanterna azulada) em vez de tingir tudo
    if (B.x > 0.0) {
        vec3 glow = vec3(0.0);
        float wsum = 0.0;
        for (int i = 0; i < 12; i++) {
            float r = (float(i) + 0.5) / 12.0;
            float ang = float(i) * 2.39996;
            vec2 o = vec2(cos(ang), sin(ang)) * sqrt(r) * px * 9.0;
            vec3 s = texture(InSampler, texCoord + o).rgb;
            float knee = smoothstep(0.62, 1.0, dot(s, LUM));
            float w = 1.0 - r * 0.55;
            glow += s * knee * w;
            wsum += w;
        }
        c += glow / wsum * 0.55 * B.x;
    }

    c *= B.z;

    // vibrancia: satura mais o que esta apagado, preserva cores ja fortes e tons de pele
    float l = dot(c, LUM);
    float sat = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    c = mix(vec3(l), c, 1.0 + A.y * (1.0 - clamp(sat * 1.6, 0.0, 1.0)));

    // contraste em curva S suave
    c = clamp(c, 0.0, 1.0);
    c = mix(c, c * c * (3.0 - 2.0 * c), A.z * smoothstep(0.05, 0.4, dot(c, LUM)));

    // curva filmica: comprime so as luzes acima de 0.8 (sem estourar o branco)
    vec3 over = max(c - vec3(0.8), vec3(0.0));
    c = min(c, vec3(0.8)) + 0.2 * (1.0 - exp(-over * 5.0));

    // tom dividido: sombras levemente frias, luzes levemente quentes
    float lt = dot(c, LUM);
    c *= mix(vec3(1.0 - 0.025 * B.y, 1.0, 1.0 + 0.035 * B.y), vec3(1.0 + 0.035 * B.y, 1.0 + 0.01 * B.y, 1.0 - 0.03 * B.y), smoothstep(0.15, 0.85, lt));

    float r = length((texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0));
    c *= 1.0 - A.w * smoothstep(0.45, 1.15, r);

    // estilo (Fantasia / Love / Por do sol): tinta global e sombras levemente coloridas; zero nos estilos 1-3
    c = mix(c, c * D.rgb, D.w);
    c += E.rgb * E.w * (1.0 - smoothstep(0.2, 0.7, dot(c, LUM)));

    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
