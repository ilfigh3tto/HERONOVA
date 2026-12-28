#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec3 Origin;
uniform vec3 Up;
uniform vec3 EdgeColor;
uniform float Front;
uniform float Delay;
uniform float Mode;
uniform float Time;

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
in vec3 modelPos;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a < 0.1) {
        discard;
    }
    vec4 lit = color * vertexColor * ColorModulator;
    // Ogni pixel della texture e' un nanite
    vec2 texel = floor(texCoord0 * vec2(textureSize(Sampler0, 0)));
    float fine = hash(texel);
    float flicker = hash(texel + floor(Time * 18.0));

    if (Mode > 0.5) {
        // Ologramma: la parte gia' costruita e' solida, il resto sono righe di luce che scorrono
        float height = dot(modelPos - Origin, Up) / dot(Up, Up);
        float built = Front * 2.1 - height;
        if (built > 0.0) {
            float edge = 1.0 - smoothstep(0.0, 0.08, built);
            fragColor = vec4(lit.rgb + EdgeColor * edge * 1.5, 1.0);
        } else {
            float lines = 0.55 + 0.45 * sin(height * 130.0 - Time * 7.0);
            float brightness = dot(color.rgb, vec3(0.35, 0.5, 0.15));
            float alpha = (0.16 + 0.5 * brightness) * lines * (0.88 + 0.12 * flicker);
            fragColor = vec4(EdgeColor * (0.55 + brightness), alpha);
        }
        return;
    }

    float coarse = hash(floor(texel / 4.0) + 17.0);
    float streaks = hash(vec2(floor(texel.x / 2.0), 3.0));
    // Il fronte avanza a lingue irregolari, non come una sfera perfetta
    float age = Front - distance(modelPos, Origin) - Delay - coarse * 0.20 - streaks * 0.12 - fine * 0.06;
    if (age < 0.0) {
        // Avanguardia: naniti isolati che corrono davanti al fronte
        if (age < -0.20 || flicker < 0.86 - age * 0.6) {
            discard;
        }
        fragColor = linear_fog(vec4(mix(vec3(0.10, 0.12, 0.15), EdgeColor, fine), 1.0), vertexDistance, FogStart, FogEnd, FogColor);
        return;
    }
    float light = 0.35 + 0.65 * max(max(vertexColor.r, vertexColor.g), vertexColor.b);
    // Metallo liquido che brulica prima di fissarsi
    float ripple = 0.5 + 0.5 * sin(age * 46.0 - Time * 16.0 + coarse * 6.0);
    vec3 metal = mix(vec3(0.07, 0.08, 0.10), vec3(0.62, 0.68, 0.76), flicker * flicker * 0.7 + ripple * 0.3) * light;
    float settled = smoothstep(0.12, 0.50, age + fine * 0.15);
    vec3 rgb = mix(metal, lit.rgb, settled);
    rgb += EdgeColor * (1.0 - smoothstep(0.0, 0.07, age)) * 1.5;
    // Circuiti che restano accesi un attimo dopo il passaggio
    float vein = step(0.90, coarse) * (1.0 - smoothstep(0.25, 0.85, age));
    rgb += EdgeColor * vein * (0.45 + 0.55 * sin(Time * 15.0 + coarse * 50.0));
    fragColor = linear_fog(vec4(rgb, 1.0), vertexDistance, FogStart, FogEnd, FogColor);
}
