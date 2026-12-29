package net.sevenstars.middleearth.block.special.ruintraps;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.registration.BlockRegistrar;
import net.sevenstars.middleearth.common.registration.RegistrationLists;
import net.minecraft.block.entity.BlockEntity;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.sevenstars.middleearth.item.utils.ItemGroupsME;

import java.util.List;
import java.util.Map;

// The traps of the old Noldorin ruins (loose flagstones, dart slits, sluice grates, cracked ceilings, rotten floors, the
// slow currents of the drowned passages) and the dig spots that fill up again (buried gravel, sand, dirt, mud or silt
// that brushes out into disturbed ground, which turns back later)
public final class RuinTrapBlocks {
    public static final Block LOOSE_FLAGSTONE = withItem("loose_flagstone", LooseFlagstoneBlock::new,
            AbstractBlock.Settings.copy(Blocks.STONE_BRICKS));
    public static final Block DART_SLIT = withItem("dart_slit", DartSlitBlock::new,
            AbstractBlock.Settings.copy(Blocks.STONE_BRICKS));
    public static final Block SLUICE_GRATE = withItem("sluice_grate", SluiceGrateBlock::new,
            AbstractBlock.Settings.copy(Blocks.STONE_BRICKS));
    public static final Block CRACKED_CEILING = withItem("cracked_ceiling", CrackedCeilingBlock::new,
            AbstractBlock.Settings.copy(Blocks.CRACKED_STONE_BRICKS));
    public static final Block ROTTEN_FLOOR = withItem("rotten_floor", RottenFloorBlock::new,
            AbstractBlock.Settings.copy(Blocks.CRACKED_STONE_BRICKS).strength(0.8f));
    public static final Block WATER_CURRENT = BlockRegistrar.register("water_current", WaterCurrentBlock::new,
            AbstractBlock.Settings.copy(Blocks.BUBBLE_COLUMN));
    public static final Block DISTURBED_GRAVEL = withItem("disturbed_gravel", DisturbedBlock::new,
            AbstractBlock.Settings.copy(Blocks.GRAVEL));
    public static final Block DISTURBED_SAND = withItem("disturbed_sand", DisturbedBlock::new,
            AbstractBlock.Settings.copy(Blocks.SAND));
    public static final Block BURIED_GRAVEL = BlockRegistrar.register("buried_gravel",
            settings -> new BuriedBlock(DISTURBED_GRAVEL, SoundEvents.ITEM_BRUSH_BRUSHING_GRAVEL, SoundEvents.ITEM_BRUSH_BRUSHING_GRAVEL_COMPLETE, settings),
            AbstractBlock.Settings.copy(Blocks.SUSPICIOUS_GRAVEL).sounds(BlockSoundGroup.SUSPICIOUS_GRAVEL));
    public static final Block BURIED_SAND = BlockRegistrar.register("buried_sand",
            settings -> new BuriedBlock(DISTURBED_SAND, SoundEvents.ITEM_BRUSH_BRUSHING_SAND, SoundEvents.ITEM_BRUSH_BRUSHING_SAND_COMPLETE, settings),
            AbstractBlock.Settings.copy(Blocks.SUSPICIOUS_SAND).sounds(BlockSoundGroup.SUSPICIOUS_SAND));

