package net.sevenstars.middleearth.features.npcs.relations;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.entity.EntityTypeTagsME;
import net.sevenstars.middleearth.entity.beasts.cave_troll.CaveTrollEntity;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.world.standing.Standing;
import net.sevenstars.middleearth.resources.datas.common.AffinityLevel;
import net.sevenstars.middleearth.resources.datas.factions.Faction;
import net.sevenstars.middleearth.resources.datas.factions.data.FactionCreatures;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class NpcRelations {

    public static Relation of(NpcEntity npc, Entity other) {
        if(other == npc)
            return Relation.ALLY;
        if(involvesPrisoner(npc, other))
            return Relation.NEUTRAL;
        if(npc.hasGrudgeAgainst(other) || other == npc.getHuntTarget())
            return Relation.ENEMY;
        return standing(npc, other);
    }

    public static boolean isEnemy(NpcEntity npc, Entity other) {
        return of(npc, other) == Relation.ENEMY;
    }

    public static boolean isFriendly(NpcEntity npc, Entity other) {
        return of(npc, other).isFriendly();
    }

    // Stray arrows from hunters don't hurt non-enemies
    public static boolean isStrayHunterShot(NpcEntity npc, @Nullable Entity attacker) {
        return attacker instanceof NpcEntity hunter && hunter != npc && hunter.getHuntTarget() != null && !isEnemy(npc, hunter);
    }

    // By faction and kind. Own grudges are left out, except those against a mount's rider
    public static Relation standing(NpcEntity npc, Entity other) {
        if(other == npc)
            return Relation.ALLY;
        if(involvesPrisoner(npc, other))
            return Relation.NEUTRAL;
        Entity rider = other.getControllingPassenger();
        if(rider != null && rider != other)
            return of(npc, rider);
        if(other instanceof NpcEntity otherNpc)
            return ofFaction(npc.getFaction(), otherNpc.getFactionIdentifier());
        if(other instanceof PlayerEntity player)
            return ofPlayer(npc, player);
        return ofCreature(npc, other);
    }

    private static boolean involvesPrisoner(NpcEntity npc, Entity other) {
        return npc.isPrisoner() || other instanceof NpcEntity otherNpc && otherNpc.isPrisoner();
    }

    // By the player's standing as this NPC sees it, remembered until the player's standing stamp moves
    private static Relation ofPlayer(NpcEntity npc, PlayerEntity player) {
        if(player.getEntityWorld().isClient() || !player.canTakeDamage())
            return Relation.NEUTRAL;
        Faction faction = npc.getFaction();
        if(faction == null)
            return Relation.ENEMY;
        long stamp = Standing.stampOf(player);
        UUID settlement = npc.getSettlementLink().settlement();
        StandingCache cache = npc.getStandingCache();
        Relation held = cache.get(player.getUuid(), stamp, faction.getId(), settlement);
        if(held != null)
            return held;
        Relation relation = Relation.of(Standing.tier(npc.getEntityWorld(), player, faction, settlement, npc.getUuid()));
        if(stamp != 0)
            cache.put(player.getUuid(), stamp, relation);
        return relation;
    }

    private static Relation ofFaction(@Nullable Faction faction, @Nullable Identifier otherFaction) {
        if(faction == null || otherFaction == null)
            return Relation.ENEMY;
        if(faction.getId().equals(otherFaction))
            return Relation.ALLY;
        AffinityLevel affinity = faction.affinityToward(otherFaction);
        return affinity == null ? Relation.NEUTRAL : Relation.of(affinity);
    }

    private static Relation ofCreature(NpcEntity npc, Entity other) {
        if(other instanceof CaveTrollEntity caveTroll && !caveTroll.isTame())
            return Relation.ENEMY;
        EntityType<?> type = other.getType();
        Faction faction = npc.getFaction();
        if(faction != null) {
            FactionCreatures creatures = faction.getCreatures();
            if(creatures.isFriendly(type))
                return Relation.FRIEND;
            if(creatures.isHostile(type))
                return Relation.ENEMY;
        }
        // Not every monster fits in a tag, so go by class too
        if(type.isIn(EntityTypeTagsME.NPC_ENEMIES) || other instanceof HostileEntity)
            return Relation.ENEMY;
        return Relation.NEUTRAL;
    }
}
