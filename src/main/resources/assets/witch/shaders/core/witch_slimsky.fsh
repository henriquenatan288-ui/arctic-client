#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

in vec3 pos;

out vec4 fragColor;

// Slim Sky do Card Client: ceu quase preto (as estrelas continuam sendo as do jogo) com uma faixa suave de brilho acima do
// horizonte, mais forte num lado e quase sumindo no outro. ColorModulator.rgb = cor da faixa, .a = intensidade;
// a < 0 = passe de baixo do horizonte (mesmo vertex shader do plasma). Mesma convencao do witch_plasma.fsh:
// GameTime volta ao zero a cada dia do jogo, entao a animacao e periodica em GameTime (sem pulo).

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

void main() {
    vec3 d = normalize(pos);
    bool below = ColorModulator.a < 0.0;
    float inten = abs(ColorModulator.a);

    // fundo: quase preto, um pouco mais claro colado no horizonte (igual nos dois passes: continuo no horizonte)
    float e = below ? 0.0 : clamp(d.y, 0.0, 1.0); // seno da elevacao
    vec3 night = vec3(0.004, 0.005, 0.010);
    vec3 col = night * (1.5 - 0.5 * smoothstep(0.0, 0.25, e));

    if (!below) {
        float t = GameTime * 6.2831853;
        float az = atan(d.z, d.x);
        // ruido sobre o circulo do azimute (cos/sin) para nao ter emenda; a deriva e um circulo em GameTime (periodica)
        vec2 c = vec2(cos(az), sin(az));
        vec2 drift = vec2(cos(t), sin(t)) * 0.9;
        float n = vnoise(c * 1.4 + drift);
        float n2 = vnoise(c * 2.7 - drift.yx + 7.3);

        // faixa assimetrica: cai rapido abaixo do centro e devagar acima; o centro ondula de leve com o azimute
        float centre = 0.14 + (n2 - 0.5) * 0.05;
        float x = e - centre;
        float w = x < 0.0 ? 0.050 : 0.115;
        float band = exp(-(x * x) / (2.0 * w * w));

        // variacao ao longo do horizonte: forte de um lado, quase sumindo no outro
        float variation = mix(0.18, 1.0, smoothstep(0.15, 0.85, n));

        col += ColorModulator.rgb * (band * variation * inten * 0.62);
    }

    // dither de +-0.5/255: o degrade e muito escuro e sem isso aparecem degraus (banding) de 8 bits
    col += (hash(gl_FragCoord.xy) - 0.5) / 255.0;
    fragColor = vec4(col, 1.0);
}
