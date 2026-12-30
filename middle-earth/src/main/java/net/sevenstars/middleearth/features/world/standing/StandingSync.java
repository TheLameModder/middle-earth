package net.sevenstars.middleearth.features.world.standing;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.middleearth.resources.datas.factions.Faction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Sends a player their own faction tiers, on join and whenever one of them changes. */
public final class StandingSync {
    private StandingSync() {}

    public static void send(ServerPlayerEntity player) {
        if (!ServerPlayNetworking.canSend(player, StandingSyncPayload.ID))
            return;
        ServerWorld world = player.getEntityWorld();
        List<StandingSyncPayload.Entry> entries = new ArrayList<>();
        for (Faction faction : world.getRegistryManager().getOrThrow(DynamicRegistriesME.FACTION)) {
            int shown = Standing.shown(world, player, faction, Standing.Layer.FACTION, null);
            entries.add(new StandingSyncPayload.Entry(faction.getId(), StandingTier.of(shown)));
            if (entries.size() == StandingSyncPayload.MAX_FACTIONS)
                break;
        }
        entries.sort(Comparator.comparing(StandingSyncPayload.Entry::faction));
        ServerPlayNetworking.send(player, new StandingSyncPayload(entries));
    }
}
