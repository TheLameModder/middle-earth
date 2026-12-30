package net.sevenstars.middleearth.datageneration.content.tags;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.data.tag.ProvidedTagBuilder;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.BlockRegistryME;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.block.special.statues.Statues;
import net.sevenstars.middleearth.features.building.sets.builders.WoodBlockSetBuilder;
import net.sevenstars.middleearth.features.carving.CarvingStore;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;
import net.sevenstars.middleearth.features.dunes.DuneBlocks;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.TreeFelling;
import net.sevenstars.middleearth.features.wildlife.animals.TruffleGround;

import java.util.function.Function;

import static net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME.*;
import static net.sevenstars.middleearth.features.building.WoodBlockSetRegistryME.*;

/**
 * Block tags for the world and its creatures: which trees fell whole or bear fruit, rare woods, truffle ground, the
 * statues a chisel can work, stone that takes carving, the lights the Nameless breaks and the torches it steals, the
 * remains a ghost guards, the pots a crosshair names, and the dune stone cave carvers may cut through. Vanilla's tags are
 * forced in, since the provider can't see them.
 */
public final class WorldBlockTagContent {
    public static final TagKey<Block> FRUIT_LOGS = own("fruit_logs");
    public static final TagKey<Block> RARE_WOODS = own("rare_woods");
    public static final TagKey<Block> GOODS_POTS = own("goods_pots");
    public static final TagKey<Block> GHOST_GUARDED = own("ghost_guarded");

    private static final WoodBlockSetBuilder[] FRUIT_WOODS = {APPLE_SET, PEAR_SET, PLUM_SET, ALMOND_SET, OLIVE_SET, APRICOT_SET,
        FIG_SET, LEMON_SET, POMEGRANATE_SET, WALNUT_SET, MULBERRY_SET, PALM_SET};

    private WorldBlockTagContent() {
    }

    /** Fills the tags through the block tag provider's builder. */
    public static void blocks(Function<TagKey<Block>, ProvidedTagBuilder<Block, Block>> tags) {
        trees(tags);
        carving(tags);
        creatures(tags);
        tags.apply(GOODS_POTS).add(Blocks.DECORATED_POT, AMPHORA, BROWN_AMPHORA, BROWN_JUG, GRAY_POT, LARGE_JUG, GRAY_VASE,
            DWARVEN_VASE, BROWN_JAR, CLAY_JAR, GRAY_JAR, BROWN_FAT_POT, FAT_POT, GRAY_FAT_POT, POT_OF_GOLD);
        tags.apply(BlockTags.OVERWORLD_CARVER_REPLACEABLES).add(DuneBlocks.DUNE_SAND, DuneBlocks.DUNE_SAND_SLATE,
            DuneBlocks.DUNE_SANDSTONE, DuneBlocks.VARNISHED_DUNE_SANDSTONE);
    }

    private static void trees(Function<TagKey<Block>, ProvidedTagBuilder<Block, Block>> tags) {
        ProvidedTagBuilder<Block, Block> fruitLeaves = tags.apply(TreeFelling.FRUIT_LEAVES);
        for (WoodBlockSetBuilder set : FRUIT_WOODS) fruitLeaves.add(set.leaves);
        fruitLeaves.add(MYRTLE_SET.leaves, NatureBlockRegistryME.CHERRY_LEAVES, NatureBlockRegistryME.BAY_LAUREL_LEAVES,
            NatureBlockRegistryME.BAY_LAUREL_FRESH_LEAVES, NatureBlockRegistryME.MYRTLE_BERRY_LEAVES, NatureBlockRegistryME.MYRTLE_FLOWERING_LEAVES,
            NatureBlockRegistryME.ALMOND_BLOSSOM_LEAVES, NatureBlockRegistryME.ALMOND_FRUIT_LEAVES,
            NatureBlockRegistryME.APPLE_BLOSSOM_LEAVES, NatureBlockRegistryME.APPLE_FRUIT_LEAVES,
            NatureBlockRegistryME.APRICOT_BLOSSOM_LEAVES, NatureBlockRegistryME.APRICOT_FRUIT_LEAVES,
            NatureBlockRegistryME.CHERRY_BLOSSOM_LEAVES, NatureBlockRegistryME.CHERRY_FRUIT_LEAVES,
            NatureBlockRegistryME.DATE_BLOSSOM_LEAVES, NatureBlockRegistryME.DATE_FRUIT_LEAVES,
            NatureBlockRegistryME.FIG_BLOSSOM_LEAVES, NatureBlockRegistryME.FIG_FRUIT_LEAVES,
            NatureBlockRegistryME.LEMON_BLOSSOM_LEAVES, NatureBlockRegistryME.LEMON_FRUIT_LEAVES,
            NatureBlockRegistryME.MULBERRY_BLOSSOM_LEAVES, NatureBlockRegistryME.MULBERRY_FRUIT_LEAVES,
            NatureBlockRegistryME.OLIVE_BLOSSOM_LEAVES, NatureBlockRegistryME.OLIVE_FRUIT_LEAVES,
            NatureBlockRegistryME.PEAR_BLOSSOM_LEAVES, NatureBlockRegistryME.PEAR_FRUIT_LEAVES,
            NatureBlockRegistryME.PLUM_BLOSSOM_LEAVES, NatureBlockRegistryME.PLUM_FRUIT_LEAVES,
            NatureBlockRegistryME.POMEGRANATE_BLOSSOM_LEAVES, NatureBlockRegistryME.POMEGRANATE_FRUIT_LEAVES,
            NatureBlockRegistryME.WALNUT_BLOSSOM_LEAVES, NatureBlockRegistryME.WALNUT_FRUIT_LEAVES);
        logsAndWood(tags.apply(FRUIT_LOGS), FRUIT_WOODS).add(Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD);
        logsAndWood(tags.apply(TreeFelling.NO_FELLING_LOGS), MALLORN_SET);
        logsAndWood(tags.apply(RARE_WOODS), BLACK_LEBETHRON_SET, WHITE_LEBETHRON_SET, MIRKWOOD_SET, DELDUWATH_PINE_SET, THON_VELEG_SET,
            CINNAMON_SET, CLOVE_SET, NUTMEG_SET, WHITE_PALM_SET);
        logsAndWood(tags.apply(TruffleGround.TREES), FIR_SET, LARCH_SET, PINE_SET).add(Blocks.SPRUCE_LOG, Blocks.SPRUCE_WOOD);
        tags.apply(TruffleGround.GROUND).add(Blocks.GRASS_BLOCK, Blocks.PODZOL, Blocks.COARSE_DIRT, Blocks.MOSS_BLOCK, Blocks.ROOTED_DIRT,
            NatureBlockRegistryME.FOREST_MOSS, NatureBlockRegistryME.MOSS, BlockRegistryME.LOAM, BlockRegistryME.COARSE_LOAM,
            BlockRegistryME.CHALKSOIL, BlockRegistryME.COARSE_CHALKSOIL);
    }

