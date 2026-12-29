package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import net.sevenstars.middleearth.config.ServerConfigME;
import net.sevenstars.middleearth.exceptions.FactionIdentifierException;
import net.sevenstars.middleearth.exceptions.IdenticalFactionException;
import net.sevenstars.middleearth.exceptions.NoFactionException;
import net.sevenstars.middleearth.exceptions.SpawnIdentifierException;
import net.sevenstars.middleearth.features.onboarding.OnboardingGate;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.network.packets.client2server.PacketTeleportToCurrentOverworldSpawn;
import net.sevenstars.middleearth.resources.datas.factions.Faction;
import net.sevenstars.middleearth.resources.datas.factions.FactionLookup;
import net.sevenstars.middleearth.resources.datas.factions.FactionUtil;
import net.sevenstars.middleearth.resources.datas.factions.data.SpawnData;
import net.sevenstars.middleearth.resources.datas.factions.data.SpawnDataHandler;
import net.sevenstars.middleearth.resources.datas.races.Race;
import net.sevenstars.middleearth.resources.datas.races.RaceLookup;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Onboarding and the phial teleports trust nothing the client says: a confirm needs an offer from the server and is
 * checked against the faction data, an offer is used up by one confirm, an onboarded player gets no offer without a
 * faction reset, and the return to the overworld is refused when the server disallows it or the player isn't in
 * Middle-earth. The first-join offer never runs out; offers opened by command do. Re-picking the same faction only
 * moves the spawn. The confirm is called through
 * {@link OnboardingGate#confirm}, the packet's whole check, so no test player is sent into Middle-earth.
 */
public class OnboardingGateTests {
    /** A faction a player can join, with one of its races and one of its spawns. */
    private record Pick(Faction faction, Race race, SpawnData spawn) {}

    private static ServerPlayerEntity freshPlayer(TestContext context) {
        UUID id = UUID.randomUUID();
        return FakePlayer.get(context.getWorld(), new GameProfile(id, "gate_" + id.toString().substring(0, 8)));
    }

    private static List<Pick> picks(World world) {
        return FactionLookup.getAllFactions(world).stream()
                .filter(Faction::isJoinable)
                .filter(faction -> faction.getSpawnData() != null && faction.getSpawnData().getSpawnList() != null)
                .filter(faction -> faction.getRaces(world) != null && !faction.getRaces(world).isEmpty())
                .map(faction -> new Pick(faction, faction.getRaces(world).getFirst(), faction.getSpawnData().getSpawnList().getFirst()))
                .toList();
    }

    private static OnboardingGate.Result confirm(ServerPlayerEntity player, Pick pick, Race race, SpawnData spawn) {
        return OnboardingGate.confirm(player, race.getId().toString(), pick.faction().getDisposition().name(),
                pick.faction().getId().toString(), spawn.getIdentifier().toString());
    }

    private static OnboardingGate.Result confirm(ServerPlayerEntity player, Pick pick) {
        return confirm(player, pick, pick.race(), pick.spawn());
    }

    @GameTest
    public void confirmWithoutAnOfferChangesNothing(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        Pick pick = picks(context.getWorld()).getFirst();
        OnboardingGate.Result result = confirm(player, pick);
        context.assertEquals(OnboardingGate.Outcome.NO_OFFER, result.outcome(), "outcome without an offer");
        context.assertTrue(PlayerDataService.getPlayerFaction(player, player.getEntityWorld()) == null, "joined a faction without an offer");
        context.assertTrue(PlayerDataService.getPlayerRace(player, player.getEntityWorld()) == null, "took a race without an offer");
        context.complete();
    }

    @GameTest
    public void anOfferIsUsedUpByOneConfirm(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        List<Pick> picks = picks(context.getWorld());
        context.assertTrue(picks.size() >= 2, "need two joinable factions with spawns and races");
        Pick first = picks.get(0);
        Pick second = picks.get(1);

        context.assertTrue(OnboardingGate.offerIfAllowed(player), "a player who hasn't onboarded got no offer");
        OnboardingGate.Result result = confirm(player, first);
        context.assertEquals(OnboardingGate.Outcome.ACCEPTED, result.outcome(), "outcome with an offer");
        context.assertTrue(result.destination() != null, "no destination for an accepted confirm");
        Faction joined = PlayerDataService.getPlayerFaction(player, player.getEntityWorld());
        Race race = PlayerDataService.getPlayerRace(player, player.getEntityWorld());
        context.assertTrue(joined != null && joined.getId().equals(first.faction().getId()), "did not join " + first.faction().getId());
        context.assertTrue(race != null && race.getId().equals(first.race().getId()), "did not take race " + first.race().getId());

        // The second confirm, for another faction, must not run the join path again
        OnboardingGate.Result again = confirm(player, second);
        context.assertEquals(OnboardingGate.Outcome.NO_OFFER, again.outcome(), "a used offer was taken twice");
        Faction after = PlayerDataService.getPlayerFaction(player, player.getEntityWorld());
        context.assertTrue(after != null && after.getId().equals(first.faction().getId()), "a second confirm changed the faction");
        context.complete();
    }

    @GameTest
    public void theFirstJoinOfferOutlastsTheTimeLimit(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        long later = context.getWorld().getServer().getTicks() + OnboardingGate.OFFER_TICKS + 1;
        OnboardingGate.offerFirstJoin(player);
        context.assertTrue(OnboardingGate.isOpenAt(player, later), "the first-join offer ran out");
        context.assertEquals(OnboardingGate.Outcome.ACCEPTED, confirm(player, picks(context.getWorld()).getFirst()).outcome(),
                "outcome with a first-join offer");
        context.assertFalse(OnboardingGate.isOpenAt(player, later), "the first-join offer was not used up by a confirm");
        context.complete();
    }

    @GameTest
    public void aCommandOfferRunsOut(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        long now = context.getWorld().getServer().getTicks();
        OnboardingGate.offerByCommand(player);
        context.assertTrue(OnboardingGate.isOpenAt(player, now + OnboardingGate.OFFER_TICKS), "a command offer closed early");
        context.assertFalse(OnboardingGate.isOpenAt(player, now + OnboardingGate.OFFER_TICKS + 1), "a command offer outlasted the time limit");
        context.complete();
    }

    @GameTest
    public void rePickingTheSameFactionOnlyMovesTheSpawn(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        ServerWorld world = context.getWorld();
        Pick pick = picks(world).stream().filter(candidate -> candidate.faction().getSpawnData().getSpawnList().size() >= 2)
                .findFirst().orElse(null);
        context.assertTrue(pick != null, "need a joinable faction with two spawns");
        SpawnData other = pick.faction().getSpawnData().getSpawnList().get(1);
        PlayerDataService.setNewFactionInformation(player, world, pick.faction().getId(), pick.spawn().getIdentifier());

        // The leave and join commands run only past this check, so refusing here means none of them ran
        boolean identical = false;
        try {
            FactionUtil.updateFaction(player, pick.faction(), other.getIdentifier());
        } catch (IdenticalFactionException e) {
            identical = true;
        } catch (SpawnIdentifierException | FactionIdentifierException | NoFactionException e) {
            context.assertTrue(false, "re-picking the same faction failed: " + e);
        }
        context.assertTrue(identical, "re-picking the same faction at another spawn ran the join path");

        OnboardingGate.offerByCommand(player);
        context.assertEquals(OnboardingGate.Outcome.ACCEPTED, confirm(player, pick, pick.race(), other).outcome(), "outcome for the same faction");
        Faction faction = PlayerDataService.getPlayerFaction(player, world);
        SpawnData spawn = PlayerDataService.getPlayerSpawnData(player, world);
        context.assertTrue(faction != null && faction.getId().equals(pick.faction().getId()), "the faction changed");
        context.assertTrue(spawn != null && spawn.getIdentifier().equals(other.getIdentifier()), "the spawn did not move");
        context.complete();
    }

    @GameTest
    public void aFactionWithNoSpawnsIsRefused(TestContext context) {
        String spawnId = picks(context.getWorld()).getFirst().spawn().getIdentifier().toString();
        // Both shapes a faction without spawns can load as: no spawn data at all, and an empty list
        SpawnDataHandler unread = new SpawnDataHandler(Optional.empty());
        SpawnDataHandler empty = new SpawnDataHandler(List.of());
        context.assertTrue(OnboardingGate.spawnIn(null, spawnId) == null, "found a spawn with no spawn handler");
        context.assertTrue(OnboardingGate.spawnIn(unread, spawnId) == null, "found a spawn in a handler with no spawn data");
        context.assertTrue(OnboardingGate.spawnIn(empty, spawnId) == null, "found a spawn in an empty handler");
        context.complete();
    }

    @GameTest
    public void aRaceOutsideTheFactionIsRefused(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        World world = context.getWorld();
        Pick pick = picks(world).getFirst();
        Race outsider = RaceLookup.getAllRaces(world).stream()
                .filter(race -> pick.faction().getRaces(world).stream().noneMatch(own -> own.getId().equals(race.getId())))
                .findFirst().orElse(null);
        context.assertTrue(outsider != null, "every race belongs to " + pick.faction().getId());

        OnboardingGate.offerIfAllowed(player);
        OnboardingGate.Result result = confirm(player, pick, outsider, pick.spawn());
        context.assertEquals(OnboardingGate.Outcome.RACE_NOT_IN_FACTION, result.outcome(), "outcome for a race outside the faction");
        context.assertTrue(PlayerDataService.getPlayerFaction(player, world) == null, "joined with a race outside the faction");
        context.complete();
    }

    @GameTest
    public void aSpawnOutsideTheFactionIsRefused(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        World world = context.getWorld();
        Pick pick = picks(world).getFirst();
        SpawnDataHandler own = pick.faction().getSpawnData();
        SpawnData outsider = picks(world).stream()
                .flatMap(other -> other.faction().getSpawnData().getSpawnList().stream())
                .filter(spawn -> own.findSpawn(spawn.getIdentifier()) == null)
                .findFirst().orElse(null);
        context.assertTrue(outsider != null, "every spawn belongs to " + pick.faction().getId());

        OnboardingGate.offerIfAllowed(player);
        OnboardingGate.Result result = confirm(player, pick, pick.race(), outsider);
        context.assertEquals(OnboardingGate.Outcome.SPAWN_NOT_IN_FACTION, result.outcome(), "outcome for a spawn outside the faction");
        context.assertTrue(PlayerDataService.getPlayerFaction(player, world) == null, "joined with a spawn outside the faction");
        context.complete();
    }

    @GameTest
    public void anOnboardedPlayerGetsNoOfferWithoutAFactionReset(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        ServerWorld world = context.getWorld();
        Pick pick = picks(world).getFirst();
        PlayerDataService.setNewFactionInformation(player, world, pick.faction().getId(), pick.spawn().getIdentifier());
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(ResourceItemsME.STARLIGHT_PHIAL));

        boolean reset = ServerConfigME.ENABLE_FACTION_RESET;
        try {
            ServerConfigME.ENABLE_FACTION_RESET = false;
            context.assertFalse(OnboardingGate.offerIfAllowed(player), "an onboarded player got an offer with faction reset off");
            ServerConfigME.ENABLE_FACTION_RESET = true;
            player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            context.assertFalse(OnboardingGate.offerIfAllowed(player), "an onboarded player got an offer without a phial");
        } finally {
            ServerConfigME.ENABLE_FACTION_RESET = reset;
        }
        OnboardingGate.Result result = confirm(player, pick);
        context.assertEquals(OnboardingGate.Outcome.NO_OFFER, result.outcome(), "an onboarded player confirmed without an offer");
        context.complete();
    }

    @GameTest
    public void theReturnIsRefusedWhenTheServerDisallowsIt(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(ResourceItemsME.STARLIGHT_PHIAL));
        boolean allowed = ServerConfigME.ENABLE_RETURN_TO_OVERWORLD;
        try {
            ServerConfigME.ENABLE_RETURN_TO_OVERWORLD = false;
            context.assertFalse(PacketTeleportToCurrentOverworldSpawn.handle(player, PacketTeleportToCurrentOverworldSpawn.INSTANCE),
                    "returned to the overworld with the return disallowed");
        } finally {
            ServerConfigME.ENABLE_RETURN_TO_OVERWORLD = allowed;
        }
        context.assertEquals(1, player.getMainHandStack().getCount(), "the phial was used up by a refused return");
        context.complete();
    }

    @GameTest
    public void theRaceIsNotResetOutsideMiddleEarth(TestContext context) {
        ServerPlayerEntity player = freshPlayer(context);
        ServerWorld world = context.getWorld();
        double plainHealth = player.getAttributeValue(EntityAttributes.MAX_HEALTH);
        double plainScale = player.getAttributeValue(EntityAttributes.SCALE);
        Race race = RaceLookup.getAllRaces(world).stream()
                .filter(candidate -> {
                    ServerPlayerEntity probe = freshPlayer(context);
                    PlayerDataService.setRace(probe, world, candidate.getId());
                    return probe.getAttributeValue(EntityAttributes.MAX_HEALTH) != plainHealth
                            || probe.getAttributeValue(EntityAttributes.SCALE) != plainScale;
                })
                .findFirst().orElse(null);
        context.assertTrue(race != null, "no race changes health or scale");

        PlayerDataService.setRace(player, world, race.getId());
        double health = player.getAttributeValue(EntityAttributes.MAX_HEALTH);
        double scale = player.getAttributeValue(EntityAttributes.SCALE);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(ResourceItemsME.STARLIGHT_PHIAL));
        boolean allowed = ServerConfigME.ENABLE_RETURN_TO_OVERWORLD;
        try {
            ServerConfigME.ENABLE_RETURN_TO_OVERWORLD = true;
            context.assertFalse(PacketTeleportToCurrentOverworldSpawn.handle(player, PacketTeleportToCurrentOverworldSpawn.INSTANCE),
                    "returned to the overworld from outside Middle-earth");
        } finally {
            ServerConfigME.ENABLE_RETURN_TO_OVERWORLD = allowed;
        }
        context.assertTrue(player.getAttributeValue(EntityAttributes.MAX_HEALTH) == health
                && player.getAttributeValue(EntityAttributes.SCALE) == scale, "the race was reset outside Middle-earth");
        Identifier kept = PlayerDataService.getPlayerRace(player, world).getId();
        context.assertTrue(kept.equals(race.getId()), "the race changed outside Middle-earth");
        context.assertEquals(1, player.getMainHandStack().getCount(), "the phial was used up outside Middle-earth");
        context.complete();
    }
}
