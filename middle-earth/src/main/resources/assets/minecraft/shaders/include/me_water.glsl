#version 330

// Middle-earth water surface. terrain.fsh hands every water fragment here: the payload from its vertices (flow, depth,
// sea, frost; see me_terrain_vertex.glsl), the face it lies on and the light it gets. The water reflects the sky by
// Fresnel's law: almost clear seen straight down, a bright sheet of sky colour towards the horizon. How much it
// mirrors depends on what water it is: still and sea water mirror fully, a river less, rapids and falls, broken
// and full of air, little. Before that, depth tints it: shallows clear and light, deeps darker and bluer, in the
// biome's own hue. Ripples from a tiling texture (WaterRipples.java) bend the surface: three octaves carried along the
// water's real flow, calm on still water, lined with the current on rivers, broken into whitewater on rapids, streaked
// down falls. The sun (the moon by night) glints off it in a highlight whose spread follows how rough the water is,
// widening into a soft glitter path where its ripples are too far or too fine to draw. The uniforms come from
// WaterLook.java; all zero (Water off) leaves water untouched.

uniform vec4 MeWaterSun;       // xyz to the sun or moon, w highlight strength
uniform vec4 MeWaterSunColor;  // rgb light colour, a the Water setting (0 off .. 3 high)
uniform vec4 MeWaterSky;       // rgb the sky overhead, a the speed where rapids start
uniform vec4 MeWaterGlow;      // rgb the sunrise / sunset glow, a the speed where calm reaches end
uniform vec4 MeWaterWind;      // xy wind, z rain, w day phase
uniform sampler2D MeWaterRipples; // the ripple tile: rg slope, b height, a a second height
uniform vec4 MeWaterShade;     // x 1 while the shadow pass's terms are bound, y the falls in MeWaterFalls, zw spare
uniform sampler2D MeWaterShadeTerms; // the shadow pass's half-resolution terms: r the sun's light, 1 lit
uniform vec4 MeWaterFalls[8];  // the nearest falls' feet: xyz the pool from the camera's block, w the fall's height

