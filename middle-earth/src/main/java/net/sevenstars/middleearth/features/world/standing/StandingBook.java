package net.sevenstars.middleearth.features.world.standing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * One player's standing: what they have earned with each faction, each settlement and each NPC, each NPC's
 * familiarity with them, and the factions they are known to. Earned values are relative to the start for the
 * player's faction and race, so a switch keeps them. Only {@link Standing} changes a book.
 * <p>
 * The NPC and settlement layers are capped. When full, the entry dropped is the least protected: one with a crime
 * flag is kept over one without, then one that has moved a tier's width from its start is kept over one that hasn't,
 * then the higher familiarity is kept; ties go by id.
 */
public final class StandingBook {
    public static final int VERSION = 1;
    public static final int NPC_CAP = 512;
    public static final int SETTLEMENT_CAP = 1024;
    /** Earned within this of the start counts as unmoved when choosing what to drop. */
    static final int UNMOVED = 250;
    public static final int FLAG_CRIME = 1;

    public static final class Personal {
        int earned;
        int familiarity;
        int flags;

        Personal(int earned, int familiarity, int flags) {
            this.earned = earned;
            this.familiarity = familiarity;
            this.flags = flags;
        }

        public int earned() { return earned; }
        public int familiarity() { return familiarity; }
        public int flags() { return flags; }
    }

    private final Map<Identifier, Integer> factions = new HashMap<>();
    private final Map<UUID, Integer> settlements = new HashMap<>();
    private final Map<UUID, Personal> npcs = new HashMap<>();
    private final Set<Identifier> known = new HashSet<>();

    public int faction(Identifier faction) {
        return factions.getOrDefault(faction, 0);
    }

    public int settlement(UUID settlement) {
        return settlements.getOrDefault(settlement, 0);
    }

    public @Nullable Personal npc(UUID npc) {
        return npcs.get(npc);
    }

    public boolean known(Identifier faction) {
        return known.contains(faction);
    }

    public Set<Identifier> factionIds() {
        return Set.copyOf(factions.keySet());
    }

    public int npcCount() {
        return npcs.size();
    }

    public int settlementCount() {
        return settlements.size();
    }

    void setFaction(Identifier faction, int earned) {
        if (earned == 0) factions.remove(faction);
        else factions.put(faction, earned);
    }

    void setSettlement(UUID settlement, int earned) {
        if (earned == 0) {
            settlements.remove(settlement);
            return;
        }
        if (!settlements.containsKey(settlement) && settlements.size() >= SETTLEMENT_CAP)
            settlements.remove(settlementToDrop());
        settlements.put(settlement, earned);
    }

    void setNpc(UUID npc, int earned) {
        personal(npc).earned = earned;
    }

    void setFamiliarity(UUID npc, int familiarity) {
        personal(npc).familiarity = Math.clamp(familiarity, 0, StandingTiers.FAMILIARITY_MAX);
    }

    void setNpcFlags(UUID npc, int flags) {
        personal(npc).flags = flags;
    }

    void setKnown(Identifier faction, boolean isKnown) {
        if (isKnown) known.add(faction);
        else known.remove(faction);
    }

    void clear() {
        factions.clear();
        settlements.clear();
        npcs.clear();
        known.clear();
    }

    private Personal personal(UUID npc) {
        Personal entry = npcs.get(npc);
        if (entry == null) {
            if (npcs.size() >= NPC_CAP)
                npcs.remove(npcToDrop());
            entry = new Personal(0, 0, 0);
            npcs.put(npc, entry);
        }
        return entry;
    }

    private static final Comparator<Map.Entry<UUID, Personal>> NPC_DROP_ORDER = Comparator
            .comparingInt((Map.Entry<UUID, Personal> e) -> e.getValue().flags != 0 ? 1 : 0)
            .thenComparingInt(e -> Math.abs(e.getValue().earned) >= UNMOVED ? 1 : 0)
            .thenComparingInt(e -> e.getValue().familiarity)
            .thenComparing(Map.Entry::getKey);

    private UUID npcToDrop() {
        return npcs.entrySet().stream().min(NPC_DROP_ORDER).orElseThrow().getKey();
    }

    private UUID settlementToDrop() {
        return settlements.entrySet().stream()
                .min(Comparator.comparingInt((Map.Entry<UUID, Integer> e) -> Math.abs(e.getValue()) >= UNMOVED ? 1 : 0)
                        .thenComparingInt(e -> Math.abs(e.getValue()))
                        .thenComparing(Map.Entry::getKey))
                .orElseThrow().getKey();
    }

    // Saved form

    private record NpcEntry(UUID id, int earned, int familiarity, int flags) {
        static final Codec<NpcEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Uuids.CODEC.fieldOf("id").forGetter(NpcEntry::id),
                Codec.INT.optionalFieldOf("earned", 0).forGetter(NpcEntry::earned),
                Codec.INT.optionalFieldOf("familiarity", 0).forGetter(NpcEntry::familiarity),
                Codec.INT.optionalFieldOf("flags", 0).forGetter(NpcEntry::flags)
        ).apply(i, NpcEntry::new));
    }

    private record SettlementEntry(UUID id, int earned) {
        static final Codec<SettlementEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Uuids.CODEC.fieldOf("id").forGetter(SettlementEntry::id),
                Codec.INT.optionalFieldOf("earned", 0).forGetter(SettlementEntry::earned)
        ).apply(i, SettlementEntry::new));
    }

    private record Saved(int version, Map<Identifier, Integer> factions, List<SettlementEntry> settlements,
                         List<NpcEntry> npcs, List<Identifier> known) {}

    public static final Codec<StandingBook> CODEC = RecordCodecBuilder.<Saved>create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(Saved::version),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("factions", Map.of()).forGetter(Saved::factions),
            SettlementEntry.CODEC.listOf().optionalFieldOf("settlements", List.of()).forGetter(Saved::settlements),
            NpcEntry.CODEC.listOf().optionalFieldOf("npcs", List.of()).forGetter(Saved::npcs),
            Identifier.CODEC.listOf().optionalFieldOf("known", List.of()).forGetter(Saved::known)
    ).apply(i, Saved::new)).xmap(StandingBook::fromSaved, StandingBook::toSaved);

    private static StandingBook fromSaved(Saved saved) {
        StandingBook book = new StandingBook();
        saved.factions().forEach(book::setFaction);
        saved.settlements().forEach(e -> book.setSettlement(e.id(), e.earned()));
        for (NpcEntry e : saved.npcs())
            book.npcs.put(e.id(), new Personal(e.earned(), Math.clamp(e.familiarity(), 0, StandingTiers.FAMILIARITY_MAX), e.flags()));
        while (book.npcs.size() > NPC_CAP)
            book.npcs.remove(book.npcToDrop());
        book.known.addAll(saved.known());
        return book;
    }

    private Saved toSaved() {
        List<SettlementEntry> savedSettlements = new ArrayList<>(settlements.size());
        settlements.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> savedSettlements.add(new SettlementEntry(e.getKey(), e.getValue())));
        List<NpcEntry> savedNpcs = new ArrayList<>(npcs.size());
        npcs.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> savedNpcs.add(new NpcEntry(e.getKey(), e.getValue().earned, e.getValue().familiarity, e.getValue().flags)));
        List<Identifier> savedKnown = known.stream().sorted().toList();
        return new Saved(VERSION, new TreeMap<>(factions), savedSettlements, savedNpcs, savedKnown);
    }
}
