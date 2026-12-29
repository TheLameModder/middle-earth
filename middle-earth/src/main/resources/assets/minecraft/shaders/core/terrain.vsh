#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:chunksection.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

#moj_import <minecraft:me_terrain_vertex.glsl>

void main() {
    // Middle-earth: a water vertex carries its water's description in place of its normal (WaterSurfaceCode.java). It
    // is read out first and the normal taken as vanilla's (0, 1, 0), so water keeps the up face and no sway
    vec4 water;
    vec3 normal = Normal;
    if (meWaterPayload(Normal, water)) normal = vec3(0.0, 1.0, 0.0);
    // a side face's vertex 0.005 of a block under a whole block sways fully, 0.003 under by half
    float under = floor(Position.y + 0.5) - Position.y;
    float sway = abs(normal.y) > 0.5 ? 0.0 : abs(under - 0.005) < 0.0005 ? 1.0 : abs(under - 0.003) < 0.0005 ? 0.5 : 0.0;
    // the face in Direction order (down, up, north, south, west, east), or 6 for cross-shaped plants
    vec3 an = abs(normal);
    int face = max(an.x, max(an.y, an.z)) < 0.9 ? 6
            : an.y >= an.x && an.y >= an.z ? (normal.y > 0.0 ? 1 : 0)
            : an.z >= an.x ? (normal.z > 0.0 ? 3 : 2)
            : (normal.x > 0.0 ? 5 : 4);
    meTerrainVertexWater(Position, Color, UV0, UV2, face, sway, water);
}
