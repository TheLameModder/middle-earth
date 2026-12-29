package net.sevenstars.middleearth.block.special.doors;

import net.sevenstars.middleearth.item.ResourceItemsME;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class LargeThickDoor3x2 extends LargeThickDoorBlock {
    public static final IntProperty PART = IntProperty.of("part", 0, 5);

    public LargeThickDoor3x2(Settings settings) {
        super(settings);
        this.doorHeight = 3;
        this.doorWidth  = 2;
    }

    @Override
    public IntProperty getPart() {
        return PART;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if(state.get(PART) == 4 && player.getMainHandStack().getItem() == ResourceItemsME.DWARVEN_KEY){
            return super.onUse(state, world, pos, player, hit);
        } else {
            return ActionResult.PASS;
        }
    }
}
