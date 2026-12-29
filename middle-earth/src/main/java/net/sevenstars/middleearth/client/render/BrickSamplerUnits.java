package net.sevenstars.middleearth.client.render;

import org.lwjgl.opengl.GL33C;

/**
 * Points a freshly linked program's light brick samplers at their own texture units. Left on unit 0 beside Sampler0,
 * a 3D and an integer sampler would fail every draw the program makes. Runs once per link, on the render thread.
 */
public final class BrickSamplerUnits {
    private BrickSamplerUnits() {}

    public static void bind(int program) {
        if (program <= 0) return;
        int bricks = GL33C.glGetUniformLocation(program, "MeLightBricks");
        int rows = GL33C.glGetUniformLocation(program, "MeLightRows");
        if (bricks < 0 && rows < 0) return;
        int previous = GL33C.glGetInteger(GL33C.GL_CURRENT_PROGRAM);
        GL33C.glUseProgram(program);
        if (bricks >= 0) GL33C.glUniform1i(bricks, RegionLightTable.UNIT_BRICKS);
        if (rows >= 0) GL33C.glUniform1i(rows, RegionLightTable.UNIT_ROWS);
        // a program deleted while bound lives only until unbound, as it just was during a resource reload
        GL33C.glUseProgram(GL33C.glIsProgram(previous) ? previous : 0);
    }
}
