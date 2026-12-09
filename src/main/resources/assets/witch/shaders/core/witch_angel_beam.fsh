#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

// Laser angelical (Sus Solo). texCoord0.x = -1..1 (largura do plano), texCoord0.y = 0..1 (base -> topo).
// vertexColor.rgb = cor da chance, .a = intensidade. Soma luz (blend aditivo). Animacao periodica em GameTime.
const float TAU = 6.2831853;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    float x = texCoord0.x;
    float h = texCoord0.y;

    // perfil: nucleo fino e muito claro + halo largo e suave
    float core = exp(-x * x * 70.0);
    float halo = exp(-x * x * 5.5);

    // faixas de luz que sobem (periodo inteiro por dia do jogo: sem pulo)
    float rise = 0.72 + 0.28 * sin(h * 22.0 - GameTime * TAU * 900.0);
    float rise2 = 0.85 + 0.15 * sin(h * 9.0 - GameTime * TAU * 450.0 + 1.7);
    float pulse = 0.88 + 0.12 * sin(GameTime * TAU * 360.0);

    // brilhos pequenos subindo dentro do halo
    float cell = floor(h * 36.0 - GameTime * 600.0);
    float rnd = hash(vec2(cell, floor(x * 3.0 + 3.0)));
    float spark = step(0.93, rnd) * smoothstep(0.0, 0.5, 1.0 - abs(fract(h * 36.0 - GameTime * 600.0) - 0.5) * 2.0) * halo;

    // altura: forte perto do chao, esvanece suave no topo
    float vert = pow(1.0 - h, 1.35) * smoothstep(0.0, 0.03, h);

    // cor angelical: dourado quente nas bordas, branco no nucleo, com um toque da cor da chance
    vec3 gold = vec3(1.0, 0.86, 0.55);
    vec3 holy = mix(gold, vec3(1.0), core);
    holy = mix(holy, vertexColor.rgb, 0.28);

    float a = (core * 1.0 + halo * 0.38 + spark * 0.9) * vert * rise * rise2 * pulse * vertexColor.a;
    fragColor = vec4(holy * (1.0 + core * 0.6), clamp(a, 0.0, 1.0));
}
