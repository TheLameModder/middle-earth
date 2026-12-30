package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.DecoratedPotBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.features.storage.goods.StoredGoodsHud;
import net.sevenstars.middleearth.wheel.HudView;

/**
 * The stored-goods readout: a pot shows one icon of its item over the item's name and count, a count past a stack's
 * maximum is shown whole, an empty pot says so, an unrolled ruin pot shows nothing and keeps its loot unrolled, and
 * vanilla's and the mod's pots all carry the tag the readout's data entry names.
 */
public class StoredGoodsHudTests {
    private static final BlockPos AT = new BlockPos(1, 1, 1);
    // more than any stack holds: a full goods crate
    private static final int CRATE_FULL = 3456;

    @GameTest
    public void aPotShowsItsGoodsByNameAndCount(TestContext context) {
        context.setBlockState(AT, DecorativeBlockRegistryME.CLAY_JAR);
        DecoratedPotBlockEntity pot = context.getBlockEntity(AT, DecoratedPotBlockEntity.class);
        pot.setStack(new ItemStack(Items.APPLE, 52));
        HudView view = StoredGoodsHud.view(pot);
        context.assertTrue(view != null && view.items().size() == 1 && view.items().getFirst().isOf(Items.APPLE)
            && view.items().getFirst().getCount() == 1, "one apple icon, with no count drawn on it");
        context.assertTrue(isCount(view.text(), 52), "the text is the apple's name and 52");
        context.complete();
    }

    @GameTest
    public void aCountPastAStackIsShownWhole(TestContext context) {
        HudView view = StoredGoodsHud.of(new ItemStack(Items.COAL), CRATE_FULL);
        context.assertTrue(view.items().getFirst().getCount() == 1 && isCount(view.text(), CRATE_FULL), "3456 coal reads as 3456");
        context.complete();
    }

    @GameTest
    public void anEmptyPotSaysSo(TestContext context) {
        context.setBlockState(AT, Blocks.DECORATED_POT);
        HudView view = StoredGoodsHud.view(context.getBlockEntity(AT, DecoratedPotBlockEntity.class));
        context.assertTrue(view != null && view.items().isEmpty() && view.text().getContent() instanceof TranslatableTextContent t
            && t.getKey().endsWith("stored_goods.empty"), "an empty pot reads Empty");
        context.complete();
    }

    @GameTest
    public void anUnrolledRuinPotShowsNothing(TestContext context) {
        context.setBlockState(AT, DecorativeBlockRegistryME.AMPHORA);
        DecoratedPotBlockEntity pot = context.getBlockEntity(AT, DecoratedPotBlockEntity.class);
        pot.setLootTable(RegistryKey.of(RegistryKeys.LOOT_TABLE, MiddleEarth.id("test/unrolled")));
        context.assertTrue(StoredGoodsHud.view(pot) == null, "no readout before the loot is rolled");
        context.assertTrue(pot.getLootTable() != null, "looking doesn't roll the loot");
        context.complete();
    }

    @GameTest
    public void everyPotCarriesTheReadoutTag(TestContext context) {
        TagKey<Block> pots = TagKey.of(RegistryKeys.BLOCK, MiddleEarth.id("goods_pots"));
        context.assertTrue(Blocks.DECORATED_POT.getDefaultState().isIn(pots), "vanilla's pot is tagged");
        context.assertTrue(DecorativeBlockRegistryME.CLAY_JAR.getDefaultState().isIn(pots)
            && DecorativeBlockRegistryME.POT_OF_GOLD.getDefaultState().isIn(pots), "the mod's pots are tagged");
        context.complete();
    }

    private static boolean isCount(Text text, int count) {
        return text.getContent() instanceof TranslatableTextContent t && t.getKey().endsWith("stored_goods.count")
            && t.getArgs().length == 2 && Integer.valueOf(count).equals(t.getArgs()[1]);
    }
}
