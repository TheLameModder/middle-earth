package net.sevenstars.middleearth.client.clouds;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.world.ClientWorld;
import net.sevenstars.middleearth.client.settings.PassTimer;

/**
 * Our clouds and lightning while a shader pack is in use. A pack never reaches vanilla's clouds call, where we draw
 * them otherwise, and its final passes paint over anything drawn inside the world render, so they are drawn once the
 * world render has returned, over the pack's image and against the game's own depth. With the sky-with-shaders
 * setting off only the weather is stepped (the wind and the lightning), with no cloud drawn.
 */
@Environment(EnvType.CLIENT)
public final class PackClouds {
    private PackClouds() {
    }

    /** Called once the world render has returned, before the hand and the HUD. */
    public static void afterWorld(float tickProgress) {
        // the clouds call drew them this frame (no pack, or a pack that keeps it): never twice
        if (MeCloudRenderer.takeHookDrawn() || !IrisWeather.pack()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (!MeCloudRenderer.drawsIn(world)) return;
        PassTimer.begin("me clouds");
        try {
            MeCloudRenderer.renderLate(CloudRenderMode.FANCY, client.gameRenderer.getCamera().getCameraPos(), world.getTime(), tickProgress);
        } finally {
            PassTimer.end("me clouds");
        }
    }
}