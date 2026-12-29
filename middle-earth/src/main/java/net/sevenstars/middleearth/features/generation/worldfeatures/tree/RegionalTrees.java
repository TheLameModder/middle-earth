package net.sevenstars.middleearth.features.generation.worldfeatures.tree;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.collection.WeightedPool;
import net.minecraft.util.math.intprovider.ConstantIntProvider;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.minecraft.world.gen.feature.TreeFeatureConfig;
import net.minecraft.world.gen.feature.VegetationPlacedFeatures;
import net.minecraft.world.gen.feature.size.TwoLayersFeatureSize;
import net.minecraft.world.gen.foliage.BushFoliagePlacer;
import net.minecraft.world.gen.placementmodifier.PlacementModifier;
import net.minecraft.world.gen.stateprovider.BlockStateProvider;
import net.minecraft.world.gen.stateprovider.WeightedBlockStateProvider;
import net.minecraft.world.gen.trunk.StraightTrunkPlacer;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.features.building.WoodBlockSetRegistryME;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.foliages.ClusterFoliagePlacer;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.foliages.SpireFoliagePlacer;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.trunks.BroadleafTrunkPlacer;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.trunks.ConiferTrunkPlacer;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.trunks.RodTrunkPlacer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import static net.sevenstars.middleearth.features.generation.worldfeatures.tree.TreeConfiguredFeatureRegistryME.growth;
import static net.sevenstars.middleearth.features.generation.worldfeatures.tree.TreeConfiguredFeatureRegistryME.procedural;

/**
 * Native trees added on top of each biome's own trees, by region: the juniper in its three forms (a low spreading
 * shrub, an upright column and a tall gnarled old mountain tree), every form carrying some berried sprays among the
 * plain ones (see SpiceLeavesBlock); the myrtle, a dense evergreen bush of the warm south whose crown mixes plain,
 * flowering and berried leaves (see FruitLeavesBlock); the cypress, the tall dark spire of the same south; and the
 * tamarisk, the small feathery many-stemmed tree of desert water and salt ground, whose sapling roots in sand. Where
 * each grows is the table in {@link #add}, at the strengths of {@link Strength}.
 */
public final class RegionalTrees {
    private RegionalTrees() {}

    // one berried spray in this many leaf blocks
    private static final int JUNIPER_BERRY_WEIGHT = 1, JUNIPER_PLAIN_WEIGHT = 4;
    // plain, flowering and berried leaves in a wild myrtle crown, the share the fruit trees carry
    private static final int MYRTLE_PLAIN_WEIGHT = 5, MYRTLE_FLOWERING_WEIGHT = 1, MYRTLE_BERRY_WEIGHT = 1;
    // share of the corner blocks a cypress layer fills below its taper, so the column is ragged rather than square
    private static final float CYPRESS_CORNER_CHANCE = 0.55f;
    // the lower half of a cypress trunk is bough, the upper half branch
    private static final float CYPRESS_BOUGH_SHARE = 0.5f;
    // the tamarisk branches from a block up, so its crown spreads low from a short trunk
    private static final float TAMARISK_CROWN_FLOOR = 1f;
    // wide enough against the branch growth's reach that even a straight trunk forks into a spreading crown
    private static final float TAMARISK_CROWN_RADIUS = 2.5f;

    public static final RegistryKey<ConfiguredFeature<?, ?>> JUNIPER_SHRUB_KEY = configured("juniper_shrub");
    public static final RegistryKey<ConfiguredFeature<?, ?>> JUNIPER_TREE_KEY = configured("juniper_tree");
    public static final RegistryKey<ConfiguredFeature<?, ?>> OLD_JUNIPER_TREE_KEY = configured("old_juniper_tree");
    public static final RegistryKey<ConfiguredFeature<?, ?>> MYRTLE_BUSH_KEY = configured("myrtle_bush");
    public static final RegistryKey<ConfiguredFeature<?, ?>> CYPRESS_TREE_KEY = configured("cypress_tree");
    public static final RegistryKey<ConfiguredFeature<?, ?>> TAMARISK_TREE_KEY = configured("tamarisk_tree");

    // the forms a biome can ask for, each placed only where its sapling would survive
    private enum Form {
        JUNIPER_SHRUB(JUNIPER_SHRUB_KEY, () -> NatureBlockRegistryME.JUNIPER_SAPLING),
        JUNIPER(JUNIPER_TREE_KEY, () -> NatureBlockRegistryME.JUNIPER_SAPLING),
        OLD_JUNIPER(OLD_JUNIPER_TREE_KEY, () -> NatureBlockRegistryME.JUNIPER_SAPLING),
        MYRTLE_BUSH(MYRTLE_BUSH_KEY, () -> NatureBlockRegistryME.MYRTLE_SAPLING),
        CYPRESS(CYPRESS_TREE_KEY, () -> NatureBlockRegistryME.CYPRESS_SAPLING),
        TAMARISK(TAMARISK_TREE_KEY, () -> NatureBlockRegistryME.TAMARISK_SAPLING);