    public static final Block DISTURBED_DIRT = withItem("disturbed_dirt", DisturbedBlock::new,
            AbstractBlock.Settings.copy(Blocks.COARSE_DIRT));
    public static final Block DISTURBED_MUD = withItem("disturbed_mud", DisturbedBlock::new,
            AbstractBlock.Settings.copy(Blocks.MUD));
    public static final Block DISTURBED_SILT = withItem("disturbed_silt", DisturbedBlock::new,
            AbstractBlock.Settings.copy(Blocks.COARSE_DIRT).sounds(BlockSoundGroup.SAND));
    public static final Block BURIED_DIRT = BlockRegistrar.register("buried_dirt",
            settings -> new BuriedBlock(DISTURBED_DIRT, SoundEvents.ITEM_BRUSH_BRUSHING_GRAVEL, SoundEvents.ITEM_BRUSH_BRUSHING_GRAVEL_COMPLETE, settings),
            AbstractBlock.Settings.copy(Blocks.SUSPICIOUS_GRAVEL).sounds(BlockSoundGroup.ROOTED_DIRT));
    public static final Block BURIED_MUD = BlockRegistrar.register("buried_mud",
            settings -> new BuriedBlock(DISTURBED_MUD, SoundEvents.ITEM_BRUSH_BRUSHING_GRAVEL, SoundEvents.ITEM_BRUSH_BRUSHING_GRAVEL_COMPLETE, settings),
            AbstractBlock.Settings.copy(Blocks.SUSPICIOUS_GRAVEL).sounds(BlockSoundGroup.MUD));
    public static final Block BURIED_SILT = BlockRegistrar.register("buried_silt",
            settings -> new BuriedBlock(DISTURBED_SILT, SoundEvents.ITEM_BRUSH_BRUSHING_SAND, SoundEvents.ITEM_BRUSH_BRUSHING_SAND_COMPLETE, settings),
            AbstractBlock.Settings.copy(Blocks.SUSPICIOUS_SAND).sounds(BlockSoundGroup.SUSPICIOUS_SAND));

    // each dig spot's brushed-out ground and what it silts back up into
    static final Map<Block, Block> REFILLS = Map.of(DISTURBED_GRAVEL, BURIED_GRAVEL, DISTURBED_SAND, BURIED_SAND,
            DISTURBED_DIRT, BURIED_DIRT, DISTURBED_MUD, BURIED_MUD, DISTURBED_SILT, BURIED_SILT);

    public static final BlockEntityType<CrackedCeilingBlockEntity> CRACKED_CEILING_ENTITY = entity("cracked_ceiling", CrackedCeilingBlockEntity::new, CRACKED_CEILING);
    public static final BlockEntityType<DisturbedBlockEntity> DISTURBED_ENTITY = entity("disturbed_ground", DisturbedBlockEntity::new, DISTURBED_GRAVEL, DISTURBED_SAND,
            DISTURBED_DIRT, DISTURBED_MUD, DISTURBED_SILT);

    // the traps that spring by themselves break into plain cracked brick, so they can't be carried off and set elsewhere
    public static final List<Block> INERT_DROPS = List.of(LOOSE_FLAGSTONE, CRACKED_CEILING, ROTTEN_FLOOR);
    public static final Identifier INERT_DROP = MiddleEarth.id("cracked_gneiss_bricks");

    private RuinTrapBlocks() {
    }

    public static void register() {
        BlockEntityType.BRUSHABLE_BLOCK.addSupportedBlock(BURIED_GRAVEL);
        BlockEntityType.BRUSHABLE_BLOCK.addSupportedBlock(BURIED_SAND);
        for (Block block : List.of(BURIED_DIRT, BURIED_MUD, BURIED_SILT)) BlockEntityType.BRUSHABLE_BLOCK.addSupportedBlock(block);
        RegistrationLists.prepend(RegistrationLists.DROPS, List.of(DART_SLIT, SLUICE_GRATE, DISTURBED_GRAVEL, DISTURBED_SAND,
                DISTURBED_DIRT, DISTURBED_MUD, DISTURBED_SILT));
    }

    private static Block withItem(String name, java.util.function.Function<AbstractBlock.Settings, Block> factory, AbstractBlock.Settings settings) {
        return BlockRegistrar.registerWithItem(name, factory, settings, new Item.Settings(), ItemGroupsME.DECORATIVES_BLOCKS_CONTENT);
    }

    private static <T extends BlockEntity> BlockEntityType<T> entity(String name, FabricBlockEntityTypeBuilder.Factory<T> factory, Block... blocks) {
        return Registry.register(Registries.BLOCK_ENTITY_TYPE, MiddleEarth.id(name), FabricBlockEntityTypeBuilder.create(factory, blocks).build());
    }
}
