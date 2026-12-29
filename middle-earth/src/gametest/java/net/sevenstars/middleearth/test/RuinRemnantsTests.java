package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.loot.LootTable;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate.StructureBlockInfo;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.BlockRegistryME;
import net.sevenstars.middleearth.block.special.ruintraps.RuinTrapBlocks;
import net.sevenstars.middleearth.features.generation.ruins.DigSpotProcessor;
import net.sevenstars.middleearth.features.generation.ruins.RuinRemnants;

import java.util.ArrayList;
import java.util.List;

/** Ruin dig spots: every site's brushing table exists, each floor takes its buried form, and the dig-spot processor
 * strews only open floors away from traps and doorways, the same way each time; the dropped heaps load as dig spots. */
public class RuinRemnantsTests {
    // the sites whose processors and code-built ruins roll archaeology/<site>
    private static final List<String> SITES = List.of("eregion", "himring", "sunken_ruin", "tol_fuin", "barrow_downs", "misty_caves");
    private static final int SPAN = 32;

    @GameTest
    public void everySiteHasItsTable(TestContext context) {
        for (String site : SITES) assertTable(context, RuinRemnants.groundTable(site));
        context.complete();
    }

    @GameTest
    public void buriedFormsMatchTheirFloors(TestContext context) {
        assertBuried(context, Blocks.GRAVEL, RuinTrapBlocks.BURIED_GRAVEL);
        assertBuried(context, Blocks.SAND, RuinTrapBlocks.BURIED_SAND);
        assertBuried(context, Blocks.COARSE_DIRT, RuinTrapBlocks.BURIED_DIRT);
        assertBuried(context, Blocks.MUD, RuinTrapBlocks.BURIED_MUD);
        assertBuried(context, BlockRegistryME.SILT, RuinTrapBlocks.BURIED_SILT);
        assertBuried(context, Blocks.STONE, null);
        context.complete();
    }

    @GameTest
    public void processorStrewsOpenFloorsOnly(TestContext context) {
        DigSpotProcessor always = new DigSpotProcessor("eregion", 1f);
        List<StructureBlockInfo> blocks = new ArrayList<>();
        BlockPos open = new BlockPos(0, 0, 0);
        BlockPos covered = new BlockPos(4, 0, 0);
        BlockPos byDoor = new BlockPos(8, 0, 0);
        floor(blocks, open, Blocks.GRAVEL, Blocks.AIR);
        floor(blocks, covered, Blocks.GRAVEL, Blocks.STONE);
        floor(blocks, byDoor, Blocks.GRAVEL, Blocks.AIR);
        blocks.add(info(byDoor.east(), Blocks.JIGSAW));

        List<StructureBlockInfo> out = run(context, always, blocks);
        StructureBlockInfo dug = find(out, open);
        context.assertTrue(dug.state().isOf(RuinTrapBlocks.BURIED_GRAVEL), "an open gravel floor was not made a dig spot");
        context.assertTrue(dug.nbt() != null && dug.nbt().getString("LootTable", "").equals("middle-earth:archaeology/eregion"),
                "the dig spot has no eregion table");
        context.assertTrue(find(out, covered).state().isOf(Blocks.GRAVEL), "a covered floor was made a dig spot");
        context.assertTrue(find(out, byDoor).state().isOf(Blocks.GRAVEL), "a floor beside a doorway was made a dig spot");
        context.complete();
    }

    @GameTest
    public void processorLeavesFloorsOverTraps(TestContext context) {
        DigSpotProcessor always = new DigSpotProcessor("himring", 1f);
        List<StructureBlockInfo> blocks = new ArrayList<>();
        BlockPos trap = new BlockPos(0, 0, 0);
        blocks.add(info(trap, RuinTrapBlocks.LOOSE_FLAGSTONE));
        floor(blocks, trap.up(), Blocks.GRAVEL, Blocks.AIR);

        List<StructureBlockInfo> out = run(context, always, blocks);
        context.assertTrue(find(out, trap).state().isOf(RuinTrapBlocks.LOOSE_FLAGSTONE), "a trap was changed");
        context.assertTrue(find(out, trap.up()).state().isOf(Blocks.GRAVEL), "a floor over a trap was made a dig spot");
        context.complete();
    }

