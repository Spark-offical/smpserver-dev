#version 330
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:fog.glsl>

in vec4 vertexColor;
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
out vec4 fragColor;

void main() {
    // The gun selects the unit cube containing the eye. No corner can be
    // farther than sqrt(3) from it. Leave distant outlines and debug axes alone.
    ivec4 ink = ivec4(round(vertexColor * 255.0));
    bool outline = all(equal(ink, ivec4(0,0,0,102))) ||
                   all(equal(ink, ivec4(0,0,0,255))) ||
                   all(equal(ink, ivec4(87,255,225,255)));
    if (outline && sphericalVertexDistance < 1.78) discard;
    vec4 line = ColorModulator * vertexColor;
    fragColor = apply_fog(line, sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
