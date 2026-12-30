package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.npcs.jobs.NpcTier;
import net.sevenstars.middleearth.features.world.settlement.SettlementType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Each faction's settlement and outpost types: their structures, stage names, steward, names, and for a full settlement
 * the beds, staff and daily needs of each of its five stages.
 */
public final class SettlementTypeEntries {
    private SettlementTypeEntries() {}

    public static Map<Identifier, SettlementType> entries() {
        Map<Identifier, SettlementType> types = new LinkedHashMap<>();
        types.put(MiddleEarth.id("gundabad_camp"), gundabadCamp());
        types.put(MiddleEarth.id("gundabad_watch_tower"), gundabadWatchTower());
        types.put(MiddleEarth.id("longbeards_hall"), longbeardsHall());
        types.put(MiddleEarth.id("longbeards_watch_tower"), longbeardsWatchTower());
        return types;
    }

    private static SettlementType gundabadCamp() {
        return type(MiddleEarth.id("hobgoblin_tribes.gundabad"), MiddleEarth.id("gundabad_camp"))
                .stages("camp", "outpost", "warcamp", "hold", "stronghold")
                .steward("chieftain")
                .names("Ghashnakh", "Burzgûl", "Krimpdush", "Snagaburz", "Lugdurak", "Gorbulûk", "Shakhrûn", "Durbagh",
                       "Ishkhar", "Golgrûz", "Grishdum", "Ghashdurb", "Burzlug", "Ulgrakh", "Krimpgûl", "Morbagh",
                       "Shakhgor", "Gorgashûn", "Snagdûrz", "Grishnar", "Durbûk", "Ishgûl", "Nakhrûz", "Gulbrash",
                       "Skarbûr", "Zogrûk", "Thrakdush", "Mozgrûl", "Kûrbagh", "Cold-Teeth", "Gnawbone", "Rustspike",
                       "Bleakfang", "Crowpicker", "Skullcairn", "Blackwater Pits", "Ratsnout", "Gallows Hill", "Splitrock", "Grimtooth Den")
                .nameStarts("Ghash", "Burz", "Krimp", "Snag", "Lug", "Gor", "Shakh", "Durb", "Ish", "Gol",
                            "Grish", "Mor", "Skar", "Zog", "Thrak", "Moz", "Kûr", "Nakh", "Ulg", "Gul")
                .nameEnds("nakh", "gûl", "dush", "ûk", "bagh", "rûn", "grûz", "dum", "lug", "rakh",
                          "gash", "dûrz", "nar", "bûr", "gor", "ish", "rûk", "mog", "zug", "shûn")
                .resident("lord", 1)
                .resident("hunter", 2)
                .resident("guard", 3)
                .resident("villager", 2)
                .build();
    }

    private static SettlementType gundabadWatchTower() {
        return type(MiddleEarth.id("hobgoblin_tribes.gundabad"), MiddleEarth.id("gundabad_watch_tower"))
                .outpost()
                .resident("guard", 2)
                .build();
    }

