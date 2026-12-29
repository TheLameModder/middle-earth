package net.sevenstars.middleearth.test;

import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.config.GameplayConfigME;
import net.sevenstars.middleearth.config.GameplayConfigSync;
import net.sevenstars.middleearth.config.SyncedInts;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The gameplay config that players receive: every value survives the packet by key, a client takes only the keys it
 * knows and keeps its own values for the rest, and the key table refuses a key added twice.
 */
public class GameplayConfigSyncTests {
    @GameTest
    public void everyValueSurvivesThePacket(TestContext context) {
        Map<String, Integer> before = GameplayConfigME.SYNCED.snapshot();
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), context.getWorld().getRegistryManager());
        try {
            GameplayConfigSync.Payload.CODEC.encode(buf, new GameplayConfigSync.Payload(before));
            Map<String, Integer> received = GameplayConfigSync.Payload.CODEC.decode(buf).values();
            context.assertTrue(received.equals(before), "the packet changed the values: sent " + before + ", got " + received);
            Map<String, Integer> shifted = new LinkedHashMap<>();
            // 0 and 1 swap so flags change too; any other value goes up by one
            before.forEach((key, value) -> shifted.put(key, value == 0 ? 1 : value == 1 ? 0 : value + 1));
            context.assertTrue(GameplayConfigME.SYNCED.apply(shifted) == before.size(), "not every key was taken");
            context.assertTrue(GameplayConfigME.SYNCED.snapshot().equals(shifted), "the values taken are not the ones sent");
        } finally {
            GameplayConfigME.SYNCED.apply(before);
            buf.release();
        }
        context.complete();
    }

    @GameTest
    public void unknownKeysAreIgnoredAndMissingOnesKept(TestContext context) {
        Map<String, Integer> before = GameplayConfigME.SYNCED.snapshot();
        try {
            Map<String, Integer> partial = new LinkedHashMap<>();
            partial.put("brewFineDays", before.get("brewFineDays") + 5);
            partial.put("aValueFromANewerServer", 99);
            context.assertTrue(GameplayConfigME.SYNCED.apply(partial) == 1, "an unknown key was taken");
            Map<String, Integer> after = GameplayConfigME.SYNCED.snapshot();
            context.assertTrue(after.get("brewFineDays") == before.get("brewFineDays") + 5, "the known key was not taken");
            before.forEach((key, value) -> {
                if (!key.equals("brewFineDays")) context.assertTrue(after.get(key).equals(value), key + " changed though it wasn't sent");
            });
        } finally {
            GameplayConfigME.SYNCED.apply(before);
        }
        context.complete();
    }

    @GameTest
    public void aKeyAddedTwiceIsRefused(TestContext context) {
        int[] value = {0};
        SyncedInts table = new SyncedInts().add("same", () -> value[0], v -> value[0] = v);
        boolean refused = false;
        try {
            table.add("same", () -> value[0], v -> value[0] = v);
        } catch (IllegalArgumentException expected) {
            refused = true;
        }
        context.assertTrue(refused, "a key added twice was accepted");
        context.complete();
    }
}
