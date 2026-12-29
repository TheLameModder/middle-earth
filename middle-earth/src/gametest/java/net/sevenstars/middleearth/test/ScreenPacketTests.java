package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.item.Item;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.features.inscription.InscriptionBlocks;
import net.sevenstars.middleearth.features.inscription.gui.InscriptionTableScreenHandler;
import net.sevenstars.middleearth.features.inscription.network.InscriptionConfirmationPacket;
import net.sevenstars.middleearth.features.inscription.network.InscriptionWordUpdatePacket;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.block.shapingAnvil.ShapingAnvilBlockEntity;
import net.sevenstars.middleearth.features.smithing.network.AnvilIndexPacket;
import net.sevenstars.middleearth.features.smithing.recipe.AnvilShapingRecipe;
import net.sevenstars.middleearth.item.ToolItemsME;
import net.sevenstars.middleearth.utils.ItemTagsME;

import java.util.List;
import java.util.UUID;

/**
 * The anvil and inscription packets act only on the player's own open screen and only within its bounds: no anvil
 * screen or an index past the shapes changes nothing, an inscription word must be one the table offers (three at
 * most) and stays selectable after the catalyst is swapped, an inscription the player can't pay for uses up
 * nothing, and a catalyst with no charges of its own lasts exactly one inscription.
 */
public class ScreenPacketTests {
    private static final BlockPos BLOCK = new BlockPos(1, 1, 1);
    /** An unbreaking recipe's words, on an iron chisel, taking one level (data/middle-earth/recipe/inscription_unbreaking_1). */
    private static final List<String> UNBREAKING = List.of("resilient", "blessing");

    private static ServerPlayerEntity playerBeside(TestContext context, BlockPos absolute) {
        UUID id = UUID.randomUUID();
        ServerPlayerEntity player = FakePlayer.get(context.getWorld(), new GameProfile(id, "screen_" + id.toString().substring(0, 8)));
        player.setPosition(Vec3d.ofBottomCenter(absolute.up()));
        return player;
    }

    /** An anvil holding pieces that can take at least one shape. */
    private static ShapingAnvilBlockEntity loadedAnvil(TestContext context) {
        context.setBlockState(BLOCK, SmithingBlocks.TREATED_ANVIL.getDefaultState());
        ServerWorld world = context.getWorld();
        ShapingAnvilBlockEntity anvil = (ShapingAnvilBlockEntity) world.getBlockEntity(context.getAbsolutePos(BLOCK));
        context.assertTrue(anvil != null, "no anvil block entity");
        for (RecipeEntry<AnvilShapingRecipe> entry : world.getRecipeManager().getAllOfType(AnvilShapingRecipe.Type.INSTANCE)) {
            for (RegistryEntry<Item> item : entry.value().getIngredient().getMatchingItems().toList()) {
                anvil.setStack(0, new ItemStack(item, entry.value().getCount()));
                if (!anvil.shapes(world).isEmpty()) return anvil;
            }
        }
        context.assertTrue(false, "no anvil input takes a shape");
        return anvil;
    }

    @GameTest
    public void anAnvilIndexWithoutTheScreenChangesNothing(TestContext context) {
        ShapingAnvilBlockEntity anvil = loadedAnvil(context);
        ServerPlayerEntity player = playerBeside(context, context.getAbsolutePos(BLOCK));
        int before = anvil.outputIndex;
        AnvilIndexPacket.handle(player, new AnvilIndexPacket(0));
        context.assertTrue(anvil.chosen() == null && anvil.outputIndex == before, "a player with no anvil screen open picked a shape");
        context.complete();
    }