    private static SettlementType longbeardsHall() {
        return type(MiddleEarth.id("longbeards.erebor"), MiddleEarth.id("longbeards_hall"), MiddleEarth.id("longbeards_hold"),
                MiddleEarth.id("longbeards_deep"))
                .stages("camp", "delving", "hall", "hold", "deep")
                .steward("lord")
                .names("Kibilnâr", "Narukhaz", "Felakgund", "Khelekbund", "Azanzirak", "Tarakdûm", "Gabilnâla", "Sigingund",
                       "Barazdûm", "Zigilnâla", "Khazadgund", "Narzâram", "Kheledûm", "Gabilzigil", "Tarakbund", "Uzbadgâl",
                       "Mahalnâr", "Sharbund", "Dûmnâla", "Khulzâram", "Azgundbar", "Bizarbund", "Ragnâla", "Inbardûm",
                       "Kibilgund", "Felakdûm", "Greyhammer", "Ironmere", "Stonebeard", "Brightforge", "Anvilmere", "Coldseam",
                       "Hammerfell", "Blackvein", "Copperhollow", "Lanterncrag", "Frostgate", "Silverthread", "Oldstone", "Emberhearth")
                .nameStarts("Kibil", "Zigil", "Baraz", "Khazad", "Gabil", "Kheled", "Felak", "Tarak", "Uzbad", "Narag",
                            "Khelek", "Azan", "Bizar", "Mahal", "Inbar", "Sigin", "Khul", "Ragan", "Galab", "Zirak")
                .nameEnds("dûm", "nâla", "gund", "bund", "zâram", "nâr", "gâl", "bar", "kâl", "zirak",
                          "khel", "ûr", "abad", "ruk", "thâl", "mek", "nûl", "gathol", "zâr", "inbar")
                .resident("lord", 1)
                .resident("smith", 1)
                .resident("miner", 2)
                .resident("guard", 2)
                .resident("villager", 2)
                .stageBeds(0, 8, 16, 28, 44)
                .structureStage(MiddleEarth.id("longbeards_hold"), 3)
                .structureStage(MiddleEarth.id("longbeards_deep"), 4)
                .stage(new Staffing()
                        .staff("lord", 1)
                        .staff("guard", 2)
                        .tiered("miner", 2, 100, 0, 0, 0)
                        .tiered("woodcutter", 1, 100, 0, 0, 0)
                        .tiered("hunter", 2, 100, 0, 0, 0)
                        .staff("villager", 2)
                        .tiered("cook", 1, 100, 0, 0, 0))
                .stage(new Staffing()
                        .staff("lord", 1)
                        .staff("guard", 3)
                        .tiered("miner", 3, 60, 40, 0, 0)
                        .tiered("woodcutter", 2, 70, 30, 0, 0)
                        .tiered("hunter", 2, 70, 30, 0, 0)
                        .herd("herdsman", "goats", 1, 100, 0, 0, 0)
                        .tiered("farmer", 1, 100, 0, 0, 0)
                        .staff("villager", 3)
                        .tiered("cook", 1, 60, 40, 0, 0)
                        .tiered("baker", 1, 100, 0, 0, 0)
                        .tiered("smith", 1, 0, 100, 0, 0)
                        .tiered("stonemason", 1, 100, 0, 0, 0))
                .stage(new Staffing()
                        .staff("lord", 1)
                        .staff("quartermaster", 1)
                        .staff("guard", 5)
                        .tiered("miner", 5, 30, 50, 20, 0)
                        .tiered("delver", 1, 0, 100, 0, 0)
                        .tiered("woodcutter", 2, 50, 50, 0, 0)
                        .tiered("hunter", 3, 50, 50, 0, 0)
                        .herd("herdsman", "goats", 2, 60, 40, 0, 0)
                        .tiered("farmer", 1, 60, 40, 0, 0)
                        .tiered("fisher", 1, 100, 0, 0, 0)
                        .staff("villager", 4)
                        .tiered("cook", 2, 30, 50, 20, 0)
                        .tiered("baker", 1, 60, 40, 0, 0)
                        .tiered("butcher", 1, 60, 40, 0, 0)
                        .tiered("collier", 1, 100, 0, 0, 0)
                        .tiered("smith", 2, 40, 40, 20, 0)
                        .tiered("weaponsmith", 1, 0, 100, 0, 0)
                        .tiered("armourer", 1, 0, 100, 0, 0)
                        .tiered("stonemason", 2, 50, 50, 0, 0)
                        .tiered("builder", 1, 60, 40, 0, 0)
                        .tiered("brewer", 1, 60, 40, 0, 0)
                        .tiered("woodworker", 1, 100, 0, 0, 0)
                        .tiered("innkeeper", 1, 100, 0, 0, 0)
                        .tiered("potter", 1, 100, 0, 0, 0)
                        .tiered("goat_master", 1, 60, 40, 0, 0))
                .stage(new Staffing()
                        .staff("lord", 1)
                        .staff("quartermaster", 1)
                        .staff("treasurer", 1)
                        .staff("guard", 8)
                        .tiered("miner", 6, 20, 40, 30, 10)
                        .tiered("delver", 2, 0, 50, 50, 0)
                        .tiered("woodcutter", 3, 40, 60, 0, 0)
                        .tiered("hunter", 3, 40, 60, 0, 0)
                        .herd("herdsman", "goats", 2, 30, 50, 20, 0)
                        .tiered("farmer", 2, 40, 60, 0, 0)
                        .tiered("fisher", 1, 60, 40, 0, 0)
                        .staff("villager", 5)
                        .tiered("cook", 2, 20, 50, 30, 0)
                        .tiered("baker", 2, 40, 60, 0, 0)
                        .tiered("butcher", 1, 30, 50, 20, 0)
                        .tiered("collier", 1, 50, 50, 0, 0)
                        .tiered("smith", 3, 20, 40, 30, 10)
                        .tiered("weaponsmith", 2, 30, 50, 20, 0)
                        .tiered("armourer", 2, 30, 50, 20, 0)
                        .tiered("light_master", 1, 0, 100, 0, 0)
                        .tiered("stonemason", 2, 20, 50, 30, 0)
                        .tiered("builder", 1, 30, 50, 20, 0)
                        .tiered("brewer", 2, 30, 50, 20, 0)
                        .tiered("woodworker", 1, 50, 50, 0, 0)
                        .tiered("bowyer", 1, 100, 0, 0, 0)
                        .tiered("innkeeper", 1, 40, 60, 0, 0)
                        .tiered("potter", 1, 60, 40, 0, 0)
                        .tiered("jeweller", 1, 0, 100, 0, 0)
                        .tiered("fine_smith", 1, 0, 100, 0, 0)
                        .tiered("tanner", 1, 50, 50, 0, 0)
                        .tiered("weaver", 1, 50, 50, 0, 0)
                        .tiered("merchant", 1, 40, 60, 0, 0)
                        .tiered("goat_master", 1, 30, 50, 20, 0))
                .stage(new Staffing()
                        .staff("lord", 1)
                        .staff("quartermaster", 1)
                        .staff("treasurer", 1)
                        .staff("guard", 12)
                        .tiered("miner", 8, 10, 30, 40, 20)
                        .tiered("delver", 3, 0, 20, 50, 30)
                        .tiered("woodcutter", 3, 20, 50, 25, 5)
                        .tiered("hunter", 4, 20, 50, 25, 5)
                        .herd("herdsman", "goats", 3, 20, 50, 30, 0)
                        .tiered("farmer", 2, 20, 50, 25, 5)
                        .tiered("fisher", 2, 40, 60, 0, 0)
                        .staff("villager", 6)
                        .tiered("cook", 3, 10, 40, 50, 0)
                        .tiered("baker", 2, 30, 70, 0, 0)
                        .tiered("butcher", 2, 20, 40, 30, 10)
                        .tiered("collier", 2, 30, 50, 20, 0)
                        .tiered("smith", 4, 10, 30, 40, 20)
                        .tiered("weaponsmith", 3, 10, 40, 30, 20)
                        .tiered("armourer", 3, 10, 40, 30, 20)
                        .tiered("light_master", 1, 0, 40, 40, 20)
                        .tiered("stonemason", 3, 10, 30, 40, 20)
                        .tiered("builder", 2, 10, 40, 30, 20)
                        .tiered("brewer", 2, 10, 40, 30, 20)
                        .tiered("woodworker", 2, 30, 40, 30, 0)
                        .tiered("bowyer", 1, 50, 50, 0, 0)
                        .tiered("innkeeper", 1, 20, 50, 30, 0)
                        .tiered("potter", 1, 40, 60, 0, 0)
                        .tiered("jeweller", 2, 0, 40, 40, 20)
                        .tiered("fine_smith", 1, 0, 40, 40, 20)
                        .tiered("tanner", 1, 30, 50, 20, 0)
                        .tiered("weaver", 1, 30, 70, 0, 0)
                        .tiered("merchant", 2, 20, 50, 30, 0)
                        .tiered("goat_master", 1, 10, 40, 30, 20))
                .tierCap("cook", NpcTier.JOURNEYMAN)
                .tierCap("baker", NpcTier.APPRENTICE)
                .tierCap("woodworker", NpcTier.JOURNEYMAN)
                .tierCap("bowyer", NpcTier.JOURNEYMAN)
                .tierCap("innkeeper", NpcTier.JOURNEYMAN)
                .tierCap("potter", NpcTier.APPRENTICE)
                .tierCap("tanner", NpcTier.JOURNEYMAN)
                .tierCap("weaver", NpcTier.APPRENTICE)
                .tierCap("merchant", NpcTier.JOURNEYMAN)
                .needs(new Needs().goods("food", 11).goods("fuel", 1))
                .needs(new Needs().goods("food", 20).goods("fuel", 3).goods("timber", 2).goods("stone", 4))
                .needs(new Needs().goods("food", 43).goods("fuel", 8).goods("timber", 4).goods("stone", 8))
                .needs(new Needs().goods("food", 64).goods("fuel", 15).goods("timber", 6).goods("stone", 12))
                .needs(new Needs().goods("food", 86).goods("fuel", 19).goods("timber", 8).goods("stone", 16))
                .output("brewer", "brewer_longbeard")
                .build();
    }

