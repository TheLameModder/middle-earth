package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.world.settlement.JobOutput;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.ResourceItemsME;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** What one resident of each job makes in a day while their settlement is unloaded, and its worth in copper. */
public final class JobOutputEntries {
    private static final int BREWER_VALUE = 6;
    private static final Identifier RAW_MEAT = Identifier.of("c", "foods/raw_meat");
    private static final Identifier RAW_FISH = Identifier.of("c", "foods/raw_fish");
    private static final Identifier VEGETABLES = Identifier.of("c", "foods/vegetable");
    private static final Identifier WHEAT = Identifier.of("c", "crops/wheat");
    // Stews and roasts stretch what comes in: 4 raw make 8 meals
    private static final JobOutput.Use COOK_USES = new JobOutput.Use(List.of(RAW_MEAT, RAW_FISH, VEGETABLES), 4);
    private static final JobOutput.Use BAKER_USES = new JobOutput.Use(List.of(WHEAT), 6);

    private JobOutputEntries() {}

    public static Map<Identifier, JobOutput> entries() {
        Map<Identifier, JobOutput> jobs = new LinkedHashMap<>();
        crafts(jobs);
        food(jobs);
        gathering(jobs);
        jobs.put(MiddleEarth.id("brewer"), brewed(List.of(brew("stout", 3, 2)), List.of()));
        jobs.put(MiddleEarth.id("brewer_longbeard"), brewed(List.of(brew("stout", 3, 2)),
                List.of(named(brew("malt_whisky", 12, 1), "Erebor Smoked Malt"))));
        return jobs;
    }

    // Jobs whose day is paid in copper alone, or in goods made at a work site
    private static void crafts(Map<Identifier, JobOutput> jobs) {
        valueOnly(jobs, "armourer", 12);
        valueOnly(jobs, "fine_smith", 12);
        valueOnly(jobs, "goat_master", 6);
        valueOnly(jobs, "innkeeper", 6);
        valueOnly(jobs, "jeweller", 10);
        valueOnly(jobs, "merchant", 8);
        valueOnly(jobs, "quartermaster", 4);
        valueOnly(jobs, "treasurer", 4);
        valueOnly(jobs, "villager", 3);
        valueOnly(jobs, "weaponsmith", 12);
        jobs.put(MiddleEarth.id("bowyer"), mastered(goods(Items.ARROW, 8), goods(Items.BOW, 1), 6));
        jobs.put(MiddleEarth.id("light_master"), mastered(goods(DecorativeBlockRegistryME.SCONCE, 1),
                goods(DecorativeBlockRegistryME.DWARVEN_LANTERN, 1), 10));
        job(jobs, "potter", 4, goods(Items.CLAY_BALL, 4));
        job(jobs, "smith", 10, goods(Items.IRON_NUGGET, 4));
        job(jobs, "stonemason", 6, goods(Items.STONE_BRICKS, 8));
        job(jobs, "tanner", 6, goods(Items.LEATHER, 2));
        job(jobs, "weaver", 5, goods(Items.STRING, 2).and(Items.WHITE_WOOL, 1));
        job(jobs, "woodworker", 6, goods(Items.OAK_PLANKS, 6));
    }

    private static void food(Map<Identifier, JobOutput> jobs) {
        converter(jobs, "baker", 6, goods(Items.BREAD, 6), BAKER_USES);
        job(jobs, "beekeeper", 5, goods(Items.HONEY_BOTTLE, 1).and(Items.HONEYCOMB, 1));
        jobs.put(MiddleEarth.id("butcher"), new JobOutput(goods(Items.MUTTON, 5).and(Items.LEATHER, 2).items, 6, JobOutput.DEFAULT_SCALE,
                Map.of(), List.of(), List.of(), List.of(), true));
        converter(jobs, "cook", 6, goods(Items.COOKED_MUTTON, 8), COOK_USES);
        job(jobs, "farmer", 5, goods(Items.POTATO, 2).and(Items.CARROT, 2).and(Items.WHEAT, 2));
        job(jobs, "fisher", 4, goods(Items.COD, 3));
        job(jobs, "herdsman", 5, goods(Items.BEEF, 2).and(Items.LEATHER, 1));
        job(jobs, "herdsman_goats", 4, goods(Items.LEATHER, 1).and(Items.MUTTON, 1));
        job(jobs, "herdsman_pigs", 4, goods(Items.PORKCHOP, 3));
        job(jobs, "hunter", 5, goods(Items.MUTTON, 2).and(Items.RABBIT, 1).and(Items.LEATHER, 1));
    }

    private static void gathering(Map<Identifier, JobOutput> jobs) {
        job(jobs, "collier", 5, goods(Items.CHARCOAL, 6));
        jobs.put(MiddleEarth.id("delver"), mastered(goods(ResourceItemsME.RAW_SILVER, 1).and(ResourceItemsME.RAW_TIN, 1)
                .and(Items.COAL, 1).and(Items.COBBLESTONE, 4), goods(ResourceItemsME.RAW_BERYL, 1), 10));
        job(jobs, "miner", 6, goods(Items.COBBLESTONE, 8).and(Items.RAW_IRON, 1).and(Items.COAL, 2));
        job(jobs, "woodcutter", 4, goods(Items.OAK_LOG, 6));
    }

    private static void valueOnly(Map<Identifier, JobOutput> jobs, String job, int value) {
        jobs.put(MiddleEarth.id(job), new JobOutput(Map.of(), value));
    }

    private static void job(Map<Identifier, JobOutput> jobs, String job, int value, Goods goods) {
        jobs.put(MiddleEarth.id(job), new JobOutput(goods.items, value));
    }

    private static void converter(Map<Identifier, JobOutput> jobs, String job, int value, Goods goods, JobOutput.Use uses) {
        jobs.put(MiddleEarth.id(job), new JobOutput(goods.items, value, JobOutput.DEFAULT_SCALE, Map.of(), List.of(), List.of(),
                List.of(uses), false));
    }

    private static JobOutput mastered(Goods goods, Goods masterGoods, int value) {
        return new JobOutput(goods.items, value, JobOutput.DEFAULT_SCALE, masterGoods.items);
    }

    private static JobOutput brewed(List<ItemStack> stacks, List<ItemStack> masterStacks) {
        return new JobOutput(Map.of(), BREWER_VALUE, JobOutput.DEFAULT_SCALE, Map.of(), stacks, masterStacks);
    }

    private static Goods goods(ItemConvertible item, int count) {
        return new Goods().and(item, count);
    }

    // A day's goods by item, in the order written
    private static final class Goods {
        private final Map<Identifier, Integer> items = new LinkedHashMap<>();

        Goods and(ItemConvertible item, int count) {
            items.put(Registries.ITEM.getId(item.asItem()), count);
            return this;
        }
    }

    private static ItemStack brew(String brew, int age, int count) {
        ItemStack stack = new ItemStack(BrewItems.WIDE_BOTTLE, count);
        stack.set(DataComponentTypesME.BREW, new BrewContents(MiddleEarth.id(brew), age, Optional.empty(), Optional.empty(), Optional.empty()));
        return stack;
    }

    private static ItemStack named(ItemStack stack, String name) {
        BrewContents brew = stack.get(DataComponentTypesME.BREW);
        stack.set(DataComponentTypesME.BREW, new BrewContents(brew.brew(), brew.age(), Optional.of(name), Optional.empty(), Optional.empty()));
        return stack;
    }
}
