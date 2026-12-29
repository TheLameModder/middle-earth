package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryOps;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.storage.NbtReadView;
import net.minecraft.test.TestContext;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.smithing.rack.SmithingRacks;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlock;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlockEntity;

/** Weapon racks: how many weapons each holds, the slot layout, which way weapons hang, and spilling extra saved weapons. */
public class WeaponRackTests {
    private static final BlockPos RACK = new BlockPos(1, 2, 1);
    private static final int SAVED_WEAPONS = 5;

    private static WeaponRackBlockEntity place(TestContext context, Block block) {
        context.setBlockState(RACK, block.getDefaultState());
        return (WeaponRackBlockEntity) context.getWorld().getBlockEntity(context.getAbsolutePos(RACK));
    }

    private static int fill(TestContext context, WeaponRackBlockEntity rack, PlayerEntity player) {
        int racked = 0;
        for (int i = 0; i < 4; i++) if (rack.put(context.getWorld(), player, new ItemStack(Items.IRON_SWORD))) racked++;
        return racked;
    }

    @GameTest
    public void eachRackHoldsItsOwnCount(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        context.assertEquals(2, fill(context, place(context, SmithingRacks.WEAPON_RACK), player), "the one-block rack holds two");
        context.assertEquals(3, fill(context, place(context, SmithingRacks.WEAPON_RACK_DOUBLE), player), "the long rack holds three");
        context.complete();
    }

    @GameTest
    public void slotsRunInOrderInsideTheRack(TestContext context) {
        checkSlots(context, (WeaponRackBlock) SmithingRacks.WEAPON_RACK, 16);
        checkSlots(context, (WeaponRackBlock) SmithingRacks.WEAPON_RACK_DOUBLE, 32);
        context.complete();
    }

    private static void checkSlots(TestContext context, WeaponRackBlock rack, float width) {
        float[] slots = rack.slots();
        for (int i = 0; i < slots.length; i++) {
            context.assertTrue(slots[i] > 0 && slots[i] < width, "slot " + i + " sits inside the rack");
            if (i > 0) context.assertTrue(slots[i] > slots[i - 1], "slots run west to east");
        }
    }

    @GameTest
    public void swordsHangBladeDownAndPolearmsStandHeadUp(TestContext context) {
        ItemStack glaive = new ItemStack(Registries.ITEM.get(MiddleEarth.id("lorien_glaive")));
        context.assertTrue(new ItemStack(Items.IRON_SWORD).isIn(SmithingRacks.RACK_BLADE_DOWN), "a sword is racked blade-down");
        context.assertTrue(glaive.isIn(SmithingRacks.RACK_BLADE_DOWN) && glaive.isIn(SmithingRacks.RACK_HEAD_UP), "the glaive is a sword kept head-up");
        context.assertFalse(new ItemStack(Items.IRON_AXE).isIn(SmithingRacks.RACK_BLADE_DOWN), "an axe stands head-up");
        context.complete();
    }

    @GameTest
    public void weaponsSavedPastTheSlotsSpillOnNextUse(TestContext context) {
        WeaponRackBlockEntity rack = place(context, SmithingRacks.WEAPON_RACK);
        RegistryWrapper.WrapperLookup registries = context.getWorld().getRegistryManager();
        NbtCompound saved = new NbtCompound();
        RegistryOps<NbtElement> ops = registries.getOps(NbtOps.INSTANCE);
        for (int i = 0; i < SAVED_WEAPONS; i++)
            saved.put("weapon" + i, ItemStack.CODEC.encodeStart(ops, new ItemStack(Items.IRON_SWORD)).getOrThrow());
        rack.read(NbtReadView.create(ErrorReporter.EMPTY, registries, saved));
        context.assertFalse(rack.weapon(0).isEmpty() || rack.weapon(1).isEmpty(), "the rack's own two slots load");

        BlockPos abs = context.getAbsolutePos(RACK);
        Box around = new Box(abs).expand(2);
        context.assertTrue(context.getWorld().getEntitiesByType(EntityType.ITEM, around, e -> true).isEmpty(), "nothing drops on load");
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        rack.take(context.getWorld(), player, Vec3d.ofCenter(abs));
        int dropped = context.getWorld().getEntitiesByType(EntityType.ITEM, around, e -> true).size();
        context.assertEquals(SAVED_WEAPONS - 2, dropped, "the three extra weapons drop as items when the rack is next used");
        context.assertTrue(rack.weapon(0).isEmpty() != rack.weapon(1).isEmpty(), "the click still takes one racked weapon");
        context.complete();
    }
}
