package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.entity.EntitiesME;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.npcs.relations.NpcRelations;
import net.sevenstars.middleearth.features.npcs.relations.Relation;
import net.sevenstars.middleearth.features.world.standing.Standing;
import net.sevenstars.middleearth.features.world.standing.StandingRules;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.middleearth.resources.datas.factions.Faction;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Standing in the running game: every faction pair finds its row from the diplomacy lists, NPCs treat a player by
 * their standing and notice when it changes, players with no faction and creative players behave as before, and
 * prices follow standing.
 */
public class StandingTests {
    private static final Identifier GONDOR = MiddleEarth.id("gondor");
    private static final Identifier ROHAN = MiddleEarth.id("rohan");
    private static final Identifier MORDOR = MiddleEarth.id("mordor");
    private static final Identifier WOODLAND_REALM = MiddleEarth.id("woodland_realm");
    private static final List<String> REALM_FRIENDS = List.of("lothlorien", "gondor", "rohan", "shire", "longbeards", "longbeards.erebor", "dale");
    private static final double PRICE_TOLERANCE = 1e-6;

    // Every faction pair finds its row in a diplomacy list; a fallback that makes two factions enemies would be new
    // behaviour, so none may happen
    @GameTest
    public void noFactionPairBecomesEnemiesByTheFallback(TestContext context) {
        ServerWorld world = context.getWorld();
        List<String> hostileFallbacks = new ArrayList<>();
        int fallbacks = 0;
        var factions = world.getRegistryManager().getOrThrow(DynamicRegistriesME.FACTION);
        for (Faction npcFaction : factions) {
            for (Faction playerFaction : factions) {
                if (!playerFaction.isJoinable())
                    continue;
                Standing.Resolution resolution = Standing.resolve(world, npcFaction, playerFaction.getId(), null);
                if (resolution.step() != 4)
                    continue;
                fallbacks++;
                if (resolution.kind() != StandingRules.Kind.NEUTRAL)
                    hostileFallbacks.add(npcFaction.getId() + " -> " + playerFaction.getId());
            }
        }
        context.assertTrue(hostileFallbacks.isEmpty(), "pairs made enemies by the fallback: " + hostileFallbacks);
        context.assertTrue(fallbacks == 0, fallbacks + " pairs fell back to the default instead of a diplomacy list");
        context.complete();
    }

    @GameTest
    public void theWoodlandRealmAndItsFriendsAreFriendlyBothWays(TestContext context) {
        ServerWorld world = context.getWorld();
        Faction realm = faction(world, WOODLAND_REALM);
        List<String> notFriendly = new ArrayList<>();
        for (String path : REALM_FRIENDS) {
            Faction friend = faction(world, MiddleEarth.id(path));
            if (Standing.resolve(world, realm, friend.getId(), null).kind() != StandingRules.Kind.FRIENDLY)
                notFriendly.add("woodland_realm -> " + path);
            if (Standing.resolve(world, friend, WOODLAND_REALM, null).kind() != StandingRules.Kind.FRIENDLY)
                notFriendly.add(path + " -> woodland_realm");
        }
        context.assertTrue(notFriendly.isEmpty(), "not friendly: " + notFriendly);
        context.complete();
    }

    @GameTest
    public void freshPlayersMeetTheStartingTable(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = player(context, GONDOR);
        context.assertEquals(StandingRules.Kind.OWN, Standing.kind(world, faction(world, GONDOR), player), "own faction");
        context.assertEquals(StandingRules.Kind.FRIENDLY, Standing.kind(world, faction(world, ROHAN), player), "Rohan toward Gondor");
        StandingRules.Kind mordor = Standing.kind(world, faction(world, MORDOR), player);
        context.assertTrue(mordor == StandingRules.Kind.ENEMY_OPEN || mordor == StandingRules.Kind.ENEMY_CLOSED,
                "Mordor toward Gondor is " + mordor);
        context.complete();
    }