    @GameTest
    public void anOutOfRangeAnvilIndexChangesNothing(TestContext context) {
        ShapingAnvilBlockEntity anvil = loadedAnvil(context);
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = playerBeside(context, context.getAbsolutePos(BLOCK));
        player.currentScreenHandler = anvil.createMenu(1, player.getInventory(), player);
        try {
            int shapes = anvil.shapes(world).size();
            int before = anvil.outputIndex;
            AnvilIndexPacket.handle(player, new AnvilIndexPacket(shapes));
            AnvilIndexPacket.handle(player, new AnvilIndexPacket(Integer.MAX_VALUE));
            AnvilIndexPacket.handle(player, new AnvilIndexPacket(-2));
            context.assertTrue(anvil.chosen() == null && anvil.outputIndex == before, "an index past the shapes changed the anvil");
            AnvilIndexPacket.handle(player, new AnvilIndexPacket(0));
            context.assertTrue(anvil.chosen() != null, "a valid index did not pick a shape");
        } finally {
            player.currentScreenHandler = player.playerScreenHandler;
        }
        context.complete();
    }

    /** An inscription screen open on a table, holding lapis, an iron chisel and a diamond pickaxe. */
    private static InscriptionTableScreenHandler openTable(TestContext context, ServerPlayerEntity player) {
        return openTable(context, player, new ItemStack(Items.LAPIS_LAZULI));
    }

    private static InscriptionTableScreenHandler openTable(TestContext context, ServerPlayerEntity player, ItemStack catalyst) {
        context.setBlockState(BLOCK, InscriptionBlocks.INSCRIPTION_TABLE.getDefaultState());
        InscriptionTableScreenHandler table = new InscriptionTableScreenHandler(7, player.getInventory(),
                ScreenHandlerContext.create(context.getWorld(), context.getAbsolutePos(BLOCK)));
        player.currentScreenHandler = table;
        table.input.setStack(0, catalyst);
        table.input.setStack(1, new ItemStack(ToolItemsME.IRON_CHISEL));
        table.input.setStack(2, new ItemStack(Items.DIAMOND_PICKAXE));
        return table;
    }

    @GameTest
    public void aWordTheTableDoesNotOfferIsRefused(TestContext context) {
        ServerPlayerEntity player = playerBeside(context, context.getAbsolutePos(BLOCK));
        InscriptionTableScreenHandler table = openTable(context, player);
        try {
            context.assertFalse(table.getWords().contains("fierce"), "lapis offers a ruby word");
            InscriptionWordUpdatePacket.handle(player, new InscriptionWordUpdatePacket(table.syncId, true, "fierce"));
            InscriptionWordUpdatePacket.handle(player, new InscriptionWordUpdatePacket(table.syncId, true, "not_a_word"));
            context.assertTrue(table.selectedWords.isEmpty(), "took a word the table does not offer: " + table.selectedWords);
            InscriptionWordUpdatePacket.handle(player, new InscriptionWordUpdatePacket(table.syncId + 1, true, UNBREAKING.getFirst()));
            context.assertTrue(table.selectedWords.isEmpty(), "took a word for another screen");
            InscriptionWordUpdatePacket.handle(player, new InscriptionWordUpdatePacket(table.syncId, true, UNBREAKING.getFirst()));
            context.assertEquals(List.of(UNBREAKING.getFirst()), table.selectedWords, "an offered word");
        } finally {
            player.currentScreenHandler = player.playerScreenHandler;
        }
        context.complete();
    }

    @GameTest
    public void aFourthWordIsRefused(TestContext context) {
        List<String> offered = List.of("a", "b", "c", "d");
        context.assertTrue(InscriptionTableScreenHandler.mayAdd(List.of("a", "b"), "c", offered, null), "a third word was refused");
        context.assertFalse(InscriptionTableScreenHandler.mayAdd(List.of("a", "b", "c"), "d", offered, null), "a fourth word was taken");
        context.assertFalse(InscriptionTableScreenHandler.mayAdd(List.of("a"), "a", offered, null), "a word was taken twice");
        context.assertFalse(InscriptionTableScreenHandler.mayAdd(List.of(), "e", offered, null), "a word not offered was taken");
        context.assertFalse(InscriptionTableScreenHandler.mayAdd(List.of(), "b", offered, new byte[]{1, 0, 1, 1, 0}),
                "a struck-out word was taken");
        context.complete();
    }