    @GameTest
    public void processorIsSeededByPosition(TestContext context) {
        DigSpotProcessor some = new DigSpotProcessor("tol_fuin", 0.5f);
        List<StructureBlockInfo> blocks = new ArrayList<>();
        for (int x = 0; x < SPAN; x++) floor(blocks, new BlockPos(x, 0, 0), Blocks.COARSE_DIRT, Blocks.AIR);
        List<StructureBlockInfo> first = run(context, some, blocks);
        List<StructureBlockInfo> second = run(context, some, blocks);
        int dug = 0;
        for (int i = 0; i < first.size(); i++) {
            context.assertTrue(first.get(i).state().equals(second.get(i).state()), "the same template strewed differently at " + first.get(i).pos());
            if (first.get(i).state().isOf(RuinTrapBlocks.BURIED_DIRT)) dug++;
        }
        context.assertTrue(dug > 0 && dug < SPAN, "every floor or none was dug at half chance: " + dug);
        context.complete();
    }

    @GameTest
    public void droppedHeapsLoadAsDigSpots(TestContext context) {
        assertAlias(context, "rubble_pile", RuinTrapBlocks.BURIED_GRAVEL, RuinTrapBlocks.DISTURBED_GRAVEL);
        for (String heap : List.of("bone_wreckage", "rotted_crate_pile", "broken_urn_pile"))
            assertAlias(context, heap, RuinTrapBlocks.BURIED_DIRT, RuinTrapBlocks.DISTURBED_DIRT);
        context.complete();
    }

    private static void assertAlias(TestContext context, String old, Block block, Block item) {
        Identifier id = MiddleEarth.id(old);
        context.assertTrue(Registries.BLOCK.get(id) == block, old + " loads as " + Registries.BLOCK.get(id) + ", not " + block);
        context.assertTrue(Registries.ITEM.get(id) == item.asItem(), "the " + old + " item loads as " + Registries.ITEM.get(id));
        for (int dusted = 0; dusted < Properties.DUSTED.getValues().size(); dusted++) assertSavedState(context, id, block, dusted);
    }

    // a chunk palette entry of the old block decodes the way a loading chunk reads it
    private static void assertSavedState(TestContext context, Identifier id, Block block, int dusted) {
        NbtCompound properties = new NbtCompound();
        properties.putString("dusted", Integer.toString(dusted));
        NbtCompound entry = new NbtCompound();
        entry.putString("Name", id.toString());
        entry.put("Properties", properties);
        BlockState state = BlockState.CODEC.parse(NbtOps.INSTANCE, entry).result().orElse(null);
        context.assertTrue(state != null && state.isOf(block) && state.get(Properties.DUSTED) == dusted,
                id + " dusted=" + dusted + " loaded as " + state);
    }

    private static void assertTable(TestContext context, RegistryKey<LootTable> key) {
        LootTable table = context.getWorld().getServer().getReloadableRegistries().getLootTable(key);
        context.assertTrue(table != LootTable.EMPTY, "missing loot table " + key.getValue());
    }

    private static void assertBuried(TestContext context, Block floor, Block expected) {
        Block buried = RuinRemnants.buried(floor.getDefaultState());
        context.assertTrue(buried == expected, floor + " buried as " + buried + ", not " + expected);
    }

    private static List<StructureBlockInfo> run(TestContext context, DigSpotProcessor processor, List<StructureBlockInfo> blocks) {
        ServerWorld world = context.getWorld();
        return processor.reprocess(world, BlockPos.ORIGIN, BlockPos.ORIGIN, blocks, blocks, new StructurePlacementData());
    }

    // a floor block with the given block over it and air above that
    private static void floor(List<StructureBlockInfo> blocks, BlockPos pos, Block floor, Block over) {
        blocks.add(info(pos, floor));
        blocks.add(info(pos.up(), over));
        blocks.add(info(pos.up(2), Blocks.AIR));
    }

    private static StructureBlockInfo info(BlockPos pos, Block block) {
        BlockState state = block.getDefaultState();
        return new StructureBlockInfo(pos, state, null);
    }

    private static StructureBlockInfo find(List<StructureBlockInfo> blocks, BlockPos pos) {
        for (StructureBlockInfo info : blocks) if (info.pos().equals(pos)) return info;
        throw new AssertionError("no block at " + pos);
    }
}