    @GameTest(maxTicks = 40)
    public void npcsFollowTheBlendedTierAndNoticeChanges(TestContext context) {
        ServerPlayerEntity player = player(context, GONDOR);
        NpcEntity soldier = npc(context, "gondor.soldier", new BlockPos(1, 2, 1));
        NpcEntity rider = npc(context, "rohan.militia", new BlockPos(3, 2, 1));
        context.runAtTick(5, () -> {
            Faction gondor = soldier.getFaction();
            context.assertTrue(gondor != null, "the soldier has no faction");
            context.assertEquals(Relation.FRIEND, NpcRelations.of(soldier, player), "a fresh member is a friend");
            context.assertEquals(Relation.FRIEND, NpcRelations.of(rider, player), "Rohan still helps a Gondor player");
            Standing.set(player, gondor, Standing.Layer.FACTION, null, -2000);
            context.assertEquals(Relation.ENEMY, NpcRelations.of(soldier, player), "a member sunk to Hated is an enemy, cache or not");
            Standing.set(player, gondor, Standing.Layer.FACTION, null, 2500);
            context.assertEquals(Relation.ALLY, NpcRelations.of(soldier, player), "Sworn is an ally");
            Standing.reset(player);
            context.assertEquals(Relation.FRIEND, NpcRelations.of(soldier, player), "a reset member is a friend again");
            PlayerDataService.setNewFactionInformation(player, player.getEntityWorld(), MORDOR);
            context.assertEquals(Relation.ENEMY, NpcRelations.of(soldier, player), "a faction change reaches a filled cache");
            soldier.discard();
            rider.discard();
            context.complete();
        });
    }

    @GameTest(maxTicks = 40)
    public void playersWithNoFactionAndCreativePlayersAreTreatedAsBefore(TestContext context) {
        ServerPlayerEntity player = player(context, null);
        NpcEntity soldier = npc(context, "gondor.soldier", new BlockPos(1, 2, 1));
        NpcEntity orc = npc(context, "mordor.warrior", new BlockPos(4, 2, 4));
        context.runAtTick(5, () -> {
            context.assertEquals(Relation.NEUTRAL, NpcRelations.of(soldier, player), "a good faction leaves a new player alone");
            context.assertEquals(Relation.ENEMY, NpcRelations.of(orc, player), "an evil faction attacks a new player");
            player.changeGameMode(GameMode.CREATIVE);
            context.assertEquals(Relation.NEUTRAL, NpcRelations.of(orc, player), "creative players are left alone");
            context.assertEquals(0, Standing.change(player, orc.getFaction(), Standing.Layer.FACTION, null, 100), "creative players earn nothing");
            soldier.discard();
            orc.discard();
            context.complete();
        });
    }

    @GameTest
    public void pricesFollowStanding(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = player(context, GONDOR);
        Faction gondor = faction(world, GONDOR);
        // A fresh member stands at +500: 250 into the slope that reaches 10% off at Sworn (+1500)
        assertNear(context, 0.98, Standing.priceFactor(world, player, gondor, null), "a fresh member pays 2% less");
        Standing.set(player, gondor, Standing.Layer.FACTION, null, 2500);
        assertNear(context, 0.9, Standing.priceFactor(world, player, gondor, null), "Sworn pays 10% less");
        Standing.set(player, gondor, Standing.Layer.FACTION, null, -750);
        assertNear(context, 1.1, Standing.priceFactor(world, player, gondor, null), "Hostile pays 10% more");
        context.complete();
    }

    private static void assertNear(TestContext context, double expected, double actual, String what) {
        context.assertTrue(Math.abs(expected - actual) < PRICE_TOLERANCE, what + ": expected " + expected + ", got " + actual);
    }

    private static ServerPlayerEntity player(TestContext context, Identifier faction) {
        UUID id = UUID.randomUUID();
        ServerPlayerEntity player = FakePlayer.get(context.getWorld(), new GameProfile(id, "standing_" + id.toString().substring(0, 6)));
        player.changeGameMode(GameMode.SURVIVAL);
        if (faction != null)
            PlayerDataService.setNewFactionInformation(player, player.getEntityWorld(), faction);
        return player;
    }

    private static Faction faction(ServerWorld world, Identifier id) {
        return world.getRegistryManager().getOrThrow(DynamicRegistriesME.FACTION).get(id);
    }

    private static NpcEntity npc(TestContext context, String id, BlockPos pos) {
        NpcEntity npc = context.spawnEntity(EntitiesME.NPC, pos);
        npc.prepareNpcIdentifier(Identifier.of("middle-earth", id));
        npc.setPersistent();
        return npc;
    }
}