// reflectance of water seen head-on (index of refraction 1.33)
const float ME_WATER_F0 = 0.02;
// the lowest a reflected ray may point, so no sky is read from below the horizon
const float ME_WATER_MIN_RAY = 0.02;
// how much each kind of water mirrors the sky
const float ME_MIRROR_STILL = 1.0;
const float ME_MIRROR_CALM = 0.95;
const float ME_MIRROR_RIVER = 0.85;
const float ME_MIRROR_RAPIDS = 0.55;
const float ME_MIRROR_FALL = 0.25;
// depth tint: the depth (blocks) over which water turns from shallow to deep, the shallows' lift and the deep colour
// a biome tint is multiplied by, the alpha range from shallow to deep, and how much a full frost rim keeps of it
const float ME_DEPTH_SCALE = 3.5;
const float ME_SHALLOW_LIFT = 1.12;
const vec3 ME_DEEP_TINT = vec3(0.50, 0.66, 0.78);
const float ME_SHALLOW_ALPHA = 0.55;
const float ME_DEEP_ALPHA = 1.25;
const float ME_MAX_ALPHA = 0.92;
const float ME_FROST_DEPTH_FADE = 0.8;
// ripples: snapped to the block textures' 1/16 grid like the waves' foam (false: smooth)
const bool ME_RIPPLE_SNAP = true;
// world coordinates are wrapped to this many blocks before sampling, so they stay exact far from the origin; every
// octave and the fall streaks repeat a whole number of times in it
const int ME_RIPPLE_WRAP = 60;
// flow-map cycles a day (one every 10 ticks), and the blocks the pattern travels a cycle at flow speed 1
const float ME_RIPPLE_CYCLES = 2400.0;
const float ME_RIPPLE_STEP = 0.75;
// still water's drift with the wind, as a flow speed per unit of wind
const float ME_RIPPLE_WIND = 0.15;
// the steepest a ripple may tilt the surface (well short of the horizontal)
const float ME_RIPPLE_MAX_SLOPE = 0.6;
// ripples fade out between these distances, and towards a grazing view
const float ME_RIPPLE_NEAR = 24.0;
const float ME_RIPPLE_FAR = 112.0;
// blocks over which High's finest ripple octave fades out: past them it is too small to show and isn't drawn
const float ME_FINE_RIPPLE_NEAR = 40.0;
const float ME_FINE_RIPPLE_FAR = 56.0;
// ripple strength per kind of water
const float ME_AMP_STILL = 0.10;
const float ME_AMP_CALM = 0.12;
const float ME_AMP_RIVER = 0.25;
const float ME_AMP_RAPIDS = 0.45;
const float ME_AMP_SEA = 0.30;
// rain roughens still water by up to this much again (twice: three times as rough in a downpour)
const float ME_RAIN_ROUGHEN = 2.0;
// a calm reach drifts slower than its flow
const float ME_CALM_DRIFT = 0.6;
// a river's ripples run this much longer along its flow than across it: its current lines
const float ME_CURRENT_STRETCH = 1.6;
// the sea's ripples at this scale (larger)
const float ME_SEA_SCALE = 0.5;
// extra ripple in the swash zone, inside the waves' last 9 blocks
const float ME_SHORE_BOOST = 0.4;
// a full frost rim calms ripples and slows their drift by these shares
const float ME_FROST_CALM = 0.7;
const float ME_FROST_SLOW = 0.5;
// whitewater on rapids starts at this height of the second field, lower the faster the water
const float ME_WHITE_START = 0.72;
const float ME_WHITE_FAST = 0.55;
const float ME_WHITE_RAMP = 1.5;
// fall streaks: the tile's width in blocks, stretched this much down the fall, and passes a day
const float ME_FALL_TILE = 4.0;
const float ME_FALL_STRETCH = 5.0;
const float ME_FALL_CYCLES = 1200.0;
// the fine threads: three times as many across, half again as long, and faster (whole cycles a day, as above)
const vec2 ME_FALL_FINE = vec2(3.0, 1.5);
const float ME_FALL_FINE_CYCLES = 1920.0;
// how far down a fall its streaks are taken to be when it isn't one of the listed falls (0 the lip, 1 the foot)
const float ME_FALL_UNLISTED = 0.35;
// a listed fall's pool sits this far above the lowest falling block's floor (WaterAmbience.FOOT_Y)
const float ME_FOOT_Y = 0.4;
// the churn at a fall's foot boils outward this many times a day (a whole number, so the day's wrap is seamless)
const float ME_FOOT_CYCLES = 1500.0;

// highlight: how rough each kind of water is, and the glassy roughness a full frost rim tends to
const float ME_ROUGH_STILL = 0.06;
const float ME_ROUGH_CALM = 0.08;
const float ME_ROUGH_RIVER = 0.16;
const float ME_ROUGH_RAPIDS = 0.32;
const float ME_ROUGH_SEA = 0.14;
const float ME_ROUGH_FROST = 0.05;
// ripple slope too far or too fine to draw turns into roughness at this share; a ripple's span in blocks, below which
// a pixel's footprint loses it; the far view's water, drawn flat, takes this roughness
const float ME_LOST_SLOPE = 1.0;
const float ME_RIPPLE_SPAN = 1.0;
const float ME_FAR_ROUGHNESS = 0.2;
// the sky light (0..1) a surface needs before it glints at all, and where it glints fully: roofed or cave water never
// does; the lowest sun the shadow lookup leans along, so a sun at the horizon never throws it off the screen
const float ME_GLINT_SKY_FROM = 0.8;
const float ME_SHADE_MIN_SUN = 0.15;
// how far down the water the middle of the three shadow samples is taken
const float ME_SHADE_PART = 0.35;
// the brightest a highlight may be at full sun, so it never blows out to a white blot
const float ME_HIGHLIGHT_MAX = 4.0;
// a glint fainter than this (under half of one 8-bit step) is left out, shadow lookups and all
const float ME_GLINT_UNSEEN = 0.5 / 255.0;

