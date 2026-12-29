#version 330
uniform sampler2D InSampler;
uniform sampler2D MarksSampler;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    fragColor = p.y == 0 && p.x < 10 ? texelFetch(MarksSampler,p,0) : texture(InSampler,texCoord);
}
