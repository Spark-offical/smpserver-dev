#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform sampler2D Sampler0;
out vec4 tint;
out vec2 uv;
flat out int channel;
flat out vec4 sampleData;

void main() {
    vec4 clip = ProjMat * ModelViewMat * vec4(Position, 1.0);
    gl_Position = clip;
    tint = Color;
    uv = UV0;
    channel = -1;
    sampleData = vec4(0.0);
    int tag = int(round(Color.r * 255.0)) - 214;
    if (tag < 0 || tag > 1 || clip.w < 0.1 || clip.w > 1.2) return;
    ivec3 signature = ivec3(round(textureLod(Sampler0, UV0, 0.0).rgb * 255.0));
    if (any(notEqual(signature, ivec3(19,239,183)))) return;

    // ModelView is Rx(pitch) Ry(yaw - pi). Read this frame, not the
    // rotation last reported to the server. Projection includes walking bob.
    channel = tag;
    vec2 axis = tag == 0 ? -vec2(ModelViewMat[0][0], ModelViewMat[2][0])
                         :  vec2(ModelViewMat[1][1], ModelViewMat[1][2]);
    sampleData = vec4(clip.xy / clip.w, atan(axis.y,axis.x), ProjMat[tag][tag]);
    // Indexed quads. The fragment stage keeps just five pixels of this patch.
    int i = gl_VertexID & 3;
    gl_Position = vec4(i == 1 || i == 2 ? -0.5 : -1.0, i >= 2 ? -0.875 : -1.0, 0.0, 1.0);
}