        final RegistryKey<ConfiguredFeature<?, ?>> tree;
        final Supplier<Block> sapling;

        Form(RegistryKey<ConfiguredFeature<?, ?>> tree, Supplier<Block> sapling) {
            this.tree = tree;
            this.sapling = sapling;
        }
    }

    // trees per chunk for the plan's common, uncommon and rare: a fixed count plus one more at the extra chance
    private enum Strength {
        COMMON(1, 0.1f), UNCOMMON(0, 0.5f), RARE(0, 0.125f);

        final int count;
        final float extraChance;

        Strength(int count, float extraChance) {
            this.count = count;
            this.extraChance = extraChance;
        }
    }

    private record Spot(Form form, Strength strength) {
        RegistryKey<PlacedFeature> key() {
            return PLACED.get(this);
        }
    }

    private static final Map<Spot, RegistryKey<PlacedFeature>> PLACED = new LinkedHashMap<>();

    static {
        for (Form form : Form.values()) {
            for (Strength strength : Strength.values()) {
                PLACED.put(new Spot(form, strength), RegistryKey.of(RegistryKeys.PLACED_FEATURE,
                    MiddleEarth.id(strength.name().toLowerCase(Locale.ROOT) + "_" + form.name().toLowerCase(Locale.ROOT))));
            }
        }
    }

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        Block log = WoodBlockSetRegistryME.JUNIPER_SET.logBlocks.log();
        Block plain = WoodBlockSetRegistryME.JUNIPER_SET.leaves;
        List<BlockState> crown = juniperCrown(plain);

        // knee- to head-high mats of sprays on a stub of trunk
        context.register(JUNIPER_SHRUB_KEY, new ConfiguredFeature<>(Feature.TREE, new TreeFeatureConfig.Builder(
            BlockStateProvider.of(log), new StraightTrunkPlacer(1, 0, 0), juniperSprays(plain),
            new BushFoliagePlacer(ConstantIntProvider.create(2), ConstantIntProvider.create(1), 2),
            new TwoLayersFeatureSize(0, 0, 0)).build()));
        // a narrow, dense column 4-7 blocks tall, short branches close up the leader
        context.register(JUNIPER_TREE_KEY, new ConfiguredFeature<>(Feature.TREE, procedural(log,
            new ConiferTrunkPlacer(6, 1, 0, growth(0.18f, 0.55f, 3.6f, 6.5f), 0.05f, 1f, 4, 1.6f, 0.4f, 0.05f, 1, 0.3f),
            plain, columnPads(crown)).build()));
        // the old mountain juniper, 10-16 blocks: a thick, twisted, often split trunk under flat layered pads
        context.register(OLD_JUNIPER_TREE_KEY, new ConfiguredFeature<>(Feature.TREE, procedural(log,
            new BroadleafTrunkPlacer(12, 3, 0, growth(0.3f, 1.4f, 9f, 14.5f).withRoots(3, 0f), 0.45f, 0.45f, 0.7f, 5f, 4.5f, 80, 0.1f, 0.4f, 0.35f, 0f),
            plain, layeredPads(crown)).build()));

        // a dense evergreen bush 2-4 blocks tall on a stub of woody stem
        context.register(MYRTLE_BUSH_KEY, new ConfiguredFeature<>(Feature.TREE, new TreeFeatureConfig.Builder(
            BlockStateProvider.of(WoodBlockSetRegistryME.MYRTLE_SET.logBlocks.log()), new StraightTrunkPlacer(1, 1, 0), myrtleCrown(),
            new BushFoliagePlacer(ConstantIntProvider.create(2), ConstantIntProvider.create(1), 2),
            new TwoLayersFeatureSize(0, 0, 0)).build()));

        // a closed spire 3 blocks wide round a 5-11 block trunk of upright rods (bough below, branch above), thinning over two
        // leaf layers to a one-leaf point: 8-14 blocks tall
        context.register(CYPRESS_TREE_KEY, new ConfiguredFeature<>(Feature.TREE, new TreeFeatureConfig.Builder(
            BlockStateProvider.of(WoodBlockSetRegistryME.CYPRESS_SET.logBlocks.log()), new RodTrunkPlacer(5, 3, 3, CYPRESS_BOUGH_SHARE),
            BlockStateProvider.of(WoodBlockSetRegistryME.CYPRESS_SET.leaves),
            new SpireFoliagePlacer(ConstantIntProvider.create(1), ConstantIntProvider.create(0), 1, 2, 1, CYPRESS_CORNER_CHANCE),
            new TwoLayersFeatureSize(1, 0, 1)).build()));

