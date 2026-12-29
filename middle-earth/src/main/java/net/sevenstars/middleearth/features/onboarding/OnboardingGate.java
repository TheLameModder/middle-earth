package net.sevenstars.middleearth.features.onboarding;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.config.ServerConfigME;
import net.sevenstars.middleearth.entity.appearance.PlayerAppearance;
import net.sevenstars.middleearth.exceptions.FactionIdentifierException;
import net.sevenstars.middleearth.exceptions.IdenticalFactionException;
import net.sevenstars.middleearth.exceptions.NoFactionException;
import net.sevenstars.middleearth.exceptions.SpawnIdentifierException;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapUtils;
import net.sevenstars.middleearth.item.items.StarlightPhialItem;
import net.sevenstars.middleearth.resources.datas.factions.Faction;
import net.sevenstars.middleearth.resources.datas.factions.FactionLookup;
import net.sevenstars.middleearth.resources.datas.factions.FactionUtil;
import net.sevenstars.middleearth.resources.datas.factions.data.SpawnData;
import net.sevenstars.middleearth.resources.datas.factions.data.SpawnDataHandler;
import net.sevenstars.middleearth.resources.datas.races.Race;
import net.sevenstars.middleearth.resources.datas.races.RaceUtil;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2d;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server's side of onboarding. A player may confirm a race, faction and spawn only after the server has offered
 * them onboarding: an offer is made only when onboarding is really allowed, is used up by one confirm, is dropped on
 * disconnect and runs out after {@link #OFFER_TICKS}. The choice is checked against the faction data, and every
 * position (the overworld origin, the Middle-earth spawn) is worked out on the server; the client sends no coordinates.
 * <p>
 * Offers live in a map keyed by player id, cleared per player on disconnect and wholly when the server stops.
 */
public final class OnboardingGate {
    /** How long an offer stays open: ten minutes. */
    public static final int OFFER_TICKS = 10 * 60 * 20;

    /** What taking up an offer costs: nothing for a first onboarding, a Starlight Phial for a faction reset. */
    public enum Cost { FREE, PHIAL }

    public enum Outcome { ACCEPTED, NO_OFFER, UNKNOWN_FACTION, NOT_JOINABLE, WRONG_DISPOSITION, RACE_NOT_IN_FACTION, SPAWN_NOT_IN_FACTION, NO_PHIAL, FACTION_ERROR }

    /** A confirm's outcome; when accepted, where in Middle-earth the player goes. */
    public record Result(Outcome outcome, @Nullable Vec3d destination) {
        public boolean accepted() {
            return outcome == Outcome.ACCEPTED;
        }
    }

    private record Offer(Cost cost, long expiresAtTick) {
        boolean expired(long tick) {
            return tick > expiresAtTick;
        }
    }

    /** A choice checked against the faction data. */
    private record Choice(Race race, Faction faction, SpawnData spawn) {}

    private static final Map<UUID, Offer> OFFERS = new ConcurrentHashMap<>();

    private OnboardingGate() {}

    public static void register() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> OFFERS.remove(handler.getPlayer().getUuid()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> OFFERS.clear());
    }

    /**
     * What onboarding would cost the player now, or null when it isn't allowed: free when they haven't onboarded yet,
     * a phial when they have, the server allows faction resets and they hold one.
     */
    public static @Nullable Cost costFor(ServerPlayerEntity player) {
        if (!PlayerDataService.playerPassedOnboarding(player)) return Cost.FREE;
        if (ServerConfigME.ENABLE_FACTION_RESET && holdsPhial(player)) return Cost.PHIAL;
        return null;
    }

    /** Offers the player onboarding when it is allowed; false when it isn't. */
    public static boolean offerIfAllowed(ServerPlayerEntity player) {
        Cost cost = costFor(player);
        if (cost == null) return false;
        offer(player, cost);
        return true;
    }

    public static void offer(ServerPlayerEntity player, Cost cost) {
        OFFERS.put(player.getUuid(), new Offer(cost, now(player) + OFFER_TICKS));
    }

    /** A free offer for a screen the server opened by command; it runs out like any other. */
    public static void offerByCommand(ServerPlayerEntity player) {
        offer(player, Cost.FREE);
    }

    /**
     * A free offer for the screen a new player must pass before they may play. It never runs out, as the player can
     * take as long as they like over it, but it is still used up by a confirm and dropped on disconnect.
     */
    public static void offerFirstJoin(ServerPlayerEntity player) {
        OFFERS.put(player.getUuid(), new Offer(Cost.FREE, Long.MAX_VALUE));
    }

    /** Whether the player has an offer that is still open at the given server tick. */
    public static boolean isOpenAt(ServerPlayerEntity player, long tick) {
        Offer offer = OFFERS.get(player.getUuid());
        return offer != null && !offer.expired(tick);
    }

    /** Uses up the player's offer; its cost, or null when there was none or it ran out. */
    public static @Nullable Cost take(ServerPlayerEntity player) {
        Offer offer = OFFERS.remove(player.getUuid());
        if (offer == null || offer.expired(now(player))) return null;
        return offer.cost();
    }

    public static boolean holdsPhial(ServerPlayerEntity player) {
        return player.getMainHandStack().getItem() instanceof StarlightPhialItem;
    }

    /** Uses up the phial in the player's main hand, unless they are in creative. */
    public static void usePhial(ServerPlayerEntity player) {
        if (!player.isCreative() && holdsPhial(player)) {
            player.getStackInHand(Hand.MAIN_HAND).decrement(1);
        }
    }

    /**
     * Takes the player's offer and applies their choice: race and faction (join commands run here), the overworld
     * origin from where they stand, one use of the customisation screen, and the phial when one was the cost.
     * Changes nothing unless an offer was open and the choice fits the faction. The teleport is the caller's.
     */
    public static Result confirm(ServerPlayerEntity player, String raceId, String disposition, String factionId, String spawnId) {
        Cost cost = take(player);
        if (cost == null) return refused(Outcome.NO_OFFER);
        if (cost == Cost.PHIAL && !player.isCreative() && !holdsPhial(player)) return refused(Outcome.NO_PHIAL);

        World world = player.getEntityWorld();
        Faction faction = joinableFaction(world, factionId);
        if (faction == null) return refused(Outcome.UNKNOWN_FACTION);
        Outcome problem = check(world, faction, raceId, disposition, spawnId);
        if (problem != Outcome.ACCEPTED) return refused(problem);
        Choice choice = new Choice(findRace(world, faction, raceId), faction, spawnIn(faction.getSpawnData(), spawnId));

        if (!joinFaction(player, choice)) return refused(Outcome.FACTION_ERROR);
        RaceUtil.updateRace(player, choice.race(), true);
        if (DimensionRegistryME.isInOverworld(world)) {
            PlayerDataService.recordOverworldOrigin(player, player.getBlockPos());
        }
        PlayerAppearance.allowCustomising(player);
        if (cost == Cost.PHIAL) {
            usePhial(player);
        }
        return new Result(Outcome.ACCEPTED, destination(choice.spawn()));
    }

    /** Where in Middle-earth a spawn is: fixed spawns as given, map spawns through the map and the terrain height. */
    public static Vec3d destination(SpawnData spawn) {
        Vec3d coordinates = spawn.getCoordinates();
        if (!spawn.isDynamic()) return coordinates;
        Vector2d world = MiddleEarthMapUtils.getInstance().getWorldCoordinateFromInitialMap(coordinates.x, coordinates.z);
        return new Vec3d(world.x, DimensionRegistryME.getDimensionHeight((int) world.x, (int) world.y).y, world.y);
    }

    private static @Nullable Faction joinableFaction(World world, String factionId) {
        Identifier id = Identifier.tryParse(factionId);
        if (id == null) return null;
        try {
            Faction faction = FactionLookup.getFactionById(world, id);
            return faction != null && faction.isJoinable() ? faction : null;
        } catch (FactionIdentifierException e) {
            return null;
        }
    }

    private static Outcome check(World world, Faction faction, String raceId, String disposition, String spawnId) {
        if (!faction.getDisposition().name().equals(disposition)) return Outcome.WRONG_DISPOSITION;
        if (findRace(world, faction, raceId) == null) return Outcome.RACE_NOT_IN_FACTION;
        if (spawnIn(faction.getSpawnData(), spawnId) == null) return Outcome.SPAWN_NOT_IN_FACTION;
        return Outcome.ACCEPTED;
    }

    /** The faction's spawn with this id, or null when the id is bad or the faction has no such spawn, or none at all. */
    public static @Nullable SpawnData spawnIn(@Nullable SpawnDataHandler spawns, String spawnId) {
        Identifier spawn = Identifier.tryParse(spawnId);
        // The handler gives null, not an empty list, for a faction with no spawns, and then has no map to look in
        if (spawn == null || spawns == null || spawns.getSpawnList() == null) return null;
        return spawns.findSpawn(spawn);
    }

    private static @Nullable Race findRace(World world, Faction faction, String raceId) {
        Identifier id = Identifier.tryParse(raceId);
        if (id == null) return null;
        for (Race race : faction.getRaces(world)) {
            if (race.getId().equals(id)) return race;
        }
        return null;
    }

    /** Joins the chosen faction; re-picking the faction the player is in only moves their spawn, without re-joining. */
    private static boolean joinFaction(ServerPlayerEntity player, Choice choice) {
        try {
            FactionUtil.updateFaction(player, choice.faction(), choice.spawn().getIdentifier());
            return true;
        } catch (IdenticalFactionException e) {
            return PlayerDataService.setSpawn(player, player.getEntityWorld(), choice.spawn().getIdentifier());
        } catch (SpawnIdentifierException | FactionIdentifierException | NoFactionException e) {
            MiddleEarth.LOGGER.logError("OnboardingGate: could not join " + choice.faction().getId() + " at " + choice.spawn().getIdentifier(), e);
            return false;
        }
    }

    private static Result refused(Outcome outcome) {
        return new Result(outcome, null);
    }

    private static long now(ServerPlayerEntity player) {
        return player.getEntityWorld().getServer().getTicks();
    }
}
