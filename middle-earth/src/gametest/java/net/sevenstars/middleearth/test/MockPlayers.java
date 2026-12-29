package net.sevenstars.middleearth.test;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;

/**
 * Logs out the connected mock players that createMockCreativeServerPlayerInWorld makes. Nothing removes them when
 * their test ends, and discard() only takes them out of the world, so without this they stay on the player list and
 * count as nearby players in later tests.
 */
final class MockPlayers {
    private MockPlayers() {}

    static void logOut(TestContext context, ServerPlayerEntity... players) {
        for (ServerPlayerEntity player : players)
            context.getWorld().getServer().getPlayerManager().remove(player);
    }
}