        // a small tree 4-7 blocks tall: a short trunk that branches from a block up into leaning stems whose tips arch
        // over and droop, under an open, see-through crown wider than it is tall
        Block tamariskLeaves = WoodBlockSetRegistryME.TAMARISK_SET.leaves;
        context.register(TAMARISK_TREE_KEY, new ConfiguredFeature<>(Feature.TREE, procedural(WoodBlockSetRegistryME.TAMARISK_SET.logBlocks.log(),
            new BroadleafTrunkPlacer(4, 1, 0, growth(0.22f, 0.9f, 3.5f, 6.5f).withCrownFloor(TAMARISK_CROWN_FLOOR), 0.3f, 0.3f, 0.4f, TAMARISK_CROWN_RADIUS, 2f, 80, 0.3f, 0.6f, 0.6f, 0f),
            tamariskLeaves, airyPads(List.of(tamariskLeaves.getDefaultState()))).build()));
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        var lookup = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        for (Map.Entry<Spot, RegistryKey<PlacedFeature>> e : PLACED.entrySet()) {
            Strength strength = e.getKey().strength;
            PlacementModifier count = PlacedFeatures.createCountExtraModifier(strength.count, strength.extraChance, 1);
            context.register(e.getValue(), new PlacedFeature(lookup.getOrThrow(e.getKey().form.tree),
                VegetationPlacedFeatures.treeModifiersWithWouldSurvive(count, e.getKey().form.sapling.get())));
        }
    }

    private static List<BlockState> juniperCrown(Block plain) {
        List<BlockState> crown = new ArrayList<>(Collections.nCopies(JUNIPER_PLAIN_WEIGHT, plain.getDefaultState()));
        crown.addAll(Collections.nCopies(JUNIPER_BERRY_WEIGHT, NatureBlockRegistryME.JUNIPER_BERRY_LEAVES.getDefaultState()));
        return List.copyOf(crown);
    }

    private static BlockStateProvider juniperSprays(Block plain) {
        return new WeightedBlockStateProvider(WeightedPool.<BlockState>builder()
            .add(plain.getDefaultState(), JUNIPER_PLAIN_WEIGHT)
            .add(NatureBlockRegistryME.JUNIPER_BERRY_LEAVES.getDefaultState(), JUNIPER_BERRY_WEIGHT));
    }

    private static BlockStateProvider myrtleCrown() {
        return new WeightedBlockStateProvider(WeightedPool.<BlockState>builder()
            .add(WoodBlockSetRegistryME.MYRTLE_SET.leaves.getDefaultState(), MYRTLE_PLAIN_WEIGHT)
            .add(NatureBlockRegistryME.MYRTLE_FLOWERING_LEAVES.getDefaultState(), MYRTLE_FLOWERING_WEIGHT)
            .add(NatureBlockRegistryME.MYRTLE_BERRY_LEAVES.getDefaultState(), MYRTLE_BERRY_WEIGHT));
    }

    // radius, offset, flatness, hole chance, patch size, leaves, pad depth
    // round, nearly solid pads, so the short whorls close into one column
    private static ClusterFoliagePlacer columnPads(List<BlockState> leaves) {
        return new ClusterFoliagePlacer(ConstantIntProvider.create(1), ConstantIntProvider.create(0), 0.8f, 0.08f, 3f, leaves, 1);
    }

    // flat, slightly gappy layers on the old tree's limbs
    private static ClusterFoliagePlacer layeredPads(List<BlockState> leaves) {
        return new ClusterFoliagePlacer(ConstantIntProvider.create(2), ConstantIntProvider.create(0), 0.45f, 0.15f, 3f, leaves, 1);
    }

    // flat, gappy pads, so the tamarisk crown stays as airy as its leaves
    private static ClusterFoliagePlacer airyPads(List<BlockState> leaves) {
        return new ClusterFoliagePlacer(ConstantIntProvider.create(2), ConstantIntProvider.create(0), 0.45f, 0.35f, 3f, leaves, 1);
    }

    private static RegistryKey<ConfiguredFeature<?, ?>> configured(String name) {
        return RegistryKey.of(RegistryKeys.CONFIGURED_FEATURE, MiddleEarth.id(name));
    }

    private static Spot common(Form form) { return new Spot(form, Strength.COMMON); }
    private static Spot uncommon(Form form) { return new Spot(form, Strength.UNCOMMON); }
    private static Spot rare(Form form) { return new Spot(form, Strength.RARE); }

    private static final Map<RegistryKey<Biome>, List<Spot>> WHERE = new LinkedHashMap<>();

    private static void put(List<RegistryKey<Biome>> biomes, Spot... spots) {
        for (RegistryKey<Biome> b : biomes) WHERE.computeIfAbsent(b, x -> new ArrayList<>()).addAll(List.of(spots));
    }

    // the approved placement tables. Juniper: the mountain belt, the dry uplands and Ithilien; never Mordor, the open
    // downs, the Barrow-downs, the Emyn Muil or the Hills of Evendim
    static {
        put(List.of(BiomeKeyRegistryME.MISTY_MOUNTAINS_BASE, BiomeKeyRegistryME.CARADHRAS_BASE, BiomeKeyRegistryME.CELEBDIL_BASE, BiomeKeyRegistryME.FANUIDHOL_BASE),
            common(Form.JUNIPER_SHRUB), uncommon(Form.OLD_JUNIPER));
        put(List.of(BiomeKeyRegistryME.MISTY_MOUNTAINS), uncommon(Form.JUNIPER), rare(Form.OLD_JUNIPER));
        put(List.of(BiomeKeyRegistryME.LONELY_MOUNTAIN_BASE, BiomeKeyRegistryME.LONELY_MOUNTAIN_FOOTHILLS), common(Form.JUNIPER_SHRUB), uncommon(Form.JUNIPER));
        put(List.of(BiomeKeyRegistryME.LONELY_MOUNTAIN_TAIGA), uncommon(Form.JUNIPER));
        put(List.of(BiomeKeyRegistryME.BLUE_MOUNTAINS_BASE, BiomeKeyRegistryME.BLUE_MOUNTAINS_FOOTHILLS, BiomeKeyRegistryME.BLUE_MOUNTAINS_HIGH_LANDS),
            common(Form.JUNIPER_SHRUB), uncommon(Form.OLD_JUNIPER));
        put(List.of(BiomeKeyRegistryME.IRON_HILLS_BASE, BiomeKeyRegistryME.IRON_HILLS_PLAINS), common(Form.JUNIPER_SHRUB), uncommon(Form.JUNIPER));
        put(List.of(BiomeKeyRegistryME.GREY_MOUNTAINS_BASE, BiomeKeyRegistryME.GREY_PLAINS), common(Form.JUNIPER_SHRUB), rare(Form.OLD_JUNIPER));
        put(List.of(BiomeKeyRegistryME.MOUNT_GUNDABAD_BASE, BiomeKeyRegistryME.GUNDABAD_PLAINS), uncommon(Form.JUNIPER_SHRUB));
        put(List.of(BiomeKeyRegistryME.WHITE_MOUNTAINS_BASE), uncommon(Form.JUNIPER), rare(Form.OLD_JUNIPER));
        put(List.of(BiomeKeyRegistryME.MIRKWOOD_MOUNTAINS_BASE), uncommon(Form.JUNIPER));
        put(List.of(BiomeKeyRegistryME.OLD_ANGMAR_COLD_HILL), uncommon(Form.JUNIPER_SHRUB));
        put(List.of(BiomeKeyRegistryME.DUNLAND_HILLS, BiomeKeyRegistryME.DUNLAND_FOOTHILLS), common(Form.JUNIPER_SHRUB), uncommon(Form.JUNIPER));
        put(List.of(BiomeKeyRegistryME.NORTHERN_RHOVANION_HILLS, BiomeKeyRegistryME.DORWINION_HILLS), uncommon(Form.JUNIPER));
        put(List.of(BiomeKeyRegistryME.KHAND_UPLANDS), common(Form.JUNIPER), uncommon(Form.OLD_JUNIPER));
        put(List.of(BiomeKeyRegistryME.ITHILIEN, BiomeKeyRegistryME.ITHILIEN_GLADE), common(Form.JUNIPER));

        // myrtle: frost-light southern coasts, sunny slopes and Ithilien's thickets; never the north, mountains, deserts or marsh
        put(List.of(BiomeKeyRegistryME.ITHILIEN, BiomeKeyRegistryME.ITHILIEN_GLADE, BiomeKeyRegistryME.LEBENNIN, BiomeKeyRegistryME.LEBENNIN_HILLS,
            BiomeKeyRegistryME.BELFALAS, BiomeKeyRegistryME.BELFALAS_HILLS, BiomeKeyRegistryME.TOLFALAS, BiomeKeyRegistryME.WESTERN_SHORES),
            common(Form.MYRTLE_BUSH));
        put(List.of(BiomeKeyRegistryME.LAMEDON, BiomeKeyRegistryME.LAMEDON_HILLS, BiomeKeyRegistryME.LOSSARNACH, BiomeKeyRegistryME.LOSSARNACH_VALLEY,
            BiomeKeyRegistryME.BLACKROOT_VALE, BiomeKeyRegistryME.GONDOR_HILL, BiomeKeyRegistryME.LEBENNIN_SHORES, BiomeKeyRegistryME.HARONDOR,
            BiomeKeyRegistryME.UMBAR, BiomeKeyRegistryME.UMBAR_WOODS, BiomeKeyRegistryME.CORSAIR_COASTS),
            uncommon(Form.MYRTLE_BUSH));
        put(List.of(BiomeKeyRegistryME.ITHILIEN_WASTES, BiomeKeyRegistryME.ITHILIEN_WASTES_GLADE, BiomeKeyRegistryME.ETHIR_ANDUIN,
            BiomeKeyRegistryME.BELFALAS_FOREST, BiomeKeyRegistryME.HARAD_WOODS),
            rare(Form.MYRTLE_BUSH));

        // cypress: the warm south from Ithilien to Umbar and the Dorwinion slopes, thinning in the cooler valleys and at
        // desert water; never the north, mountains, open desert, marsh, Mordor or Khand
        put(List.of(BiomeKeyRegistryME.ITHILIEN, BiomeKeyRegistryME.ITHILIEN_GLADE, BiomeKeyRegistryME.LEBENNIN, BiomeKeyRegistryME.LEBENNIN_HILLS,
            BiomeKeyRegistryME.BELFALAS, BiomeKeyRegistryME.BELFALAS_HILLS, BiomeKeyRegistryME.TOLFALAS, BiomeKeyRegistryME.WESTERN_SHORES,
            BiomeKeyRegistryME.LOSSARNACH, BiomeKeyRegistryME.LOSSARNACH_VALLEY, BiomeKeyRegistryME.GONDOR_HILL, BiomeKeyRegistryME.HARONDOR,
            BiomeKeyRegistryME.UMBAR, BiomeKeyRegistryME.UMBAR_WOODS, BiomeKeyRegistryME.CORSAIR_COASTS),
            uncommon(Form.CYPRESS));
        put(List.of(BiomeKeyRegistryME.LAMEDON, BiomeKeyRegistryME.LAMEDON_HILLS, BiomeKeyRegistryME.BLACKROOT_VALE, BiomeKeyRegistryME.ITHILIEN_WASTES,
            BiomeKeyRegistryME.ITHILIEN_WASTES_GLADE, BiomeKeyRegistryME.HARAD_WOODS, BiomeKeyRegistryME.HARAD_OASIS, BiomeKeyRegistryME.DORWINION_HILLS),
            rare(Form.CYPRESS));

        // tamarisk: desert water and salt ground, oases and the Khand groves, and Ithilien's thickets; thinly on the salt
        // flats, the scrub, the Harad woods and the brackish delta
        put(List.of(BiomeKeyRegistryME.HARAD_OASIS, BiomeKeyRegistryME.OASIS, BiomeKeyRegistryME.KHAND_GROVES), common(Form.TAMARISK));
        put(List.of(BiomeKeyRegistryME.ITHILIEN, BiomeKeyRegistryME.ITHILIEN_GLADE, BiomeKeyRegistryME.UMBAR_WOODS, BiomeKeyRegistryME.CORSAIR_COASTS,
            BiomeKeyRegistryME.HARONDOR), uncommon(Form.TAMARISK));
        put(List.of(BiomeKeyRegistryME.KHAND_SALT_FLATS, BiomeKeyRegistryME.KHAND_SCRUB, BiomeKeyRegistryME.HARAD_WOODS, BiomeKeyRegistryME.ETHIR_ANDUIN),
            rare(Form.TAMARISK));
    }

    // called once per biome as it is registered (BiomesME.registerBiome), beside FruitTrees.add
    public static void add(RegistryKey<Biome> biome, List<RegistryKey<PlacedFeature>> vegetation) {
        List<Spot> spots = WHERE.get(biome);
        if (spots == null) return;
        for (Spot spot : spots) {
            RegistryKey<PlacedFeature> key = spot.key();
            if (!vegetation.contains(key)) vegetation.add(key);
        }
    }
}
