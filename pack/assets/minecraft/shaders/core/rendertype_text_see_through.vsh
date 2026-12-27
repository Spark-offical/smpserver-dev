#version 330
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
out vec4 vertexColor;
out vec2 texCoord0;

// Kestrel's private bitmap run encodes style, X, and Y/anchor in the text color.
// Only use the ratio of the projection scales: zoom and speed cancel out.
void main() {
    texCoord0 = UV0;
    ivec3 tag = ivec3(round(255.0 * Color.rgb));
    int corner = gl_VertexID & 3;
    vec2 uv = vec2(corner >= 2 ? 1.0 : 0.0, (corner == 1 || corner == 2) ? 1.0 : 0.0);
    float aspect = abs(ProjMat[1][1] / ProjMat[0][0]);
    if (tag.r==201 && tag.b==241 && tag.g<96 && abs(ProjMat[3][3])<0.9) {
        int index = tag.g / 16;
        float phase = float(tag.g % 16) / 16.0;
        float unit = min(2.0 / 740.0, 2.0 * aspect / 850.0);
        float offset = float(index-2) - phase;
        float center = offset*118.0 + clamp(offset,-1.0,1.0)*17.0;
        vec2 extent = vec2(112.0,72.0) * (1.0 + 0.27*max(0.0,1.0-abs(offset)));
        if (index==0 || index==5) {
            extent.x = 118.0 * (index==0 ? 1.0-phase : phase) - 6.0;
            center = sign(offset) * (309.0-extent.x*0.5);
        }
        vec2 card = (uv - 0.5) * extent + vec2(center,0);
        gl_Position = vec4(vec2(0,-0.52) + card*vec2(unit/aspect,-unit),-0.98,1);
        vertexColor = vec4(1,1,1,1.0-0.14*smoothstep(1.0,2.0,abs(offset)));
        return;
    }
    int style = tag.r - 221;
    int row = tag.b & 127;
    if (style < 0 || style > 11 || tag.g > 184 || row > 68 || Color.a < 0.94 || abs(ProjMat[3][3]) > 0.9) {
        vertexColor = Color;
        gl_Position = ProjMat * (ModelViewMat * vec4(Position, 1.0));
        return;
    }
    vec4 mint = vec4(.31,.96,.82,1);
    vec4 ice = vec4(.93,.98,1,1);
    vec4 amber = vec4(1,.72,.31,1);
    vec2 size = vec2(5,7);
    vertexColor = ice;
    if (style == 0) { size = vec2(184,68); vertexColor = vec4(.028,.067,.094,.88); }
    if (style == 1) { size = vec2(2,68); vertexColor = mint; }
    if (style == 2) { size = vec2(1,48); vertexColor = vec4(.25,.37,.42,.86); }
    if (style == 3 || style == 4 || style == 5) {
        size = vec2(4,4);
        vertexColor = style == 3 ? vec4(.17,.24,.27,1) : (style == 4 ? mint : amber);
    }
    if (style == 6) vertexColor = vec4(.60,.73,.79,1);
    if (style == 7) vertexColor = mint;
    if (style == 8) vertexColor = amber;
    if (style == 10 || style == 11) {
        size *= 3.5;
        vertexColor = style == 10 ? ice : amber;
    }
    float stepY = min(2.0 / 480.0, 2.0 * aspect / 660.0);
    vec2 point = vec2(float(tag.g),float(row)) + uv * size;
    bool left = tag.b >= 128;
    point.x += left ? 12.0 : -196.0;
    point.y += 12.0;
    vec2 origin = vec2(left ? -1.0 : 1.0, 1.0);
    gl_Position = vec4(origin + point * vec2(stepY / aspect, -stepY), -0.99, 1.0);
}
