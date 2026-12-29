package net.sevenstars.middleearth.features.ruinworks;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.special.pots.MendedPotBlock;
import net.sevenstars.middleearth.common.feature.Feature;
import net.sevenstars.middleearth.common.registration.BlockRegistrar;
import net.sevenstars.middleearth.common.registration.ItemRegistrar;
import net.sevenstars.middleearth.datageneration.content.TranslationEntries;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStations;
import net.sevenstars.middleearth.item.utils.ItemGroupsME;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Ruin pottery: the broken vessels lying in the old sites, the culture shards found with them, and mending them back
 * whole, a shard at a time in place ({@link BrokenVesselBlock}) or in the crafting grid ({@link MendVesselRecipe}).
 * Crouch-using a shard on a block top starts a new broken vessel. Which shard mends which vessel, and what it becomes,
 * is data ({@link RuinVessel}), synced so the client can predict a mend. The ruined forges, anvils and foundries
 * mended in place are {@link RuinStations}.
 */
public class RuinWorks implements Feature {
    public static final RegistryKey<Registry<RuinVessel>> VESSEL = RegistryKey.ofRegistry(MiddleEarth.id("ruin_vessel"));

    public static final Item EREGION_POTTERY_SHARD = shard("eregion_pottery_shard");
    public static final Item FEANOREAN_POTTERY_SHARD = shard("feanorean_pottery_shard");
    public static final Item CARDOLAN_POTTERY_SHARD = shard("cardolan_pottery_shard");
    public static final Item DWARVEN_POTTERY_SHARD = shard("dwarven_pottery_shard");

    // the vessels only mending makes; each holds one stack and shatters like a decorated pot
    public static final Block HOLLY_AMPHORA = mendedPot("holly_amphora", Block.createCuboidShape(4, 0, 4, 12, 16, 12));
    public static final Block RATION_JAR = mendedPot("ration_jar", Block.createCuboidShape(4, 0, 4, 12, 11, 12));
    public static final Block BURIAL_URN = mendedPot("burial_urn", Block.createCuboidShape(3, 0, 3, 13, 14, 13));

    // shard counts: vases 8, the ration jar 10, the amphora and the urn 12
    public static final BrokenVesselBlock BROKEN_NOLDORIN_VASE = broken("broken_noldorin_vase", 8);
    public static final BrokenVesselBlock BROKEN_HOLLY_AMPHORA = broken("broken_holly_amphora", 12);
    public static final BrokenVesselBlock BROKEN_RATION_JAR = broken("broken_ration_jar", 10);
    public static final BrokenVesselBlock BROKEN_BURIAL_URN = broken("broken_burial_urn", 12);
    public static final BrokenVesselBlock BROKEN_DWARVEN_VASE = broken("broken_dwarven_vase", 8);

    public static final List<BrokenVesselBlock> BROKEN = List.of(BROKEN_NOLDORIN_VASE, BROKEN_HOLLY_AMPHORA,
        BROKEN_RATION_JAR, BROKEN_BURIAL_URN, BROKEN_DWARVEN_VASE);
    public static final List<Block> MENDED_POTS = List.of(HOLLY_AMPHORA, RATION_JAR, BURIAL_URN);

    private static final int BROKEN_STACK = 16;
    private static final float BROKEN_STRENGTH = 0.5F;
    private static final float START_VOLUME = 1.0F, START_PITCH = 0.8F;

    /** Tooltip lines: how many shards a broken vessel holds, and that a pot was mended. */
    public static final String SHARDS_KEY = "tooltip." + MiddleEarth.MOD_ID + ".broken_vessel.shards";
    public static final String MENDED_KEY = "tooltip." + MiddleEarth.MOD_ID + ".vessel.mended";

    private static final Map<String, String> NAMES = Map.ofEntries(
        // the other shards take their names from their ids
        Map.entry(itemKey("feanorean_pottery_shard"), "Fëanorean Pottery Shard"),
        Map.entry(blockKey("broken_noldorin_vase"), "Broken Noldorin Vase"),
        Map.entry(blockKey("broken_holly_amphora"), "Broken Holly Amphora"),
        Map.entry(blockKey("broken_ration_jar"), "Broken Ration Jar"),
        Map.entry(blockKey("broken_burial_urn"), "Broken Burial Urn"),
        Map.entry(blockKey("broken_dwarven_vase"), "Broken Dwarven Vase"),
        Map.entry(blockKey("holly_amphora"), "Holly Amphora"),
        Map.entry(blockKey("ration_jar"), "Ration Jar"),
        Map.entry(blockKey("burial_urn"), "Burial Urn"),
        Map.entry(SHARDS_KEY, "%s of %s shards"),
        Map.entry(MENDED_KEY, "Mended"));