    // carving takes any stone not ruled out; ore tags other mods may not have are optional
    private static void carving(Function<TagKey<Block>, ProvidedTagBuilder<Block, Block>> tags) {
        tags.apply(CarvingStore.CARVABLE);
        ProvidedTagBuilder<Block, Block> notCarvable = tags.apply(CarvingStore.NOT_CARVABLE)
            .addOptionalTag(TagKey.of(RegistryKeys.BLOCK, Identifier.of("c", "ores")));
        for (String metal : new String[]{"lead", "mithril", "silver", "tin", "zinc"}) notCarvable.addOptionalTag(own(metal + "_ores"));
        notCarvable.add(Blocks.BEDROCK, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.NETHERRACK, Blocks.SPAWNER);
        tags.apply(Statues.CHISELABLE).add(BASALT_STATUE, CALCITE_STATUE, DEEPSLATE_STATUE, DIORITE_STATUE, GABBRO_STATUE, GALONN_STATUE,
            KHAGALABAN_STATUE, NOLDORIN_STATUE, PUMICE_STATUE, TUFF_STATUE, ZIGILABAN_STATUE);
    }

    private static void creatures(Function<TagKey<Block>, ProvidedTagBuilder<Block, Block>> tags) {
        tags.apply(GHOST_GUARDED).add(SKELETON, ORC_SKELETON);
        Block[] torches = {Blocks.TORCH, Blocks.WALL_TORCH, Blocks.SOUL_TORCH, Blocks.SOUL_WALL_TORCH, Blocks.COPPER_TORCH, Blocks.COPPER_WALL_TORCH};
        tags.apply(DeepCreatures.STEALABLE_TORCHES).add(torches);
        ProvidedTagBuilder<Block, Block> lights = tags.apply(DeepCreatures.BREAKABLE_LIGHTS)
            .forceAddTag(BlockTags.CANDLES).forceAddTag(BlockTags.LANTERNS).forceAddTag(BlockTags.CAMPFIRES)
            .add(torches).add(Blocks.JACK_O_LANTERN, Blocks.SEA_LANTERN, Blocks.GLOWSTONE, Blocks.SHROOMLIGHT, Blocks.REDSTONE_LAMP);
        for (Block light : new Block[]{CRUDE_LANTERN, WALL_CRUDE_LANTERN, DWARVEN_LANTERN, WALL_DWARVEN_LANTERN, ELVEN_LANTERN,
            WALL_ELVEN_LANTERN, LEAD_LANTERN, WALL_LEAD_LANTERN, SILVER_LANTERN, WALL_SILVER_LANTERN, TREATED_STEEL_LANTERN,
            WALL_TREATED_STEEL_LANTERN, CRYSTAL_LAMP, WALL_CRYSTAL_LAMP, SCONCE, WALL_SCONCE, GILDED_SCONCE, GILDED_WALL_SCONCE,
            ORCISH_SCONCE, ORCISH_WALL_SCONCE, SMALL_BRAZIER, BIG_BRAZIER, GILDED_SMALL_BRAZIER, GILDED_BIG_BRAZIER, CERAMIC_LAMP,
            CANDLE_HEAP}) {
            lights.addOptional(light);
        }
    }

    private static ProvidedTagBuilder<Block, Block> logsAndWood(ProvidedTagBuilder<Block, Block> tag, WoodBlockSetBuilder... sets) {
        for (WoodBlockSetBuilder set : sets) tag.add(set.logBlocks.log(), set.logBlocks.wood());
        return tag;
    }

    private static TagKey<Block> own(String name) {
        return TagKey.of(RegistryKeys.BLOCK, MiddleEarth.id(name));
    }
}