    private static SettlementType longbeardsWatchTower() {
        return type(MiddleEarth.id("longbeards.erebor"), MiddleEarth.id("longbeards_watch_tower"))
                .outpost()
                .resident("guard", 2)
                .build();
    }

    private static Builder type(Identifier faction, Identifier... structures) {
        return new Builder(faction, List.of(structures));
    }

    private static final class Builder {
        private final Identifier faction;
        private final List<Identifier> structures;
        private SettlementType.Kind kind = SettlementType.Kind.SETTLEMENT;
        private List<String> stages = List.of();
        private Optional<String> steward = Optional.empty();
        private List<String> names = List.of();
        private List<String> nameStarts = List.of();
        private List<String> nameEnds = List.of();
        private final Map<String, Integer> residents = new LinkedHashMap<>();
        private List<Integer> stageBeds = List.of();
        private final Map<Identifier, Integer> structureStages = new LinkedHashMap<>();
        private final List<Map<String, SettlementType.Staff>> staffing = new ArrayList<>();
        private final Map<String, NpcTier> tierCaps = new LinkedHashMap<>();
        private final List<Map<Identifier, Integer>> needs = new ArrayList<>();
        private final Map<String, String> outputs = new LinkedHashMap<>();

        private Builder(Identifier faction, List<Identifier> structures) {
            this.faction = faction;
            this.structures = structures;
        }