    @Override
    public void register() {
        TranslationEntries.itemEntries.remove(FEANOREAN_POTTERY_SHARD);
        NAMES.forEach(TranslationEntries.manualEntries::put);
        DynamicRegistries.registerSynced(VESSEL, RuinVessel.CODEC);
        Registry.register(Registries.RECIPE_SERIALIZER, MiddleEarth.id("mend_vessel"), MendVesselRecipe.SERIALIZER);
        MENDED_POTS.forEach(BlockEntityType.DECORATED_POT::addSupportedBlock);
        UseBlockCallback.EVENT.register(RuinWorks::startPot);
        RuinStations.register();
    }

    /**
     * Crouch-using a culture's shard sets a broken vessel holding that one shard: into the block used if it is
     * replaceable (grass, snow), otherwise on top of it, under the same build checks a placed block gets.
     */
    private static ActionResult startPot(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSpectator() || !player.isSneaking() || stack.isEmpty()) return ActionResult.PASS;
        Optional<RuinVessel> vessel = RuinVessel.ofShard(world.getRegistryManager(), stack.getItem());
        if (vessel.isEmpty()) return ActionResult.PASS;
        BlockPos pos = world.getBlockState(hit.getBlockPos()).isReplaceable() ? hit.getBlockPos() : hit.getBlockPos().up();
        if (!pos.equals(hit.getBlockPos()) && hit.getSide() != Direction.UP) return ActionResult.PASS;
        BlockState placed = vessel.get().broken().getDefaultState()
            .with(BrokenVesselBlock.WATERLOGGED, world.getFluidState(pos).isOf(Fluids.WATER));
        if (!world.getBlockState(pos).isReplaceable() || !world.canPlace(placed, pos, ShapeContext.of(player))
            || !world.canEntityModifyAt(player, pos) || !player.canPlaceOn(pos, Direction.UP, stack)) {
            return ActionResult.PASS;
        }
        if (world.isClient()) return ActionResult.SUCCESS;
        world.setBlockState(pos, placed, Block.NOTIFY_ALL);
        world.emitGameEvent(player, GameEvent.BLOCK_PLACE, pos);
        stack.decrementUnlessCreative(1, player);
        world.playSound(null, pos, SoundEvents.BLOCK_DECORATED_POT_INSERT, SoundCategory.BLOCKS, START_VOLUME, START_PITCH);
        return ActionResult.SUCCESS;
    }

    private static Item shard(String name) {
        return ItemRegistrar.register(name, Item::new, new Item.Settings(), ItemGroupsME.RESOURCES_CONTENTS);
    }

    private static BrokenVesselBlock broken(String name, int whole) {
        BrokenVesselBlock block = (BrokenVesselBlock) BlockRegistrar.register(name, settings -> new BrokenVesselBlock(settings, whole),
            AbstractBlock.Settings.create().strength(BROKEN_STRENGTH).sounds(BlockSoundGroup.DECORATED_POT).nonOpaque()
                .pistonBehavior(PistonBehavior.DESTROY));
        item(name, block, new Item.Settings().maxCount(BROKEN_STACK));
        return block;
    }

    private static Block mendedPot(String name, VoxelShape shape) {
        Block block = BlockRegistrar.register(name, settings -> new MendedPotBlock(settings, shape),
            AbstractBlock.Settings.copy(Blocks.DECORATED_POT).nonOpaque());
        item(name, block, new Item.Settings());
        return block;
    }

    // registered by hand so the item keeps the block's name and the stack size it is given
    private static void item(String name, Block block, Item.Settings settings) {
        var key = BlockRegistrar.keyOfItem(name);
        Item item = Registry.register(Registries.ITEM, key, new BlockItem(block, settings.useBlockPrefixedTranslationKey().registryKey(key)));
        Item.BLOCK_ITEMS.put(block, item);
        ItemGroupsME.DECORATIVES_BLOCKS_CONTENT.add(item.getDefaultStack());
    }

    private static String itemKey(String name) {
        return "item." + MiddleEarth.MOD_ID + "." + name;
    }

    private static String blockKey(String name) {
        return "block." + MiddleEarth.MOD_ID + "." + name;
    }
}
