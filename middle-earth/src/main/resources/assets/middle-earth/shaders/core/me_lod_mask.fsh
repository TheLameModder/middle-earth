#version 330

// The far view's depth mask: wherever the near world's opaque terrain already covers the pixel, the far land's own
// depth is set to the nearest value, so no far-view fragment there passes its depth test. Open pixels are left at the
// cleared 1.0 and draw exactly as before. Colour writes are off.
uniform sampler2D DepthSampler;

out vec4 fragColor;

void main() {
    if (texelFetch(DepthSampler, ivec2(gl_FragCoord.xy), 0).r >= 1.0) discard;
    gl_FragDepth = 0.0;
    fragColor = vec4(0.0);
}