        Builder outpost() {
            kind = SettlementType.Kind.OUTPOST;
            return this;
        }

        Builder stages(String... stages) {
            this.stages = List.of(stages);
            return this;
        }

        Builder steward(String steward) {
            this.steward = Optional.of(steward);
            return this;
        }

        Builder names(String... names) {
            this.names = List.of(names);
            return this;
        }

        Builder nameStarts(String... starts) {
            this.nameStarts = List.of(starts);
            return this;
        }

        Builder nameEnds(String... ends) {
            this.nameEnds = List.of(ends);
            return this;
        }

        Builder resident(String job, int count) {
            residents.put(job, count);
            return this;
        }

        Builder stageBeds(int... beds) {
            this.stageBeds = Arrays.stream(beds).boxed().toList();
            return this;
        }

        Builder structureStage(Identifier structure, int stage) {
            structureStages.put(structure, stage);
            return this;
        }

        Builder stage(Staffing staff) {
            staffing.add(staff.staff);
            return this;
        }

        Builder tierCap(String job, NpcTier cap) {
            tierCaps.put(job, cap);
            return this;
        }

        Builder needs(Needs stage) {
            needs.add(stage.goods);
            return this;
        }

        Builder output(String job, String jobOutput) {
            outputs.put(job, jobOutput);
            return this;
        }

        SettlementType build() {
            SettlementType.NameParts parts = nameStarts.isEmpty() ? SettlementType.NameParts.NONE
                    : new SettlementType.NameParts(nameStarts, nameEnds);
            return new SettlementType(faction, kind, structures, stages, steward, names, parts, residents, stageBeds, structureStages,
                    staffing, tierCaps, needs, outputs);
        }
    }

    // One stage's places by job: a bare count is all Novices, otherwise the Novice to Master odds follow
    private static final class Staffing {
        private final Map<String, SettlementType.Staff> staff = new LinkedHashMap<>();

        Staffing staff(String job, int count) {
            staff.put(job, SettlementType.Staff.of(count));
            return this;
        }

        Staffing tiered(String job, int count, int... tiers) {
            staff.put(job, new SettlementType.Staff(count, Arrays.stream(tiers).boxed().toList(), Optional.empty()));
            return this;
        }

        Staffing herd(String job, String herd, int count, int... tiers) {
            staff.put(job, new SettlementType.Staff(count, Arrays.stream(tiers).boxed().toList(), Optional.of(herd)));
            return this;
        }
    }

    // One stage's daily use of each goods tag
    private static final class Needs {
        private final Map<Identifier, Integer> goods = new LinkedHashMap<>();

        Needs goods(String tag, int amount) {
            goods.put(MiddleEarth.id("goods/" + tag), amount);
            return this;
        }
    }
}