// seen from below: water's refractive index against air, and how see-through the surface stays inside Snell's window
const float ME_WATER_IOR = 1.33;
const float ME_WINDOW_ALPHA = 0.35;
// the share of the ripples' tilt the window feels: near its rim the full tilt shreds it into streaks
const float ME_WINDOW_RIPPLE = 0.3;

const int ME_FALL = 0;
const int ME_STILL = 1;
const int ME_CALM = 2;
const int ME_RIVER = 3;
const int ME_RAPIDS = 4;
const int ME_SEA = 5;

bool me_water_on() {
    return MeWaterSunColor.a > 0.5;
}

// Schlick's approximation of the share of light reflected at a view angle
float me_water_fresnel(float cosTheta) {
    float m = 1.0 - clamp(cosTheta, 0.0, 1.0);
    float m2 = m * m;
    return ME_WATER_F0 + (1.0 - ME_WATER_F0) * m2 * m2 * m;
}

// the sky seen along a reflected ray: the horizon's fog colour rising into the sky overhead, with the sunrise or
// sunset glow low on the sun's side
vec3 me_water_sky(vec3 ray, vec3 horizon) {
    float up = max(ray.y, ME_WATER_MIN_RAY);
    vec3 sky = mix(horizon, MeWaterSky.rgb, sqrt(up));
    vec2 sunFlat = MeWaterSun.xz;
    float sunSide = dot(sunFlat, sunFlat) > 1e-6 ? max(dot(normalize(ray.xz + 1e-6), normalize(sunFlat)), 0.0) : 0.0;
    float low = 1.0 - up;
    return sky + MeWaterGlow.rgb * sunSide * sunSide * sunSide * low * low * low;
}

// the sea flag and frost level packed in the payload's w (1 + sea + 2 frost), rounded: far off, interpolation can
// leave w a hair under its whole value, which a plain floor would read as the next code down
int me_water_code(vec4 water) {
    return int(round(water.w - 1.0));
}

// the frost level (0..3)
float me_water_frost(vec4 water) {
    return float(me_water_code(water) >> 1);
}

// Depth tint on the base colour; a fall's side face is aerated and gets none, and a frost rim keeps its pale tint
vec4 me_water_depth(vec4 color, vec4 water, vec3 normal) {
    if (abs(normal.y) < 0.5) return color;
    float k = 1.0 - exp(-water.y / ME_DEPTH_SCALE);
    float keep = 1.0 - ME_FROST_DEPTH_FADE * me_water_frost(water) / 3.0;
    color.rgb *= mix(vec3(1.0), mix(vec3(ME_SHALLOW_LIFT), ME_DEEP_TINT, k), keep);
    color.a = min(color.a * mix(1.0, mix(ME_SHALLOW_ALPHA, ME_DEEP_ALPHA, k), keep), ME_MAX_ALPHA);
    return color;
}

// what kind of water this is: a fall on a side face, the sea, or still to rapids by its speed (as RiverIce splits it)
int me_water_state(vec4 water, vec3 normal) {
    if (abs(normal.y) < 0.5) return ME_FALL;
    if ((me_water_code(water) & 1) == 1) return ME_SEA;
    float speed = length(water.xz);
    if (speed <= 0.0) return ME_STILL;
    if (speed >= MeWaterSky.a) return ME_RAPIDS;
    if (speed <= MeWaterGlow.a) return ME_CALM;
    return ME_RIVER;
}

// how much this water mirrors
float me_water_mirror(vec4 water, vec3 normal) {
    int state = me_water_state(water, normal);
    if (state == ME_FALL) return ME_MIRROR_FALL;
    if (state == ME_STILL || state == ME_SEA) return ME_MIRROR_STILL;
    if (state == ME_RAPIDS) return ME_MIRROR_RAPIDS;
    if (state == ME_CALM) return ME_MIRROR_CALM;
    return ME_MIRROR_RIVER;
}

