#version 150

// Riflessi del metallo: il cielo sopra, la terra sotto, l'orizzonte in mezzo e il sole che scivola sulle piastre.
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform mat3 IViewRotMat;

in float vertexDistance;
in vec3 light;
in vec2 texCoord0;
in vec3 viewPos;
in vec3 viewNormal;

out vec4 fragColor;

float height(vec2 uv) {
    return dot(texture(Sampler0, uv).rgb, vec3(0.35, 0.5, 0.15));
}

void main() {
    vec4 base = texture(Sampler0, texCoord0);
    if (base.a < 0.1) {
        discard;
    }
    vec3 eye = normalize(-viewPos);
    vec3 normal = normalize(viewNormal);
    normal = dot(normal, eye) < 0.0 ? -normal : normal;

    // Le linee scure della texture sono scanalature: inclinano un poco la superficie
    vec2 texel = 1.0 / vec2(textureSize(Sampler0, 0));
    vec3 px = dFdx(viewPos);
    vec3 py = dFdy(viewPos);
    vec2 ux = dFdx(texCoord0);
    vec2 uy = dFdy(texCoord0);
    float area = ux.x * uy.y - uy.x * ux.y;
    if (abs(area) > 1.0e-12) {
        vec3 tangent = normalize((px * uy.y - py * ux.y) * sign(area));
        vec3 bitangent = normalize((py * ux.x - px * uy.x) * sign(area));
        float here = height(texCoord0);
        float slopeX = height(texCoord0 + vec2(texel.x, 0.0)) - here;
        float slopeY = height(texCoord0 + vec2(0.0, texel.y)) - here;
        float relief = 1.1 * clamp(1.0 - vertexDistance / 24.0, 0.0, 1.0);
        normal = normalize(normal - relief * (tangent * slopeX + bitangent * slopeY));
    }

    vec3 ray = IViewRotMat * reflect(-eye, normal);
    float facing = max(dot(normal, eye), 0.0);
    float fresnel = pow(1.0 - facing, 3.0);
    float sky = smoothstep(-0.08, 0.3, ray.y) * (0.45 + 0.55 * smoothstep(0.1, 0.95, ray.y));
    float horizon = exp(-pow((ray.y - 0.04) * 8.0, 2.0));
    float sun = pow(max(dot(ray, normalize(vec3(0.45, 0.7, 0.55))), 0.0), 38.0) + 0.7 * pow(max(dot(ray, normalize(vec3(-0.6, 0.6, -0.5))), 0.0), 38.0);
    vec3 tint = mix(vec3(1.0), base.rgb * 1.9, 0.6);
    vec3 shine = tint * (sky * (0.10 + 0.55 * fresnel) + horizon * (0.12 + 0.3 * fresnel)) + mix(vec3(1.0), tint, 0.4) * sun * 0.55;
    float fog = 1.0 - smoothstep(FogStart, FogEnd, vertexDistance);
    fragColor = vec4(shine * light * fog * ColorModulator.rgb, 1.0);
}