    @GameTest
    public void aCatalystWithNoChargesLastsOneInscription(TestContext context) {
        ServerPlayerEntity player = playerBeside(context, context.getAbsolutePos(BLOCK));
        // the test pack tags sticks as catalysts: an item outside the table's own gem and lapis set
        ItemStack stick = new ItemStack(Items.STICK);
        context.assertTrue(stick.isIn(ItemTagsME.INSCRIPTION_CATALYSTS), "the test pack's stick is not a catalyst");
        InscriptionTableScreenHandler table = openTable(context, player, stick);
        try {
            for (String word : UNBREAKING) {
                InscriptionWordUpdatePacket.handle(player, new InscriptionWordUpdatePacket(table.syncId, true, word));
            }
            player.setExperienceLevel(5);
            InscriptionConfirmationPacket.handle(player, new InscriptionConfirmationPacket(table.syncId));
            context.assertFalse(table.input.getStack(2).getEnchantments().isEmpty(), "did not inscribe with a stick");
            context.assertTrue(table.input.getStack(0).isEmpty(), "the stick outlasted one inscription: " + table.input.getStack(0));
            context.assertFalse(stick.contains(DataComponentTypes.MAX_DAMAGE), "the stick took durability");
        } finally {
            player.currentScreenHandler = player.playerScreenHandler;
        }
        context.complete();
    }

    @GameTest
    public void wordsStaySelectableAfterTheCatalystIsSwapped(TestContext context) {
        ServerPlayerEntity player = playerBeside(context, context.getAbsolutePos(BLOCK));
        InscriptionTableScreenHandler table = openTable(context, player);
        try {
            table.input.setStack(0, ItemStack.EMPTY);
            table.input.setStack(0, new ItemStack(Items.LAPIS_LAZULI));
            for (String word : UNBREAKING) {
                InscriptionWordUpdatePacket.handle(player, new InscriptionWordUpdatePacket(table.syncId, true, word));
            }
            context.assertEquals(UNBREAKING, table.selectedWords, "the words after taking the catalyst out and back");
        } finally {
            player.currentScreenHandler = player.playerScreenHandler;
        }
        context.complete();
    }

    @GameTest
    public void anInscriptionWithTooFewLevelsUsesUpNothing(TestContext context) {
        ServerPlayerEntity player = playerBeside(context, context.getAbsolutePos(BLOCK));
        InscriptionTableScreenHandler table = openTable(context, player);
        try {
            for (String word : UNBREAKING) {
                InscriptionWordUpdatePacket.handle(player, new InscriptionWordUpdatePacket(table.syncId, true, word));
            }
            context.assertEquals(UNBREAKING, table.selectedWords, "the unbreaking words");
            player.setExperienceLevel(0);
            InscriptionConfirmationPacket.handle(player, new InscriptionConfirmationPacket(table.syncId));
            context.assertTrue(table.input.getStack(2).getEnchantments().isEmpty(), "inscribed with no levels");
            context.assertTrue(table.input.getStack(0).isOf(Items.LAPIS_LAZULI), "the catalyst was used up");
            context.assertEquals(0, table.input.getStack(1).getDamage(), "the chisel was worn");
            context.assertEquals(0, player.experienceLevel, "levels changed");

            player.setExperienceLevel(5);
            InscriptionConfirmationPacket.handle(player, new InscriptionConfirmationPacket(table.syncId));
            context.assertFalse(table.input.getStack(2).getEnchantments().isEmpty(), "did not inscribe with enough levels");
            context.assertTrue(player.experienceLevel < 5, "the inscription cost no levels");
            context.assertTrue(table.input.getStack(0).isEmpty(), "a catalyst with no charges outlasted one inscription");
        } finally {
            player.currentScreenHandler = player.playerScreenHandler;
        }
        context.complete();
    }
}
