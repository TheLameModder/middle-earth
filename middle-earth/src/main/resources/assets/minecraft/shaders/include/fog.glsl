#version 330

// Vanilla's fog, plus Middle-earth's aerial haze. When the far view is on, the game flags its air fog by an
// environmental start far below zero, and the environmental end carries the visibility in blocks. That haze is
// the real thing: light fades along an exponential with distance, colour and contrast drain before the land
// takes the sky's colour, so the real chunks and the far view sit in one air with no ring at the seam.
// Under water (with the Water setting on) the start is flagged further below still and the end is again the
// visibility: the view stays clear close by and closes in fast, the colours the water lacks absorbed first, so a clear
// lake turns teal with distance and a marsh brown. Lava, powder snow and blindness
// keep vanilla's linear fog.

layout(std140) uniform Fog {
    vec4 FogColor;
    float FogEnvironmentalStart;
    float FogEnvironmentalEnd;
    float FogRenderDistanceStart;
    float FogRenderDistanceEnd;
    float FogSkyEnd;
    float FogCloudsEnd;
};

float linear_fog_value(float vertexDistance, float fogStart, float fogEnd) {
    if (vertexDistance <= fogStart) {
        return 0.0;
    } else if (vertexDistance >= fogEnd) {
        return 1.0;
    }

    return (vertexDistance - fogStart) / (fogEnd - fogStart);
}

bool me_aerial(float environmentalStart) {
    return environmentalStart < -100000.0 && environmentalStart > -1500000.0;
}

bool me_underwater(float environmentalStart) {
    return environmentalStart <= -1500000.0;
}

// under water: the share of the view lost over a distance (squared exponential, 95% at the visibility), and the light
// left in each channel. A channel is absorbed the faster the less of it the water's own colour holds, from the least
// (the water's strongest channel) to the most (one it lacks): blue water loses red first, a brown marsh blue
const float ME_UNDERWATER_REACH = 1.73;
const float ME_UNDERWATER_ABSORB_MIN = 0.6;
const float ME_UNDERWATER_ABSORB_SPAN = 1.9;
// the brightest the water's colour can be and still read as having none
const float ME_UNDERWATER_HUE_FLOOR = 0.02;

float me_underwater_fog(float dist, float visibility) {
    float x = ME_UNDERWATER_REACH * max(dist, 0.0) / max(visibility, 1.0);
    return 1.0 - exp(-x * x);
}

vec3 me_underwater_light(float dist, float visibility, vec3 waterColor) {
    // near black (night, blindness, darkness) the water has no colour to read: every channel is absorbed alike
    float peak = max(waterColor.r, max(waterColor.g, waterColor.b));
    vec3 share = mix(vec3(1.0), waterColor / max(peak, 1e-3), smoothstep(0.0, ME_UNDERWATER_HUE_FLOOR, peak));
    vec3 absorb = ME_UNDERWATER_ABSORB_MIN + ME_UNDERWATER_ABSORB_SPAN * (1.0 - share);
    return exp(-absorb * max(dist, 0.0) / max(visibility, 1.0));
}

// share of the view lost to the air over a distance, for a visibility V (where contrast falls to about 5%)
float me_air(float dist, float visibility) {
    return 1.0 - exp(-3.0 * max(dist, 0.0) / max(visibility, 1.0));
}

float total_fog_value(float sphericalVertexDistance, float cylindricalVertexDistance, float environmentalStart, float environmantalEnd, float renderDistanceStart, float renderDistanceEnd) {
    float env = me_aerial(environmentalStart) ? me_air(sphericalVertexDistance, environmantalEnd)
            : me_underwater(environmentalStart) ? me_underwater_fog(sphericalVertexDistance, environmantalEnd)
            : linear_fog_value(sphericalVertexDistance, environmentalStart, environmantalEnd);
    return max(env, linear_fog_value(cylindricalVertexDistance, renderDistanceStart, renderDistanceEnd));
}

// the aerial haze over a colour: greyed first, then into the fog colour; edge is the render-distance wall
vec3 me_haze(vec3 color, float air, float edge, vec4 fogColor) {
    float lum = dot(color, vec3(0.299, 0.587, 0.114));
    vec3 c = mix(color, vec3(lum), 0.45 * air);
    c = mix(c, fogColor.rgb, min(0.92, air) * fogColor.a);
    return mix(c, fogColor.rgb, edge * fogColor.a);
}

vec4 apply_fog(vec4 inColor, float sphericalVertexDistance, float cylindricalVertexDistance, float environmentalStart, float environmantalEnd, float renderDistanceStart, float renderDistanceEnd, vec4 fogColor) {
    if (me_aerial(environmentalStart)) {
        float air = me_air(sphericalVertexDistance, environmantalEnd);
        float edge = linear_fog_value(cylindricalVertexDistance, renderDistanceStart, renderDistanceEnd);
        return vec4(me_haze(inColor.rgb, air, edge, fogColor), inColor.a);
    }
    if (me_underwater(environmentalStart)) {
        vec3 c = inColor.rgb * me_underwater_light(sphericalVertexDistance, environmantalEnd, fogColor.rgb);
        float f = max(me_underwater_fog(sphericalVertexDistance, environmantalEnd),
                linear_fog_value(cylindricalVertexDistance, renderDistanceStart, renderDistanceEnd));
        return vec4(mix(c, fogColor.rgb, f * fogColor.a), inColor.a);
    }
    float fogValue = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, environmentalStart, environmantalEnd, renderDistanceStart, renderDistanceEnd);
    return vec4(mix(inColor.rgb, fogColor.rgb, fogValue * fogColor.a), inColor.a);
}

float fog_spherical_distance(vec3 pos) {
    return length(pos);
}

float fog_cylindrical_distance(vec3 pos) {
    float distXZ = length(pos.xz);
    float distY = abs(pos.y);
    return max(distXZ, distY);
}
