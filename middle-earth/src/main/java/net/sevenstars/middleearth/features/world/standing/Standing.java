package net.sevenstars.middleearth.features.world.standing;

import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.world.player.WorldPlayerData;
import net.sevenstars.middleearth.features.world.registry.WorldRegistries;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.middleearth.resources.StateSaverAndLoader;
import net.sevenstars.middleearth.resources.datas.common.AffinityLevel;
import net.sevenstars.middleearth.resources.datas.common.DispositionType;
import net.sevenstars.middleearth.resources.datas.factions.Faction;
import net.sevenstars.middleearth.resources.datas.races.Race;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerData;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The one way into a player's standing. Reads give each layer's shown value and one NPC's blended tier; every change
 * goes through {@link #change}. Server thread only.
 * <p>
 * Which row of the starting table applies comes from the NPC faction's diplomacy toward the player's faction, in this
 * order: the same faction or a parent and its sub-factions use the "own" row; then the faction's entry for the
 * player's faction or its parent; then, for a parent with no entry, its sub-faction's entry; and last a good faction
 * toward an evil one (or the reverse) is an enemy and anything else neutral. A player with no faction is neutral to
 * good factions and an enemy to the rest.
 * <p>
 * Each player carries a stamp from one rising server-wide number, renewed on join, on every change, on a faction or
 * race change and on a data reload, so NPCs can cache their answer until it moves.
 */
public final class Standing {
    public enum Layer { FACTION, SETTLEMENT, PERSONAL }

    /** step: which part of the diplomacy order decided the row, 0 for the no-faction and sealed cases. */
    public record Resolution(StandingRules.Kind kind, int step) {}

    private record RowKey(Identifier npcFaction, @Nullable Identifier playerFaction, @Nullable Identifier race) {}

    public static final WorldPlayerData.Section<StandingBook> SECTION =
            WorldPlayerData.registerSection("standing", StandingBook.CODEC, StandingBook::new);

    private static final Object2LongOpenHashMap<UUID> STAMPS = new Object2LongOpenHashMap<>();
    private static final Map<RowKey, StandingRules.Kind> ROWS = new HashMap<>();
    private static long lastStamp;
    private static @Nullable StandingRules rules;
    private static @Nullable Map<Identifier, FactionStanding> access;

    private Standing() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(StandingSyncPayload.ID, StandingSyncPayload.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            stamp(handler.getPlayer());
            StandingSync.send(handler.getPlayer());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(server, handler.getPlayer().getUuid()));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> reloaded(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clear());
        PlayerDataService.onChanged(player -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                stamp(serverPlayer);
                StandingSync.send(serverPlayer);
            }
        });
    }

    public static StandingBook book(PlayerEntity player) {
        return WorldPlayerData.of(player).get(SECTION);
    }

    /** The player's current stamp; 0 only for a player who has not joined. */
    public static long stampOf(PlayerEntity player) {
        return STAMPS.getLong(player.getUuid());
    }

    // Rows

    public static StandingRules rules(MinecraftServer server) {
        StandingRules loaded = rules;
        if (loaded == null) {
            StandingRules found = server.getRegistryManager().getOrThrow(WorldRegistries.STANDING_RULES).get(StandingRules.DEFAULT_ID);
            loaded = rules = found != null ? found : StandingRules.DEFAULT;
        }
        return loaded;
    }

    public static StandingRules.Row row(World world, Faction npcFaction, PlayerEntity player) {
        return rules(world.getServer()).row(kind(world, npcFaction, player));
    }

    public static StandingRules.Kind kind(World world, Faction npcFaction, PlayerEntity player) {
        PlayerData data = StateSaverAndLoader.findPlayerState(player);
        Identifier playerFaction = data == null ? null : data.getFaction();
        Identifier race = data == null ? null : data.getRace();
        return ROWS.computeIfAbsent(new RowKey(npcFaction.getId(), playerFaction, race),
                key -> resolve(world, npcFaction, playerFaction, race).kind());
    }

    public static Resolution resolve(World world, Faction npcFaction, @Nullable Identifier playerFactionId, @Nullable Identifier race) {
        FactionStanding.Access set = accessOf(world, npcFaction.getId(), race);
        if (set == FactionStanding.Access.SEALED)
            return new Resolution(StandingRules.Kind.SEALED, 0);
        if (playerFactionId == null)
            return new Resolution(npcFaction.getDisposition() == DispositionType.GOOD ? StandingRules.Kind.NEUTRAL
                    : enemyKind(world, npcFaction, race, set), 0);
        Registry<Faction> factions = world.getRegistryManager().getOrThrow(DynamicRegistriesME.FACTION);
        Faction playerFaction = factions.get(playerFactionId);
        if (related(world, npcFaction, playerFactionId, playerFaction))
            return new Resolution(StandingRules.Kind.OWN, 1);
        int step = 2;
        AffinityLevel affinity = affinity(world, npcFaction, playerFactionId, playerFaction);
        if (affinity == null && npcFaction.getSubFactions() != null) {
            for (Identifier sub : npcFaction.getSubFactions()) {
                Faction subFaction = factions.get(sub);
                affinity = subFaction == null ? null : affinity(world, subFaction, playerFactionId, playerFaction);
                if (affinity != null) {
                    step = 3;
                    break;
                }
            }
        }
        if (affinity == null) {
            step = 4;
            affinity = opposed(npcFaction, playerFaction) ? AffinityLevel.HOSTILE : AffinityLevel.NEUTRAL;
        }
        StandingRules.Kind kind = switch (affinity) {
            case ALLY -> StandingRules.Kind.ALLY;
            case FRIENDLY -> StandingRules.Kind.FRIENDLY;
            case NEUTRAL -> StandingRules.Kind.NEUTRAL;
            case HOSTILE -> enemyKind(world, npcFaction, race, set);
        };
        return new Resolution(kind, step);
    }

    private static boolean related(World world, Faction npcFaction, Identifier playerFactionId, @Nullable Faction playerFaction) {
        if (npcFaction.getId().equals(playerFactionId))
            return true;
        Faction npcParent = npcFaction.getParentFaction(world);
        Faction playerParent = playerFaction == null ? null : playerFaction.getParentFaction(world);
        if (npcParent != null && npcParent.getId().equals(playerFactionId))
            return true;
        if (playerParent != null && playerParent.getId().equals(npcFaction.getId()))
            return true;
        return npcParent != null && playerParent != null && npcParent.getId().equals(playerParent.getId());
    }

    private static @Nullable AffinityLevel affinity(World world, Faction faction, Identifier playerFactionId, @Nullable Faction playerFaction) {
        AffinityLevel direct = faction.affinityToward(playerFactionId);
        if (direct != null)
            return direct;
        Faction parent = playerFaction == null ? null : playerFaction.getParentFaction(world);
        return parent == null ? null : faction.affinityToward(parent.getId());
    }

    private static boolean opposed(Faction a, @Nullable Faction b) {
        if (b == null)
            return false;
        DispositionType x = a.getDisposition();
        DispositionType y = b.getDisposition();
        return x == DispositionType.GOOD && y == DispositionType.EVIL || x == DispositionType.EVIL && y == DispositionType.GOOD;
    }

    private static StandingRules.Kind enemyKind(World world, Faction npcFaction, @Nullable Identifier race, @Nullable FactionStanding.Access set) {
        if (set == FactionStanding.Access.OPEN)
            return StandingRules.Kind.ENEMY_OPEN;
        if (set == FactionStanding.Access.CLOSED)
            return StandingRules.Kind.ENEMY_CLOSED;
        if (race == null)
            return StandingRules.Kind.ENEMY_OPEN;
        List<Race> takesIn = npcFaction.getRaces(world);
        if (takesIn != null) {
            for (Race candidate : takesIn) {
                if (race.equals(candidate.getId()))
                    return StandingRules.Kind.ENEMY_OPEN;
            }
        }
        return StandingRules.Kind.ENEMY_CLOSED;
    }

    private static @Nullable FactionStanding.Access accessOf(World world, Identifier faction, @Nullable Identifier race) {
        Map<Identifier, FactionStanding> byFaction = access;
        if (byFaction == null) {
            byFaction = new HashMap<>();
            for (FactionStanding entry : world.getRegistryManager().getOrThrow(WorldRegistries.FACTION_STANDING))
                byFaction.put(entry.faction(), entry);
            access = byFaction;
        }
        FactionStanding entry = byFaction.get(faction);
        return entry == null ? null : entry.accessFor(race);
    }

    // Reads

    public static int shown(World world, PlayerEntity player, Faction faction, Layer layer, @Nullable UUID key) {
        StandingRules.Row row = row(world, faction, player);
        return StandingTiers.shown(row.start(), earned(book(player), faction.getId(), layer, key), row);
    }

    /** One NPC's view of the player, from its faction, its settlement (if any) and its own dealings with them. */
    public static double blend(World world, PlayerEntity player, Faction faction, @Nullable UUID settlement, UUID npc) {
        StandingRules.Row row = row(world, faction, player);
        StandingBook book = book(player);
        StandingBook.Personal personal = book.npc(npc);
        int start = row.start();
        int personalShown = StandingTiers.shown(start, personal == null ? 0 : personal.earned(), row);
        int settlementShown = settlement == null ? start : StandingTiers.shown(start, book.settlement(settlement), row);
        int factionShown = StandingTiers.shown(start, book.faction(faction.getId()), row);
        double familiarity = personal == null ? 0 : personal.familiarity();
        return StandingTiers.blend(familiarity, personalShown, settlementShown, factionShown, settlement != null);
    }

    public static StandingTier tier(World world, PlayerEntity player, Faction faction, @Nullable UUID settlement, UUID npc) {
        return StandingTier.of(blend(world, player, faction, settlement, npc));
    }

    /** A settlement's price factor for the player before any personal dealings, as a stranger at its market sees them. */
    public static double priceFactor(World world, PlayerEntity player, Faction faction, @Nullable UUID settlement) {
        StandingRules.Row row = row(world, faction, player);
        StandingBook book = book(player);
        int start = row.start();
        int settlementShown = settlement == null ? start : StandingTiers.shown(start, book.settlement(settlement), row);
        int factionShown = StandingTiers.shown(start, book.faction(faction.getId()), row);
        return StandingTiers.priceFactor(StandingTiers.blend(0, start, settlementShown, factionShown, settlement != null));
    }

    // Changes

    /**
     * Moves one layer by amount before multipliers. Creative and spectator players earn nothing. Returns the change in
     * the layer's shown value.
     */
    public static int change(ServerPlayerEntity player, Faction faction, Layer layer, @Nullable UUID key, int amount) {
        if (!player.canTakeDamage() || amount == 0 || layer != Layer.FACTION && key == null)
            return 0;
        World world = player.getEntityWorld();
        StandingRules.Row row = row(world, faction, player);
        StandingBook book = book(player);
        int before = earned(book, faction.getId(), layer, key);
        int after = StandingTiers.change(row.start(), before, amount, row);
        return store(player, faction, layer, key, row, before, after);
    }

    /** Sets a layer's shown value directly, kept within the row's limits; operators and tests only. */
    public static int set(ServerPlayerEntity player, Faction faction, Layer layer, @Nullable UUID key, int shown) {
        if (layer != Layer.FACTION && key == null)
            return 0;
        StandingRules.Row row = row(player.getEntityWorld(), faction, player);
        StandingBook book = book(player);
        int before = earned(book, faction.getId(), layer, key);
        int after = Math.clamp(shown, StandingTier.MIN, row.ceiling()) - row.start();
        return store(player, faction, layer, key, row, before, after);
    }

    public static void setFamiliarity(ServerPlayerEntity player, UUID npc, int familiarity) {
        book(player).setFamiliarity(npc, familiarity);
        stamp(player);
    }

    public static void reset(ServerPlayerEntity player) {
        book(player).clear();
        stamp(player);
        StandingSync.send(player);
    }

    private static int store(ServerPlayerEntity player, Faction faction, Layer layer, @Nullable UUID key,
                             StandingRules.Row row, int before, int after) {
        if (before == after)
            return 0;
        StandingBook book = book(player);
        switch (layer) {
            case FACTION -> book.setFaction(faction.getId(), after);
            case SETTLEMENT -> book.setSettlement(key, after);
            case PERSONAL -> book.setNpc(key, after);
        }
        stamp(player);
        int shownBefore = StandingTiers.shown(row.start(), before, row);
        int shownAfter = StandingTiers.shown(row.start(), after, row);
        if (layer == Layer.FACTION && StandingTier.of(shownBefore) != StandingTier.of(shownAfter))
            StandingSync.send(player);
        return shownAfter - shownBefore;
    }

    private static int earned(StandingBook book, Identifier faction, Layer layer, @Nullable UUID key) {
        return switch (layer) {
            case FACTION -> book.faction(faction);
            case SETTLEMENT -> key == null ? 0 : book.settlement(key);
            case PERSONAL -> {
                StandingBook.Personal personal = key == null ? null : book.npc(key);
                yield personal == null ? 0 : personal.earned();
            }
        };
    }

    // Stamps and lifecycle

    static void stamp(PlayerEntity player) {
        STAMPS.put(player.getUuid(), ++lastStamp);
    }

    private static void reloaded(MinecraftServer server) {
        ROWS.clear();
        rules = null;
        access = null;
        // New rules or access can change every shown tier, so each client gets its tiers again
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            stamp(player);
            StandingSync.send(player);
        }
    }

    private static void forget(MinecraftServer server, UUID player) {
        STAMPS.removeLong(player);
        for (ServerWorld world : server.getWorlds()) {
            for (Entity entity : world.iterateEntities()) {
                if (entity instanceof NpcEntity npc)
                    npc.getStandingCache().forget(player);
            }
        }
    }

    private static void clear() {
        STAMPS.clear();
        ROWS.clear();
        rules = null;
        access = null;
    }
}
