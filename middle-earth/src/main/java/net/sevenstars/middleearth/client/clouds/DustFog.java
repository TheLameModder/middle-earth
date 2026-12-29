package net.sevenstars.middleearth.client.clouds;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.sevenstars.middleearth.common.weather.DustStorms;
import net.sevenstars.middleearth.common.weather.WeatherFog;

/**
 * How thick the dust is where the player stands, eased so walking into a wall doesn't snap the fog shut, plus its
 * gusts. Read at the same column the server tests for the storm's slow and shove, from the same inputs: the storm walls
 * are a function of the cell, the time slot and the synced weather settings, climate table and wind, with /weather
 * storms from the server's payload.
 */
@Environment(EnvType.CLIENT)
public final class DustFog {
    // per tick: about a second to settle
    private static final float EASE = 0.05f;
    private static float sand, haboob, gust;

    private DustFog() {
    }

    public static float sandstorm() {
        return sand;
    }

    public static float haboob() {
        return haboob;
    }

    /** 0..1 the gusts, a slow swell with faster puffs on top */
    public static float gust() {
        return gust;
    }

    public static void tick(ClientWorld world) {
        PlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            clear();
            return;
        }
        long t = world.getTime();
        float[] dust = DustStorms.sample(player.getX(), player.getZ(), t);
        sand += (dust[0] - sand) * EASE;
        haboob += (dust[1] - haboob) * EASE;
        double s = t / 20.0;
        gust = (float) Math.min(1, Math.max(0, 0.5 + 0.3 * Math.sin(s * 0.37 + 0.6) + 0.2 * Math.sin(s * 1.31 + 2.4) + 0.1 * Math.sin(s * 3.1)));
    }

    public static void clear() {
        sand = haboob = 0;
    }
}
