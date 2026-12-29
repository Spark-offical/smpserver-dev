#version 330
uniform sampler2D MarksSampler;
uniform sampler2D PreviousSampler;
out vec2 screenUV;
flat out mat3 reprojection;
flat out vec4 phone;
flat out vec2 mount;
flat out int activeLock;

const float PI = 3.14159265359;

// Map a world direction to the vanilla camera's right, up and backward axes.
mat3 view(float yaw, float pitch) {
    float c=cos(yaw), s=sin(yaw), u=cos(pitch), v=sin(pitch);
    return mat3(-c,-v*s,u*s, 0,u,v, -s,v*c,-u*c);
}

void main() {
    screenUV = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(2.0 * screenUV - 1.0, 0.0, 1.0);
    activeLock = 0;
    phone = vec4(0.0);
    mount = vec2(1.0,0.0);
    reprojection = mat3(1.0);
    if (textureSize(MarksSampler,0).x < 10) return;
    float d[10];
    for (int i=0; i<10; i++) {
        vec4 mark = round(texelFetch(MarksSampler,ivec2(i,0),0)*255.0);
        if (mark.b != float(173+i) || mark.a != 0.0) return;
        d[i] = dot(mark.rg,vec2(256.0,1.0))/65535.0;
    }
    vec2 focal = vec2(d[4],d[9])*16.0;
    phone = vec4(d[1],d[7],d[6],d[2])*4.0-1.5; // left, bottom, right, top in UV
    if (any(lessThanEqual(focal,vec2(0.01))) || any(lessThanEqual(phone.zw,phone.xy))) return;
    vec2 now = (vec2(d[3],d[8])-0.5)*(2.0*PI);
    vec2 lockAt = vec2(d[0]*(65535.0/65536.0)*2.0*PI,(d[5]-0.5)*PI);
    mat3 rot = view(now.x,now.y) * transpose(view(lockAt.x,lockAt.y));
    // Ignore quantisation noise and bypass invalid markers or a third-person flip.
    if (rot[2].z < 0.80 || length(rot[2].xy) < 0.00014) return;
    mat3 lens = mat3(focal.x,0,0, 0,focal.y,0, 0,0,-1);
    reprojection = lens * rot * inverse(lens);
    // The display rides 0.18 blocks above the eye, 0.48 in front of it.
    // Until the server replies, pitch changes its depth and vertical offset.
    // Map the locked screen point back onto the displaced glass.
    const float ratio = 0.18/0.48;
    mount = vec2(1.0-ratio*(sin(now.y)-sin(lockAt.y)),
                 0.5*focal.y*ratio*(cos(now.y)-cos(lockAt.y)));
    activeLock = 1;
    // Reuse the border only across identical lock angles and projection scales.
    // Never reuse the previous image after a right drag or resolution change.
    for (int i=0; i<10; i++) {
        if (i%5==0 || i%5==4) {
            ivec2 at = ivec2(i,0);
            if (texelFetch(PreviousSampler,at,0) != texelFetch(MarksSampler,at,0)) return;
        }
    }
    activeLock = 2;
}
