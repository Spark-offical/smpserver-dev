#version 330
#moj_import <minecraft:dynamictransforms.glsl>
uniform sampler2D Sampler0;
in vec4 tint;
in vec2 uv;
flat in int channel;
flat in vec4 sampleData;
out vec4 fragColor;

void main() {
    if (channel < 0) {
        if (texture(Sampler0,uv).a == 0.0) discard;
        fragColor = ColorModulator * vec4(tint.rgb,1.0);
        return;
    }
    int x = int(gl_FragCoord.x);
    int slot = x - 5*channel;
    if (gl_FragCoord.y >= 1.0 || slot < 0 || slot > 4) discard;
    vec4 data = sampleData * vec4(0.125,0.125,0.15915494309,0.0625) + vec4(0.5,0.5,0.5,0.0);
    vec2 bytes = round(tint.gb * 255.0);
    if (slot > 0) {
        int q = int(round(clamp(data[slot-1],0.0,1.0)*65535.0));
        bytes = vec2(q >> 8, q & 255);
    }
    // Zero alpha leaves the vanilla outline edge detector blind to this row.
    fragColor = vec4(bytes,173+x,0) / 255.0;
}