// One ripple octave. m: a whole-number rotation over a whole number of blocks, so the octave repeats in the wrap.
// Two copies carried along drift half a cycle apart, each faded out as it jumps back, so the pattern never stretches.
// Returns the world slope (xy), the height (z) and the second height (w)
vec4 me_ripple_octave(mat2 m, vec2 p, vec2 gx, vec2 gy, vec2 drift, float t) {
    float p0 = fract(t), p1 = fract(t + 0.5);
    vec2 uv = m * p, dx = m * gx, dy = m * gy, d = m * drift;
    vec4 a = textureGrad(MeWaterRipples, uv - d * p0, dx, dy);
    vec4 b = textureGrad(MeWaterRipples, uv - d * p1 + 0.5, dx, dy);
    vec4 s = mix(a, b, abs(2.0 * p0 - 1.0));
    vec2 slope = transpose(m) * (s.rg * 2.0 - 1.0) / length(m[0]);
    return vec4(slope, s.b, s.a);
}

// how strongly this water ripples before any fade: by its kind, rain on still water, the swash zone, a frost rim
float me_ripple_amp(int state, vec4 water, float shore) {
    float amp = state == ME_STILL ? ME_AMP_STILL * (1.0 + ME_RAIN_ROUGHEN * MeWaterWind.z)
            : state == ME_CALM ? ME_AMP_CALM : state == ME_RIVER ? ME_AMP_RIVER : state == ME_RAPIDS ? ME_AMP_RAPIDS : ME_AMP_SEA;
    return amp * (1.0 + ME_SHORE_BOOST * shore) * (1.0 - ME_FROST_CALM * me_water_frost(water) / 3.0);
}

// The rippled normal of a top face, and in w how much whitewater breaks on it. rel: camera-relative position; local:
// the wrapped world xz, gx and gy its screen derivatives; shore: 1 in the waves' swash zone
vec4 me_water_ripple(vec4 water, vec3 rel, vec2 local, vec2 gx, vec2 gy, float shore) {
    vec4 level = vec4(0.0, 1.0, 0.0, 0.0);
    int octaves = MeWaterSunColor.a > 2.5 ? 3 : MeWaterSunColor.a > 1.5 ? 2 : 0;
    float dist = length(rel);
    float distFade = 1.0 - smoothstep(ME_RIPPLE_NEAR, ME_RIPPLE_FAR, dist);
    if (octaves == 0 || distFade <= 0.0) return level;
    float grazing = smoothstep(0.03, 0.3, abs(rel.y) / max(dist, 1e-3));
    int state = me_water_state(water, vec3(0.0, 1.0, 0.0));
    float frost = me_water_frost(water) / 3.0;
    vec2 flow = water.xz;
    vec2 drift = flow;
    vec3 weight = vec3(1.0, 0.6, 0.35);
    float amp = me_ripple_amp(state, water, shore), scale = 1.0;
    if (state == ME_STILL) {
        drift = MeWaterWind.xy * ME_RIPPLE_WIND;
    } else if (state == ME_CALM) {
        drift = flow * ME_CALM_DRIFT;
    } else if (state == ME_RAPIDS) {
        weight.z = 0.7;
    } else if (state == ME_SEA) {
        scale = ME_SEA_SCALE;
        drift = flow + MeWaterWind.xy * ME_RIPPLE_WIND;
    }
    drift *= ME_RIPPLE_STEP * (1.0 - ME_FROST_SLOW * frost) * scale;
    vec2 p = (ME_RIPPLE_SNAP ? (floor(local * 16.0) + 0.5) / 16.0 : local) * scale;
    gx *= scale;
    gy *= scale;
    float t = MeWaterWind.w * ME_RIPPLE_CYCLES;
    vec4 o1 = me_ripple_octave(mat2(3.0, -4.0, 4.0, 3.0) / 30.0, p, gx, gy, drift, t);
    vec4 o2 = me_ripple_octave(mat2(5.0, 12.0, -12.0, 5.0) / 30.0, p, gx, gy, drift, t + 0.33);
    vec2 g = o1.xy * weight.x + o2.xy * weight.y;
    float fine = octaves > 2 ? 1.0 - smoothstep(ME_FINE_RIPPLE_NEAR, ME_FINE_RIPPLE_FAR, dist) : 0.0;
    if (fine > 0.0) g += me_ripple_octave(mat2(8.0, -15.0, 15.0, 8.0) / 15.0, p, gx, gy, drift, t + 0.67).xy * weight.z * fine;
    // current lines: a river's slope along its flow is damped, leaving ridges that run with the current
    float speed = length(flow);
    if ((state == ME_RIVER || state == ME_RAPIDS) && speed > 1e-4) {
        vec2 f = flow / speed;
        g -= f * dot(g, f) * (1.0 - 1.0 / ME_CURRENT_STRETCH);
    }
    g *= amp * distFade * grazing;
    float len = length(g);
    if (len > ME_RIPPLE_MAX_SLOPE) g *= ME_RIPPLE_MAX_SLOPE / len;
    float white = 0.0;
    if (state == ME_RAPIDS) {
        float start = mix(ME_WHITE_START, ME_WHITE_FAST, clamp((speed - MeWaterSky.a) / ME_WHITE_RAMP, 0.0, 1.0));
        // two octaves' second heights together, so the breaks never line up in rows
        white = clamp((0.5 * (o1.w + o2.w) - start) / 0.15, 0.0, 1.0) * distFade;
    }
    return vec4(normalize(vec3(-g.x, 1.0, -g.y)), white);
}

