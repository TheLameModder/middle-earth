package net.sevenstars.middleearth.features.drinks.datagen;

import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.drinks.Drinks;
import net.sevenstars.middleearth.features.drinks.NamedBrew;
import net.sevenstars.middleearth.features.npcs.jobs.NpcJob;
import net.sevenstars.middleearth.features.npcs.jobs.NpcJobs;

import java.util.Arrays;
import java.util.List;

/**
 * Datagen: the named brews, a brew as a known house or region makes it (Green Dragon Ale is a Shire ale). Each
 * names the brew it is, who makes it and the job that sells it; factions or biomes say where it is found, and
 * grades how many of its aged grades carry the name.
 */
public final class NamedBrewContent {
    // a named brew names its plain grade only, unless it says more
    private static final int ONE_GRADE = 1;

    private NamedBrewContent() {
    }

    public static void bootstrap(Registerable<NamedBrew> context) {
        namedBrews(context);
    }

    // Every named brew, by its id.
    private static void namedBrews(Registerable<NamedBrew> context) {
        named(context, "bree_apple_brandy", "apple_brandy", "Bree Apple Brandy", "Bree brewers", NpcJobs.BREWER)
            .factions("bree").grades(2).register();
        named(context, "corsair_black_rum", "cane_rum", "Corsair Black Rum", "brewers and traders of Umbar",
            NpcJobs.BREWER)
            .biomes("umbar", "umbar_woods").grades(2).register();
        named(context, "dorwinion_brandy", "grape_brandy", "Dorwinion Brandy", "brewers of Dorwinion", NpcJobs.BREWER)
            .biomes("dorwinion", "dorwinion_hills", "dorwinion_lavender_field").grades(2).register();
        named(context, "erebor_smoked_malt", "malt_whisky", "Erebor Smoked Malt",
            "dwarf brewers of the Lonely Mountain", NpcJobs.BREWER)
            .biomes("lonely_mountain", "lonely_mountain_base", "lonely_mountain_foothills", "lonely_mountain_peaks",
            "lonely_mountain_taiga")
            .grades(2).register();
        named(context, "ered_luin_black_ale", "stout", "Ered Luin Black Ale", "dwarf brewers of the Blue Mountains",
            NpcJobs.BREWER)
            .biomes("blue_mountains", "blue_mountains_base", "blue_mountains_foothills", "blue_mountains_high_lands",
            "blue_mountains_peaks", "blue_mountains_woods")
            .register();
        named(context, "ered_luin_malt", "malt_whisky", "Ered Luin Malt", "dwarf brewers of the Blue Mountains",
            NpcJobs.BREWER)
            .biomes("blue_mountains", "blue_mountains_base", "blue_mountains_foothills", "blue_mountains_high_lands",
            "blue_mountains_peaks", "blue_mountains_woods")
            .grades(2).register();
        named(context, "esgaroth_trade_wine", "red_wine", "Esgaroth Trade Wine", "brewers of Dale and the Long Lake",
            NpcJobs.BREWER)
            .biomes("dale", "dale_city", "dale_forest", "dale_meadow", "dale_riverside", "long_lake",
            "long_lake_shores")
            .register();
        named(context, "green_dragon_ale", "shire_ale", "Green Dragon Ale", "Shire innkeepers", NpcJobs.INNKEEPER)
            .factions("shire", "hobbit").register();
        named(context, "harad_date_spirit", "date_spirit", "Harad Date Spirit", "brewers of Harad", NpcJobs.BREWER)
            .biomes("harad", "harad_desert", "harad_great_dunes", "harad_oasis", "harad_stone_badlands", "harad_woods")
            .grades(2).register();
        named(context, "ironfoot_whisky", "malt_whisky", "Ironfoot Whisky", "dwarf brewers of the Iron Hills",
            NpcJobs.BREWER)
            .biomes("iron_hills", "iron_hills_base", "iron_hills_frontier", "iron_hills_peaks").grades(2).register();
        named(context, "ithilien_white", "white_wine", "Ithilien White", "brewers in Ithilien", NpcJobs.BREWER)
            .biomes("ithilien", "ithilien_glade", "ithilien_wastes", "ithilien_wastes_glade").register();
        named(context, "lebennin_brandy", "grape_brandy", "Lebennin Brandy", "brewers of Lebennin", NpcJobs.BREWER)
            .biomes("lebennin", "lebennin_hills", "lebennin_shores").grades(2).register();
        named(context, "old_winyards", "red_wine", "Old Winyards", "Shire brewers", NpcJobs.BREWER)
            .factions("shire", "hobbit").grades(2).register();
        named(context, "prancing_pony_best", "bree_beer", "Prancing Pony Best", "Bree innkeepers", NpcJobs.INNKEEPER)
            .factions("bree").register();
        named(context, "rhun_millet_spirit", "millet_spirit", "Rhûn Millet Spirit", "brewers of Rhûn", NpcJobs.BREWER)
            .factions("rhun", "easterling").grades(2).register();
        named(context, "sour_mares_milk", "milk", "Sour Mare's Milk", "brewers of Rhûn", NpcJobs.BREWER)
            .factions("rhun", "easterling").register();
        named(context, "southfarthing_apple_brandy", "apple_brandy", "Southfarthing Apple Brandy", "Shire brewers",
            NpcJobs.BREWER)
            .factions("shire", "hobbit").grades(2).register();
    }

    private static Named named(Registerable<NamedBrew> context, String id, String brew, String name, String madeBy,
                               RegistryKey<NpcJob> job) {
        return new Named(context, id, MiddleEarth.id(brew), name, madeBy, job.getValue());
    }

    // one named brew, with where it is made and how many grades it shows
    private static final class Named {
        private final Registerable<NamedBrew> context;
        private final String id;
        private final Identifier brew;
        private final String name;
        private final String madeBy;
        private final Identifier job;
        private List<String> factions = List.of();
        private List<Identifier> biomes = List.of();
        private int grades = ONE_GRADE;

        Named(Registerable<NamedBrew> context, String id, Identifier brew, String name, String madeBy, Identifier job) {
            this.context = context;
            this.id = id;
            this.brew = brew;
            this.name = name;
            this.madeBy = madeBy;
            this.job = job;
        }

        Named factions(String... factions) {
            this.factions = List.of(factions);
            return this;
        }

        // by biome name in the mod's namespace, as the brew's region is mapped
        Named biomes(String... biomes) {
            this.biomes = Arrays.stream(biomes).map(MiddleEarth::id).toList();
            return this;
        }

        Named grades(int grades) {
            this.grades = grades;
            return this;
        }

        void register() {
            context.register(RegistryKey.of(Drinks.NAMED_BREW, MiddleEarth.id(id)),
                new NamedBrew(brew, name, madeBy, job, factions, biomes, grades));
        }
    }
}
