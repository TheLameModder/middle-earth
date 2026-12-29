package net.sevenstars.middleearth.block.special.statues;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldEvents;
import org.jetbrains.annotations.Nullable;

/**
 * What a held item does to a statue on right-click. A chisel wears it down one condition, moss grows on it, shears
 * clear the moss again (dropping nothing, so moss can't be multiplied), and a brush ages it. A brush does this in a
 * single click rather than the held brushing archaeology uses. Each applies only to statues in
 * {@link Statues#CHISELABLE}, and only when it would change something.
 */
enum StatueWork {
    CHISEL {
        @Override
        boolean applies(ItemStack stack, BlockState state) {
            return stack.isIn(Statues.CHISELS) && !state.get(StatueBlock.CONDITION).isLast();
        }

        @Override
        BlockState change(BlockState state) {
            return state.with(StatueBlock.CONDITION, state.get(StatueBlock.CONDITION).next());
        }

        @Override
        void playSound(ServerWorld world, BlockPos pos, BlockState state) {
            // chips fly with the stone's own breaking sound
            world.syncWorldEvent(WorldEvents.BLOCK_BROKEN, pos, Block.getRawIdFromState(state));
        }
    },
    MOSS {
        @Override
        boolean applies(ItemStack stack, BlockState state) {
            return stack.isIn(Statues.MOSS) && !state.get(StatueBlock.MOSSY);
        }

        @Override
        BlockState change(BlockState state) {
            return state.with(StatueBlock.MOSSY, true);
        }

        @Override
        void spend(ItemStack stack, PlayerEntity player, Hand hand) {
            stack.decrementUnlessCreative(1, player);
        }

        @Override
        void playSound(ServerWorld world, BlockPos pos, BlockState state) {
            world.playSound(null, pos, SoundEvents.BLOCK_MOSS_PLACE, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
    },
    SHEARS {
        @Override
        boolean applies(ItemStack stack, BlockState state) {
            return stack.isOf(Items.SHEARS) && state.get(StatueBlock.MOSSY);
        }

        @Override
        BlockState change(BlockState state) {
            return state.with(StatueBlock.MOSSY, false);
        }

        @Override
        void playSound(ServerWorld world, BlockPos pos, BlockState state) {
            world.playSound(null, pos, SoundEvents.ITEM_SHEARS_SNIP, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
    },
    BRUSH {
        @Override
        boolean applies(ItemStack stack, BlockState state) {
            return stack.isOf(Items.BRUSH) && !state.get(StatueBlock.AGED);
        }

        @Override
        BlockState change(BlockState state) {
            return state.with(StatueBlock.AGED, true);
        }

        @Override
        void playSound(ServerWorld world, BlockPos pos, BlockState state) {
            world.playSound(null, pos, SoundEvents.ITEM_BRUSH_BRUSHING_GENERIC, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
    };

    private static final StatueWork[] ALL = values();

    abstract boolean applies(ItemStack stack, BlockState state);

    /** The statue's new state; only the worked property changes. */
    abstract BlockState change(BlockState state);

    abstract void playSound(ServerWorld world, BlockPos pos, BlockState state);

    /** Tools lose one durability; vanilla skips this in creative. */
    void spend(ItemStack stack, PlayerEntity player, Hand hand) {
        stack.damage(1, player, hand);
    }

    static @Nullable StatueWork matching(ItemStack stack, BlockState state) {
        if (!state.isIn(Statues.CHISELABLE)) return null;
        for (StatueWork work : ALL) {
            if (work.applies(stack, state)) return work;
        }
        return null;
    }
}
