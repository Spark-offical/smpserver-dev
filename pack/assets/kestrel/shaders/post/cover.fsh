#version 330
uniform sampler2D PreviousSampler;
uniform sampler2D MarksSampler;
uniform sampler2D DepthSampler;
in vec2 screenUV;
flat in mat3 reprojection;
flat in int activeLock;
out vec4 fragColor;

// At this point the previous pass holds the vanilla glow, and the marker
// buffer holds this frame's corrected scene. Clouds are drawn later using
// uncorrected depth. Restore foreground that has moved across the skyline.
void main() {
    vec4 edge = texture(PreviousSampler,screenUV);
    fragColor = edge;
    if (activeLock == 0 || texture(DepthSampler,screenUV).r < 1.0) return;
    if (gl_FragCoord.y < 1.0 && gl_FragCoord.x < 10.0) return;
    vec3 src = reprojection * vec3(2.0*screenUV-1.0,1.0);
    vec2 uv = 0.5*(src.xy/max(src.z,0.1)+1.0);
    if (texture(DepthSampler,clamp(uv,0.0,1.0)).r < 1.0) {
        vec3 world = texture(MarksSampler,screenUV).rgb;
        fragColor = vec4(mix(world,edge.rgb,edge.a),1.0);
    }
}
