package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.storage.NbtReadView;
import net.minecraft.test.TestContext;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.lapidarytable.GemStudyBenchBlockEntity;
import net.sevenstars.middleearth.block.special.lapidarytable.LapidaryTableBlockEntity;
import net.sevenstars.middleearth.gui.lapidarytable.GemStudyScreenHandler;
import net.sevenstars.middleearth.gui.lapidarytable.LapidaryScreenHandler;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.recipe.lapidary.LapidaryTools;
import net.sevenstars.middleearth.utils.ItemTagsME;

import java.util.Arrays;
import java.util.UUID;

/**
 * The Lapidary Table and Gem Study Bench: each stands alone in one block and drops itself, their contents survive a
 * save, each screen ignores the other's buttons and closes once its block is gone, every wooden table counts for
 * the bench recipe, and the three upgrade slots reach the caps they promise.
 */
public class LapidaryTableTests {
    private static final BlockPos AT = new BlockPos(1, 1, 1);

    private static ServerPlayerEntity playerBeside(TestContext context) {
        UUID id = UUID.randomUUID();
        ServerPlayerEntity player = FakePlayer.get(context.getWorld(), new GameProfile(id, "lapidary_" + id.toString().substring(0, 8)));
        player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(AT).up()));
        return player;
    }

    @GameTest
    public void tablesStandInOneBlockAndDropThemselves(TestContext context) {
        for (Block block : new Block[]{DecorativeBlockRegistryME.LAPIDARY_TABLE, DecorativeBlockRegistryME.GEM_STUDY_BENCH}) {
            context.setBlockState(AT, block.getDefaultState());
            for (Direction side : Direction.Type.HORIZONTAL) {
                context.expectBlock(Blocks.AIR, AT.offset(side));
            }
            context.getWorld().breakBlock(context.getAbsolutePos(AT), true);
            context.expectItemAt(block.asItem(), AT, 1.0);
            context.killAllEntities();
        }
        context.complete();
    }

    @GameTest
    public void tableUpgradesAndWaterSurviveASave(TestContext context) {
        context.setBlockState(AT, DecorativeBlockRegistryME.LAPIDARY_TABLE.getDefaultState());
        LapidaryTableBlockEntity table = context.getBlockEntity(AT, LapidaryTableBlockEntity.class);
        ServerPlayerEntity player = playerBeside(context);
        for (LapidaryTools.Slot slot : LapidaryTools.Slot.values()) {
            context.assertTrue(table.install(player, new ItemStack(LapidaryTools.MASTERWORK.upgrade(slot))), "didn't fit " + slot);
        }
        table.getFaceting().setStack(LapidaryTableBlockEntity.WATER, new ItemStack(Items.WATER_BUCKET));
        RegistryWrapper.WrapperLookup registries = context.getWorld().getRegistryManager();
        NbtCompound saved = table.createNbt(registries);

        LapidaryTableBlockEntity loaded = new LapidaryTableBlockEntity(table.getPos(), table.getCachedState());
        loaded.read(NbtReadView.create(ErrorReporter.EMPTY, registries, saved));
        for (LapidaryTools.Slot slot : LapidaryTools.Slot.values()) {
            context.assertTrue(loaded.upgrade(slot).isOf(LapidaryTools.MASTERWORK.upgrade(slot)), slot + " lost in the save");
        }
        context.assertTrue(loaded.getFaceting().getStack(LapidaryTableBlockEntity.WATER).isOf(Items.WATER_BUCKET), "the water bucket was lost");
        context.assertTrue(loaded.benchCap() == LapidaryTools.MASTERWORK_CAP, "a full Masterwork set reloaded at cap " + loaded.benchCap());
        context.complete();
    }

    @GameTest
    public void benchGemAndPaperSurviveASave(TestContext context) {
        context.setBlockState(AT, DecorativeBlockRegistryME.GEM_STUDY_BENCH.getDefaultState());
        GemStudyBenchBlockEntity bench = context.getBlockEntity(AT, GemStudyBenchBlockEntity.class);
        bench.getPaper().setStack(0, new ItemStack(Items.PAPER, 5));
        bench.setStudyGem(new ItemStack(ResourceItemsME.CITRINE_SHARD));
        RegistryWrapper.WrapperLookup registries = context.getWorld().getRegistryManager();
        NbtCompound saved = bench.createNbt(registries);

        GemStudyBenchBlockEntity loaded = new GemStudyBenchBlockEntity(bench.getPos(), bench.getCachedState());
        loaded.read(NbtReadView.create(ErrorReporter.EMPTY, registries, saved));
        context.assertTrue(loaded.getPaper().getStack(0).isOf(Items.PAPER) && loaded.getPaper().getStack(0).getCount() == 5,
            "the paper didn't reload: " + loaded.getPaper().getStack(0));
        context.assertTrue(loaded.getStudyGem().isOf(ResourceItemsME.CITRINE_SHARD), "the studied gem didn't reload: " + loaded.getStudyGem());
        context.complete();
    }

    @GameTest
    public void screensIgnoreEachOthersButtons(TestContext context) {
        ServerPlayerEntity player = playerBeside(context);
        BlockPos pos = context.getAbsolutePos(AT);
        ScreenHandlerContext at = ScreenHandlerContext.create(context.getWorld(), pos);

        context.setBlockState(AT, DecorativeBlockRegistryME.GEM_STUDY_BENCH.getDefaultState());
        GemStudyScreenHandler study = new GemStudyScreenHandler(1, player.getInventory(), at,
            context.getBlockEntity(AT, GemStudyBenchBlockEntity.class));
        context.assertFalse(study.onButtonClick(player, LapidaryScreenHandler.START_CUT), "the study screen started a cut");
        context.assertTrue(study.canUse(player), "the study screen can't be used beside its bench");
        context.setBlockState(AT, DecorativeBlockRegistryME.LAPIDARY_TABLE.getDefaultState());
        context.assertFalse(study.canUse(player), "the study screen stays open on a Lapidary Table");
        study.onClosed(player);

        LapidaryScreenHandler cutting = new LapidaryScreenHandler(2, player.getInventory(), at,
            context.getBlockEntity(AT, LapidaryTableBlockEntity.class));
        context.assertFalse(cutting.onButtonClick(player, GemStudyScreenHandler.START), "the cutting screen started a study");
        context.assertTrue(cutting.canUse(player), "the cutting screen can't be used beside its table");
        context.setBlockState(AT, DecorativeBlockRegistryME.GEM_STUDY_BENCH.getDefaultState());
        context.assertFalse(cutting.canUse(player), "the cutting screen stays open on a Gem Study Bench");
        cutting.onClosed(player);
        context.complete();
    }

    @GameTest
    public void everyWoodenTableIsTagged(TestContext context) {
        context.assertTrue(DecorativeBlockRegistryME.TREATED_WOOD_TABLE.asItem().getDefaultStack().isIn(ItemTagsME.WOODEN_TABLES),
            "the treated wood table isn't a wooden table");
        int tagged = 0;
        for (RegistryEntry<Item> table : Registries.ITEM.iterateEntries(ItemTagsME.WOODEN_TABLES)) {
            context.assertTrue(Registries.ITEM.getId(table.value()).getPath().endsWith("_table"), "not a table: " + table.getIdAsString());
            tagged++;
        }
        context.assertTrue(tagged > 1, "only " + tagged + " wooden tables are tagged");
        context.complete();
    }

    @GameTest
    public void threeSlotsReachTheirCaps(TestContext context) {
        LapidaryTools m = LapidaryTools.MASTERWORK, r = LapidaryTools.RELIC;
        Object[][] cases = {
            {new LapidaryTools[]{null, null, null}, 71},
            {new LapidaryTools[]{m, null, null}, 74},
            {new LapidaryTools[]{r, m, null}, 77},
            {new LapidaryTools[]{m, m, m}, 85},
            {new LapidaryTools[]{r, m, m}, 87},
            {new LapidaryTools[]{r, r, m}, 89},
            {new LapidaryTools[]{r, r, r}, 100},
        };
        for (Object[] c : cases) {
            LapidaryTools[] set = (LapidaryTools[]) c[0];
            int cap = LapidaryTools.cap(set);
            context.assertTrue(cap == (int) c[1], Arrays.toString(set) + " capped at " + cap + ", expected " + c[1]);
        }
        context.assertTrue(LapidaryTools.reached(new LapidaryTools[]{r, r, r}) == r, "a full Relic set doesn't reach Relic");
        context.assertTrue(LapidaryTools.reached(new LapidaryTools[]{r, null, r}) == null, "an incomplete set reached a tier");
        context.complete();
    }
}
