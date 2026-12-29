package net.sevenstars.middleearth.client.settings;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.sevenstars.middleearth.perf.memory.MemoryGovernor;
import net.sevenstars.middleearth.perf.memory.PlayIdle;

/**
 * Tells the memory governor, every frame, whether someone is playing ({@link PlayIdle} has the rule), and tells it at
 * once on the frame play resumes. Render thread only; allocation-free.
 */
@Environment(EnvType.CLIENT)
final class PlayActivity {
    private static long unfocusedSince;
    private static boolean wasPlaying;

    private PlayActivity() {
    }

    static void update(MinecraftClient client, long now) {
        boolean focused = client.isWindowFocused();
        if (focused) unfocusedSince = 0;
        else if (unfocusedSince == 0) unfocusedSince = now;
        Screen screen = client.currentScreen;
        PlayIdle.Screen kind = screen == null ? PlayIdle.Screen.NONE
                : screen instanceof ChatScreen ? PlayIdle.Screen.CHAT : PlayIdle.Screen.OTHER;
        int players = client.getServer() != null ? MemoryGovernor.playersOnline() : 0;
        boolean playing = PlayIdle.clientPlaying(client.world != null, client.isPaused(), kind, focused,
                focused ? 0 : now - unfocusedSince, players);
        if (playing && !wasPlaying) MemoryGovernor.resumePlay(now);
        else if (playing) MemoryGovernor.reportActivePlay(now);
        wasPlaying = playing;
    }
}