// Our own GGX highlight: the microfacet spread D for roughness a, Schlick's Fresnel at the half vector and a
// height-correlated visibility term; n, v and l unit vectors (normal, to the eye, to the light)
float me_water_ggx(vec3 n, vec3 v, vec3 l, float a) {
    float nl = dot(n, l);
    if (nl <= 0.0) return 0.0;
    float nv = max(dot(n, v), 1e-3);
    vec3 h = normalize(v + l);
    float nh = max(dot(n, h), 0.0);
    float a2 = a * a;
    float d = nh * nh * (a2 - 1.0) + 1.0;
    float spread = a2 / (3.14159265 * d * d);
    float vis = 0.5 / (nl * sqrt(nv * nv * (1.0 - a2) + a2) + nv * sqrt(nl * nl * (1.0 - a2) + a2));
    return spread * vis * me_water_fresnel(max(dot(v, h), 0.0)) * nl;
}

// how rough this water looks to the highlight: its own roughness, glassier towards a frost rim, plus the ripple slope
// lost to distance or to a pixel's footprint, so far ripples still spread the glint instead of leaving it pin-sharp
float me_water_roughness(vec4 water, int state, float shore, float dist, float footprint) {
    float a = state == ME_STILL ? ME_ROUGH_STILL : state == ME_CALM ? ME_ROUGH_CALM : state == ME_RIVER ? ME_ROUGH_RIVER
            : state == ME_RAPIDS ? ME_ROUGH_RAPIDS : ME_ROUGH_SEA;
    a = mix(a, ME_ROUGH_FROST, me_water_frost(water) / 3.0);
    float lost = max(smoothstep(ME_RIPPLE_NEAR, ME_RIPPLE_FAR, dist), clamp(footprint / ME_RIPPLE_SPAN, 0.0, 1.0));
    float slope = me_ripple_amp(state, water, shore) * ME_LOST_SLOPE;
    return sqrt(a * a + slope * slope * lost);
}

// light added to a translucent surface: brighter, and that much more opaque so the blend keeps it
vec4 me_water_add_light(vec4 color, vec3 light) {
    color.rgb += light;
    color.a = mix(color.a, 1.0, clamp(max(light.r, max(light.g, light.b)), 0.0, 1.0));
    return color;
}

