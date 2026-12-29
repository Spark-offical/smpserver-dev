#version 330
uniform sampler2D WorldSampler;
uniform sampler2D PreviousSampler;
in vec2 screenUV;
flat in mat3 reprojection;
flat in vec4 phone;
flat in vec2 mount;
flat in int activeLock;
out vec4 fragColor;

// Compress the last strip of available scenery instead of sampling off-screen
// or copying an edge of the phone into the world.
float fit(float travel, float space) {
    if (travel <= 0.0) return 1.0;
    return smoothstep(0.0, 2.0*travel+0.002, max(space,0.0));
}

void main() {
    vec2 pos = screenUV;
    float reuse = 0.0;
    if (activeLock != 0) {
        vec3 src = reprojection * vec3(2.0*pos-1.0,1.0);
        vec2 delta = 0.5*(src.xy/max(src.z,0.1)+1.0)-pos;
        // Pad the glass for the arrow tip and the part of the cursor outside it.
        vec2 size = phone.zw-phone.xy;
        vec2 low = phone.xy-size*vec2(0.03,0.05);
        vec2 high = phone.zw+size*vec2(0.10,0.025);
        vec2 onGlass = (pos-0.5+vec2(0.0,mount.y))/mount.x+0.5;
        vec2 gap = max(low-onGlass,onGlass-high);
        vec2 diff = abs(pos+delta-onGlass);
        float mask = max(fit(diff.x+0.008,gap.x),fit(diff.y+0.008,gap.y));
        vec2 space = mix(pos,1.0-pos,greaterThan(delta,vec2(0)));
        vec2 scale = vec2(fit(abs(delta.x),space.x),fit(abs(delta.y),space.y));
        pos = mix(clamp(onGlass,0.0,1.0),pos+delta*scale,mask);
        if (activeLock == 2 && (gl_FragCoord.y >= 1.0 || gl_FragCoord.x >= 10.0)) {
            // Only fill the missing fringe of the world, never the live phone.
            // Always mix in fresh pixels, and drop history on a settled frame.
            vec2 outside = gap/size;
            float background = smoothstep(0.0,0.025,max(outside.x,outside.y));
            float clipped = 1.0 - min(scale.x,scale.y)*mask;
            reuse = 0.92 * background * smoothstep(0.0,0.55,clipped);
        }
    }
    fragColor = texture(WorldSampler,pos);
    if (reuse > 0.0) fragColor.rgb = mix(fragColor.rgb,texture(PreviousSampler,screenUV).rgb,reuse);
}
