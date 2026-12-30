package net.sevenstars.middleearth.datageneration.providers.tags;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagProvider;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.curing.DryingClimate;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.generation.biomes.surface.BiomeSourceME;
import net.sevenstars.middleearth.features.generation.caves.LongbeardMineDressProcessor;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.TreeFelling;
import net.sevenstars.middleearth.features.generation.worldfeatures.underground.gems.GemOreFeatureRegistryME;
import net.sevenstars.middleearth.features.wildlife.animals.TruffleGround;

import java.util.concurrent.CompletableFuture;

import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.*;

/**
 * The biome tags that single features read: drying, gem regions, wild oats, felling, regional mine stone, truffles
 * and river shores.
 * Kept apart from BiomeTagProvider, which writes the biome-type tags.
 */
public class FeatureBiomeTagProvider extends FabricTagProvider<Biome> {
    // still a hand-written file, so it goes in without the builder's check
    private static final TagKey<Biome> IS_MORDOR = TagKey.of(RegistryKeys.BIOME, MiddleEarth.id("is_mordor"));

    public FeatureBiomeTagProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registriesFuture) {
        super(output, RegistryKeys.BIOME, registriesFuture);
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup lookup) {
        // marshes and swamps, where drying racks work slower
        builder(DryingClimate.DAMP)
                .add(DEAD_MARSHES, DEAD_MARSHES_WATER, ETHIR_ANDUIN, ETHIR_ANDUIN_RIVER_DELTA, LONG_MARSHES, MARSH_RIVER, MIRKWOOD_MARSHES,
                MIRKWOOD_SWAMP, NINDALF, NORTHERN_MIRKWOOD_MARSHES, NORTHERN_MIRKWOOD_SWAMP);
        // the regions that gem ores are bound to
        builder(GemOreFeatureRegistryME.regionTag("dwarves"))
                .add(LONELY_MOUNTAIN, LONELY_MOUNTAIN_BASE, LONELY_MOUNTAIN_FOOTHILLS, LONELY_MOUNTAIN_PEAKS, LONELY_MOUNTAIN_TAIGA, IRON_HILLS,
                IRON_HILLS_BASE, IRON_HILLS_PLAINS, IRON_HILLS_PEAKS, IRON_FOOTHILLS, BLUE_MOUNTAINS, BLUE_MOUNTAINS_BASE,
                BLUE_MOUNTAINS_FOOTHILLS, BLUE_MOUNTAINS_HIGH_LANDS, BLUE_MOUNTAINS_PEAKS, BLUE_MOUNTAINS_WOODS, CARADHRAS, CARADHRAS_BASE,
                CARADHRAS_PEAKS, CELEBDIL, CELEBDIL_BASE, CELEBDIL_PEAKS, FANUIDHOL, FANUIDHOL_BASE, FANUIDHOL_PEAKS, GREY_MOUNTAINS,
                GREY_MOUNTAINS_BASE, GREY_MOUNTAINS_PEAKS);
        builder(GemOreFeatureRegistryME.regionTag("elves"))
                .add(LOTHLORIEN, LOTHLORIEN_BLOSSOM, LOTHLORIEN_GLADE, LORIEN_EDGE, WOODLAND_REALM, WOODLAND_GLADE, WOODLAND_HILLS,
                WOODLAND_FOOTHILLS, LINDON, LINDON_FOREST, LINDON_HIDDEN_BLOSSOM, LINDON_MEADOW, LINDON_SHORES, LINDON_SHORES_CLIFFS,
                EREGION, EREGION_FOREST, EREGION_GLADE);
        builder(GemOreFeatureRegistryME.regionTag("men"))
                .add(ANORIEN, ANORIEN_FOOTHILLS, ANORIEN_RIVERSIDE, LEBENNIN, LEBENNIN_HILLS, LEBENNIN_SHORES, LOSSARNACH,
                LOSSARNACH_CHERRY_BLOSSOM, LOSSARNACH_VALLEY, LOSSARNACH_VALLEY_GREEN, LOSSARNACH_VALLEY_ORANGE, LOSSARNACH_VALLEY_RED,
                LOSSARNACH_VALLEY_YELLOW, PELENNOR_FIELDS, PELENNOR_WHEAT_FIELD, LAMEDON, LAMEDON_HILLS, BLACKROOT_VALE, BLACKROOT_FOREST,
                BELFALAS, BELFALAS_BEACH, BELFALAS_FOREST, BELFALAS_HILLS, GONDOR, GONDOR_FOREST, GONDOR_HILL, OLD_ARTHEDAIN,
                OLD_ARTHEDAIN_FOOTHILL, OLD_ARTHEDAIN_FOREST, OLD_ARTHEDAIN_MEADOW, OLD_CARDOLAN, OLD_CARDOLAN_FOREST, OLD_CARDOLAN_HILL,
                OLD_RHUDAUR, OLD_RHUDAUR_FOREST, OLD_RHUDAUR_HILL, NORTH_DOWNS, ROHAN, ROHAN_FIELD, ROHAN_FOREST, DALE, DALE_CITY,
                DALE_FOREST, DALE_MEADOW, DALE_RIVERSIDE, LONG_LAKE, LONG_LAKE_SHORES, ANDUIN_VALES, ANDUIN_VALES_FOREST, EASTERN_RHOVANION,
                EASTERN_RHOVANION_FOREST, NORTHERN_RHOVANION_FOREST, NORTHERN_RHOVANION_HILLS, SOUTHEAST_RHOVANION,
                SOUTHEAST_RHOVANION_FIELD);
        builder(GemOreFeatureRegistryME.regionTag("morgul")).forceAddTag(IS_MORDOR)
                .add(NURN, EASTERN_NURN, NURN_EDGE, NURN_EDGE_WOODS, NURN_FOREST, NURN_HILL, NURN_RIVER, NURN_SEA, MOUNT_DOOM, MOUNT_DOOM_PIT);
        builder(GemOreFeatureRegistryME.regionTag("morgul_north"))
                .add(DOL_GULDUR, DOL_GULDUR_HILL, MOUNT_GUNDABAD, MOUNT_GUNDABAD_BASE, MOUNT_GUNDABAD_PEAKS, GUNDABAD_PLAINS, GUNDABAD_WOODS,
                OLD_ANGMAR, OLD_ANGMAR_COLD_HILL, OLD_ANGMAR_FOREST, OLD_ANGMAR_FROZEN_HILL);
        // the cool, wet north where wild oats grow
        builder(DishIngredients.HAS_WILD_OATS)
                .add(SHIRE, SHIRE_HILLS, SHIRE_EDGE, BARROW_DOWNS, THE_WHITE_DOWNS, NORTH_DOWNS, OLD_ARTHEDAIN_MEADOW, OLD_CARDOLAN,
                OLD_RHUDAUR_HILL, DALE, DALE_MEADOW, IRON_HILLS_PLAINS, IRON_FOOTHILLS);
        // where woodcutters fell nothing
        builder(TreeFelling.NO_FELLING)
                .add(FANGORN, FANGORN_FOOTHILLS, LOTHLORIEN, LOTHLORIEN_BLOSSOM, LOTHLORIEN_GLADE, LORIEN_EDGE, THE_OLD_FOREST);
        // where the Longbeard mines are dressed in ironstone
        builder(LongbeardMineDressProcessor.Family.IRON_HILLS)
                .add(IRON_HILLS_PLAINS, IRON_HILLS_BASE, IRON_HILLS, IRON_HILLS_PEAKS);
        // where truffles can be dug near truffle trees
        builder(TruffleGround.BIOMES)
                .add(IRON_HILLS_PLAINS, IRON_HILLS_BASE, IRON_HILLS, LONELY_MOUNTAIN_FOOTHILLS, LONELY_MOUNTAIN_BASE, LONELY_MOUNTAIN,
                LONELY_MOUNTAIN_TAIGA);
        // painted shores that a widened river's dry banks take over
        builder(BiomeSourceME.RIVER_SHORES)
                .add(ANORIEN_RIVERSIDE, BELFALAS_BEACH, CORSAIR_COASTS, DALE_RIVERSIDE, LEBENNIN_SHORES, LINDON_SHORES, LINDON_SHORES_CLIFFS,
                LONG_LAKE_SHORES, NEN_HITHOEL_SHORES, OCEAN_COAST, SARN_GEBIR_SHORES, WESTERN_SHORES);
    }

    @Override
    public String getName() {
        return "Feature biome tags";
    }
}
