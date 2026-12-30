package net.sevenstars.middleearth.features.storage.goods;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * A box that holds one kind of goods and shows it filling up: the open goods crate (ten stacks) and the basket (five).
 * Using it with goods puts the held stack in, and a second use straight after puts in every matching stack the player
 * carries; an empty hand takes a stack back out, or one item when sneaking. Breaking it spills the contents.
 */
public class GoodsBoxBlock extends Block implements BlockEntityProvider {
    public static final MapCodec<GoodsBoxBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        Kind.CODEC.fieldOf("kind").forGetter(GoodsBoxBlock::kind),
        createSettingsCodec()
    ).apply(instance, GoodsBoxBlock::new));

    /** What a box holds and how its fill shows; the geometry the client draws on is in the box's model. */
    public enum Kind implements StringIdentifiable {
        CRATE("crate", 10, 8, GoodsTags.CRATE_STORABLE, Block.createCuboidShape(0, 0, 0, 16, 14, 16)),
        BASKET("basket", 5, 5, GoodsTags.BASKET_STORABLE,
            VoxelShapes.union(Block.createCuboidShape(3, 0, 3, 13, 7, 13), Block.createCuboidShape(2, 7, 2, 14, 10, 14)));

        public static final Codec<Kind> CODEC = StringIdentifiable.createCodec(Kind::values);

        private final String name;
        private final int stacks, steps;
        private final TagKey<Item> storable;
        private final VoxelShape shape;

        Kind(String name, int stacks, int steps, TagKey<Item> storable, VoxelShape shape) {
            this.name = name;
            this.stacks = stacks;
            this.steps = steps;
            this.storable = storable;
            this.shape = shape;
        }

        public int stacks() {
            return stacks;
        }

        public int steps() {
            return steps;
        }

        public TagKey<Item> storable() {
            return storable;
        }

        @Override
        public String asString() {
            return name;
        }
    }

    private final Kind kind;

    public GoodsBoxBlock(Kind kind, Settings settings) {
        super(settings);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new GoodsBoxBlockEntity(pos, state);
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player,
                                         Hand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !stack.isIn(kind.storable)) return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
        if (player instanceof ServerPlayerEntity server && world.getBlockEntity(pos) instanceof GoodsBoxBlockEntity box) {
            box.putIn(server, hand);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!player.getMainHandStack().isEmpty()) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity server && world.getBlockEntity(pos) instanceof GoodsBoxBlockEntity box) {
            box.useEmptyHanded(server, player.isSneaking());
        }
        return ActionResult.SUCCESS;
    }

    // the block entity spills the goods; this tells comparators the box is gone
    @Override
    protected void onStateReplaced(BlockState state, ServerWorld world, BlockPos pos, boolean moved) {
        ItemScatterer.onStateReplaced(state, world, pos);
    }

    @Override
    protected boolean hasComparatorOutput(BlockState state) {
        return true;
    }

    @Override
    protected int getComparatorOutput(BlockState state, World world, BlockPos pos, Direction direction) {
        return world.getBlockEntity(pos) instanceof GoodsBoxBlockEntity box ? box.comparatorLevel() : 0;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return kind.shape;
    }
}
