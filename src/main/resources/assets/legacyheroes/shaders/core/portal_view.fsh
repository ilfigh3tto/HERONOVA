#version 150

// Incolla nel cerchio l'immagine dell'altra parte, ripresa dallo stesso punto di vista: basta lo stesso pixel dello schermo.
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec3 beyond = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0).rgb;
    fragColor = vec4(mix(vertexColor.rgb, beyond, vertexColor.a), 1.0) * ColorModulator;
}
