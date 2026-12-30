package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.resources.StateSaverAndLoader;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerData;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;

import java.util.UUID;

/**
 * Player records survive a save and load with every field, including the origin under its older key and the
 * Delver's-fear counter, and a read-only lookup neither creates a record nor marks the saved file changed. A new player
 * is given the starter book on their first join, before they have a record, and never a second one.
 */
public class PlayerDataTests {
    private static final Identifier FACTION = MiddleEarth.id("gondor");
    private static final Identifier SPAWN = MiddleEarth.id("minas_tirith");
    private static final Identifier RACE = MiddleEarth.id("human");
    private static final Identifier DIMENSION = Identifier.ofVanilla("overworld");
    private static final BlockPos ORIGIN = new BlockPos(12, 70, -340);
    private static final int FEAR = 7;

    private static PlayerData full() {
        PlayerData data = new PlayerData();
        data.assignNewFactionInformation(FACTION, SPAWN);
        data.assignNewRace(RACE);
        data.assignNewOrigin(DIMENSION, ORIGIN);
        for (int i = 0; i < FEAR; i++) data.addToDelversFearCountInSeconds();
        return data;
    }

    private static void assertFull(TestContext context, PlayerData data, String when) {
        context.assertEquals(FACTION, data.getFaction(), "faction " + when);
        context.assertEquals(SPAWN, data.getSpawn(), "spawn " + when);
        context.assertEquals(RACE, data.getRace(), "race " + when);
        context.assertEquals(DIMENSION, data.getDimensionOrigin(), "origin dimension " + when);
        context.assertEquals(ORIGIN, data.getOriginPos(), "origin " + when);
        context.assertEquals(FEAR, data.getDelversFearCountInSeconds(), "Delver's fear " + when);
    }

    @GameTest
    public void aSaveAndLoadKeepsEveryField(TestContext context) {
        NbtCompound saved = full().toNbt();
        context.assertTrue(saved.contains("origin_pos") && !saved.contains("posOrigin"), "origin saved under the wrong key: " + saved);
        assertFull(context, PlayerData.fromNbt(saved), "after a load");

        // Through the whole saved state: the list of records, written and read back
        NbtList list = new NbtList();
        NbtCompound entry = new NbtCompound();
        entry.putString("uuid", UUID.randomUUID().toString());
        entry.put("data", saved);
        list.add(entry);
        NbtCompound state = new NbtCompound();
        state.put("list", list);
        NbtElement written = StateSaverAndLoader.CODEC.encodeStart(NbtOps.INSTANCE, new StateSaverAndLoader(state)).getOrThrow();
        NbtCompound reread = ((NbtCompound) written).getCompoundOrEmpty("player_datas").getListOrEmpty("list").getCompoundOrEmpty(0);
        assertFull(context, PlayerData.fromNbt(reread.getCompoundOrEmpty("data")), "after the saved state's round trip");
        context.complete();
    }

    @GameTest
    public void anOlderSaveStillLoads(TestContext context) {
        NbtCompound older = full().toNbt();
        older.remove("origin_pos");
        older.putIntArray("posOrigin", new int[]{ORIGIN.getX(), ORIGIN.getY(), ORIGIN.getZ()});
        assertFull(context, PlayerData.fromNbt(older), "from the older origin key");
        context.assertEquals(0, PlayerData.fromNbt(new NbtCompound()).getDelversFearCountInSeconds(), "fear counter default");
        context.complete();
    }

    @GameTest
    public void aReadOnlyLookupCreatesNothing(TestContext context) {
        UUID id = UUID.randomUUID();
        ServerPlayerEntity player = FakePlayer.get(context.getWorld(), new GameProfile(id, "data_" + id.toString().substring(0, 8)));
        StateSaverAndLoader state = StateSaverAndLoader.getServerState(context.getWorld().getServer());
        state.setDirty(false);

        context.assertFalse(PlayerDataService.playerPassedOnboarding(player), "a new player has onboarded");
        context.assertTrue(PlayerDataService.getPlayerRace(player, player.getEntityWorld()) == null, "a new player has a race");
        context.assertTrue(PlayerDataService.getPlayerFaction(player, player.getEntityWorld()) == null, "a new player has a faction");
        context.assertTrue(PlayerDataService.getOriginAggregate(player, player.getEntityWorld()) == null, "a new player has an origin");
        context.assertTrue(StateSaverAndLoader.findPlayerState(player) == null, "a lookup created a record");
        context.assertFalse(state.isDirty(), "a lookup marked the player file changed");

        PlayerDataService.setRace(player, player.getEntityWorld(), MiddleEarth.id("human"));
        context.assertTrue(state.isDirty(), "a change did not mark the player file changed");
        context.complete();
    }

    @GameTest
    public void aNewPlayerIsGivenOneStarterBook(TestContext context) {
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        try {
            context.assertTrue(StateSaverAndLoader.findPlayerState(player) == null, "a new player already has a record");
            context.assertEquals(1, player.getInventory().count(ResourceItemsME.PLAYER_BOOK), "books after the first join");

            ServerPlayConnectionEvents.JOIN.invoker().onPlayReady(player.networkHandler, ServerPlayNetworking.getSender(player),
                context.getWorld().getServer());
            context.assertEquals(1, player.getInventory().count(ResourceItemsME.PLAYER_BOOK), "books after a second join");
        } finally {
            MockPlayers.logOut(context, player);
        }
        context.complete();
    }
}