float me_water_term(vec2 uv) {
    ivec2 size = textureSize(MeWaterShadeTerms, 0);
    return texelFetch(MeWaterShadeTerms, clamp(ivec2(uv * vec2(size)), ivec2(0), size - 1), 0).r;
}

// the terms where a point down the sun's ray from the surface shows on screen, or 1 off the screen
float me_water_term_along(vec3 rel, float down, mat4 viewProj) {
    vec4 clip = viewProj * vec4(rel - MeWaterSun.xyz * (down / max(MeWaterSun.y, ME_SHADE_MIN_SUN)), 1.0);
    vec2 uv = clip.xy / max(clip.w, 1e-4) * 0.5 + 0.5;
    if (clip.w <= 0.0 || any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return 1.0;
    return me_water_term(uv);
}

// The sun's shadow on this point of the surface, from the shadow pass's terms for the opaque scene, which only know
// the bed. Bed points down the sun's ray from here share the surface's shadow on a level bed, and so does the one seen
// through the water at this pixel when the water is shallow; a sloping bed or deep water can show any one of them lit
// from beyond a shadow's edge, so the darkest of three wins: a glint never shows in shade, at the cost of a shadow edge
// reaching a few blocks further over deep water. 1 lit, 0 shaded; 1 while the shadow pass is off.
// viewProj: the camera's projection and view, taking camera-relative positions to clip space
float me_water_shade(vec3 rel, vec4 water, mat4 viewProj, vec2 screenUv) {
    if (MeWaterShade.x < 0.5) return 1.0;
    float here = me_water_term(screenUv);
    return min(here, min(me_water_term_along(rel, water.y * ME_SHADE_PART, viewProj), me_water_term_along(rel, water.y, viewProj)));
}

// How much a passing cloud dims the sun over this point: 1 until clouds cast shadows on the ground, when this reads
// their shadow map's sun term at the same point
float me_water_cloud_shade(vec3 rel) {
    return 1.0;
}

// The sun's (or moon's) glint on a top face; none on falls, under foam or with the Water setting on Low. The open sky,
// the bed's shadow and passing clouds dim it; the shadow lookups run only where a glint would show at all.
// sky: sky light 0..1; footprint: a pixel's size on the surface in blocks; viewProj and screenUv as for me_water_shade
vec4 me_water_highlight(vec4 color, vec3 rel, vec3 normal, vec4 water, float sky, float foam, float shore, float footprint,
        mat4 viewProj, vec2 screenUv) {
    if (MeWaterSunColor.a < 1.5 || MeWaterSun.w <= 0.0 || foam >= 1.0) return color;
    float open = smoothstep(ME_GLINT_SKY_FROM, 1.0, sky);
    if (open <= 0.0) return color;
    int state = me_water_state(water, normal);
    if (state == ME_FALL) return color;
    float a = me_water_roughness(water, state, shore, length(rel), footprint);
    // capped before the light's strength, so rain, a waning moon or a shadow's edge dim the core too
    float glint = min(me_water_ggx(normal, normalize(-rel), MeWaterSun.xyz, a), ME_HIGHLIGHT_MAX) * MeWaterSun.w * open * (1.0 - foam);
    if (glint * max(MeWaterSunColor.r, max(MeWaterSunColor.g, MeWaterSunColor.b)) < ME_GLINT_UNSEEN) return color;
    glint *= me_water_shade(rel, water, viewProj, screenUv) * me_water_cloud_shade(rel);
    return me_water_add_light(color, glint * MeWaterSunColor.rgb);
}

// The whitewater churned up on the pool at a fall's foot (0..1): strongest where the fall lands, boiling outward in
// rings that the ripple tile's heights break up so they never close into circles. pos: the position from the
// camera's block
float me_water_foot(vec3 pos) {
    int count = int(MeWaterShade.y + 0.5);
    float white = 0.0;
    float boil = MeWaterWind.w * ME_FOOT_CYCLES;
    for (int i = 0; i < 8; i++) {
        if (i >= count) break;
        vec4 f = MeWaterFalls[i];
        if (abs(pos.y - f.y) > 1.5) continue;
        // the whitewater reaches further from a higher fall (2 to 5 blocks)
        float d = length(pos.xz - f.xz) / clamp(1.5 + 0.5 * sqrt(f.w - 1.0), 2.0, 5.0);
        if (d >= 1.0) continue;
        float rings = 0.5 + 0.5 * sin(d * 9.0 - boil * 6.2831853);
        float breakup = textureLod(MeWaterRipples, pos.xz * 0.21 + vec2(fract(boil * 0.01)), 0.0).b;
        white = max(white, (1.0 - smoothstep(0.25, 1.0, d)) * mix(0.55, 1.0, rings) * mix(0.6, 1.25, breakup));
    }
    return clamp(white, 0.0, 1.0);
}

// The listed fall (MeWaterFalls) whose column holds pos, the position from the camera's block: x how far below its
// lip, y its height, both in blocks; y is 0 when none does. Falls are listed a column apiece, so a wide fall's
// neighbouring columns are taken as part of the nearest one
vec2 me_water_fall_column(vec3 pos) {
    int count = int(MeWaterShade.y + 0.5);
    for (int i = 0; i < 8; i++) {
        if (i >= count) break;
        vec4 f = MeWaterFalls[i];
        vec2 off = abs(pos.xz - f.xz);
        if (max(off.x, off.y) > 1.75) continue;
        float depth = f.y - ME_FOOT_Y + f.w - pos.y;
        if (depth < -0.1 || depth > f.w + 0.1) continue;
        return vec2(depth, f.w);
    }
    return vec2(0.0);
}

// A fall's side face: x the share of white pouring down it at this point (0..1), y how much of the falling water's
// darker, denser body to show. Coarse streaks and fine threads scroll down at their own speeds; on a listed fall a
// white band marks the lip and the streaks spread towards the foot. local: the wrapped world position, gx and gy its
// screen derivatives; pos: the position from the camera's block
vec2 me_water_fall(vec3 local, vec3 normal, vec3 gx, vec3 gy, float dist, vec3 pos) {
    if (MeWaterSunColor.a < 1.5) return vec2(0.0);
    float distFade = 1.0 - smoothstep(ME_RIPPLE_NEAR, ME_RIPPLE_FAR, dist);
    if (distFade <= 0.0) return vec2(0.0);
    bool acrossZ = abs(normal.x) > abs(normal.z);
    vec2 p = vec2(acrossZ ? local.z : local.x, local.y);
    vec2 dx = vec2(acrossZ ? gx.z : gx.x, gx.y), dy = vec2(acrossZ ? gy.z : gy.x, gy.y);
    if (ME_RIPPLE_SNAP) p = (floor(p * 16.0) + 0.5) / 16.0;
    vec2 scale = vec2(1.0 / ME_FALL_TILE, 1.0 / (ME_FALL_TILE * ME_FALL_STRETCH));
    vec2 fineScale = scale * vec2(ME_FALL_FINE.x, 1.0 / ME_FALL_FINE.y);
    float coarse = textureGrad(MeWaterRipples, p * scale + vec2(0.0, fract(MeWaterWind.w * ME_FALL_CYCLES)),
            dx * scale, dy * scale).a;
    float fine = textureGrad(MeWaterRipples, p * fineScale + vec2(0.37, fract(MeWaterWind.w * ME_FALL_FINE_CYCLES)),
            dx * fineScale, dy * fineScale).a;
    // threads where the fine height crosses its middle
    float thread = smoothstep(0.80, 0.94, 1.0 - abs(fine - 0.5) * 2.0);
    vec2 column = me_water_fall_column(pos);
    bool listed = column.y > 0.0;
    float down = listed ? clamp(column.x / max(column.y, 1.0), 0.0, 1.0) : ME_FALL_UNLISTED;
    float lo = 0.68 - 0.16 * down;
    float streak = max(smoothstep(lo, lo + 0.18, coarse), (0.55 + 0.35 * down) * thread);
    float lip = listed ? (1.0 - smoothstep(0.0, 0.45, column.x)) * (0.75 + 0.35 * fine) : 0.0;
    return vec2(clamp(max(streak, lip), 0.0, 1.0) * distFade, distFade);
}

// Lays the sky's reflection over a water fragment. rel: camera-relative position; normal: the face's normal, towards
// the camera; sky: sky light 0..1 (no sky to mirror in a cave); foam: shore foam over it (foam is not a mirror)
// A top face seen from below: inside Snell's window (about 48.6 degrees round straight up, wobbling with the ripples)
// the world above shows through, fading at the window's rim into total internal reflection, where the surface turns
// into a mirror of the water itself (horizon: the fog colour, which under water is the water's own)
// normal: the rippled normal, pointing up
vec4 me_water_from_below(vec4 color, vec3 rel, vec3 normal, float foam, vec3 horizon) {
    normal = normalize(mix(vec3(0.0, 1.0, 0.0), normal, ME_WINDOW_RIPPLE));
    float cosI = clamp(dot(normal, normalize(rel)), 0.0, 1.0);
    float sinT = ME_WATER_IOR * sqrt(1.0 - cosI * cosI);
    float reflected = sinT >= 1.0 ? 1.0 : me_water_fresnel(sqrt(1.0 - sinT * sinT));
    reflected *= 1.0 - foam;
    color.rgb = mix(color.rgb, horizon, reflected);
    color.a = mix(min(color.a, ME_WINDOW_ALPHA), 1.0, max(reflected, foam));
    return color;
}

// Low draws its top faces flat, so their sky reflection is worked out once per corner (me_water_corner_mirror) and
// carried across the face; the ripples on Medium and High need it per pixel
bool me_water_mirror_by_corner() {
    return MeWaterSunColor.a < 1.5;
}

// A flat top face's sky reflection at one corner, for Low: rgb the sky it mirrors, a how much it mirrors before foam.
// Zero for anything that isn't water, and on Medium and High. rel: camera-relative position; sky: sky light 0..1
vec4 me_water_corner_mirror(vec3 rel, vec4 water, float sky, vec3 horizon) {
    if (water.w < 0.5 || !me_water_on() || !me_water_mirror_by_corner()) return vec4(0.0);
    vec3 up = vec3(0.0, 1.0, 0.0);
    vec3 view = normalize(-rel);
    if (view.y <= 0.0) return vec4(0.0);
    float mirror = me_water_fresnel(view.y) * me_water_mirror(water, up) * sky;
    return vec4(me_water_sky(reflect(-view, up), horizon), mirror);
}

// Lays a corner-worked reflection (me_water_corner_mirror) over a top face's fragment; foam masks it as per pixel
vec4 me_water_surface_by_corner(vec4 color, vec4 corner, float foam) {
    float mirror = corner.a * (1.0 - foam);
    color.rgb = mix(color.rgb, corner.rgb, mirror);
    color.a = mix(color.a, 1.0, mirror);
    return color;
}

vec4 me_water_surface(vec4 color, vec3 rel, vec3 normal, vec4 water, float sky, float foam, vec3 horizon) {
    vec3 view = normalize(-rel);
    float cosTheta = dot(normal, view);
    if (cosTheta <= 0.0) return color;
    vec3 ray = reflect(-view, normal);
    float mirror = me_water_fresnel(cosTheta) * me_water_mirror(water, normal) * sky * (1.0 - foam);
    color.rgb = mix(color.rgb, me_water_sky(ray, horizon), mirror);
    color.a = mix(color.a, 1.0, mirror);
    return color;
}
