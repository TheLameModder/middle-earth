package net.sevenstars.middleearth.test;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ComparatorBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ComparatorBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.storage.StorageBlocks;
import net.sevenstars.middleearth.features.storage.goods.GoodsBoxBlockEntity;
import net.sevenstars.middleearth.features.storage.goods.GoodsSpriteList;
import net.sevenstars.middleearth.features.storage.goods.GoodsTags;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The goods crate and basket in a world: each takes only its own kind of goods, one item at a time and only plain
 * stacks; a hopper fills one and the Transfer API drains it; a comparator reads its fill, even through a solid block,
 * and drops to 0 when the box is broken; breaking it spills every item; its contents survive a save; a quick second use
 * puts in every matching stack the player carries; and the shipped goods-sprite list matches what a crate can hold.
 */
public class GoodsBoxTests {
    private static final BlockPos AT = new BlockPos(1, 1, 1);
    private static final int STACK = 64, CRATE_APPLES = 10 * STACK;
    private static final String SPRITE_LIST = "assets/middle-earth/goods/sprites.json";

    private static GoodsBoxBlockEntity crate(TestContext context) {
        context.setBlockState(AT, StorageBlocks.GOODS_CRATE);
        return context.getBlockEntity(AT, GoodsBoxBlockEntity.class);
    }

    private static boolean refusedAs(Text refusal, String key) {
        return refusal != null && refusal.getContent() instanceof TranslatableTextContent t && t.getKey().endsWith(key);
    }

    @GameTest
    public void eachBoxTakesOnlyItsOwnGoodsOneItemAtATime(TestContext context) {
        GoodsBoxBlockEntity crate = crate(context);
        context.assertTrue(crate.insert(new ItemStack(Items.IRON_INGOT, STACK), STACK) == STACK, "a crate takes iron");
        context.assertTrue(refusedAs(crate.refusal(new ItemStack(Items.GOLD_INGOT)), "holds_only"), "a crate of iron refuses gold");
        context.assertTrue(refusedAs(crate.refusal(new ItemStack(Items.IRON_SWORD)), "not_storable"), "tools don't go in");
        context.setBlockState(AT.east(), StorageBlocks.GOODS_BASKET);
        GoodsBoxBlockEntity basket = context.getBlockEntity(AT.east(), GoodsBoxBlockEntity.class);
        context.assertTrue(basket.insert(new ItemStack(Items.IRON_INGOT, 8), 8) == 0, "a basket refuses iron");
        context.assertTrue(basket.insert(new ItemStack(Items.APPLE, STACK), STACK) == STACK, "a basket takes apples");
        context.complete();
    }

    @GameTest
    public void aStackWithComponentsIsRefused(TestContext context) {
        GoodsBoxBlockEntity crate = crate(context);
        ItemStack named = new ItemStack(Items.APPLE, 4);
        named.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Golden Delicious"));
        context.assertTrue(refusedAs(crate.refusal(named), "plain_only"), "a named apple is refused");
        context.assertTrue(crate.insert(named, 4) == 0 && crate.isEmpty(), "and nothing goes in");
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = crate.storage().insert(ItemVariant.of(named), 4, transaction);
            context.assertTrue(moved == 0, "automation is held to the same rule");
        }
        context.complete();
    }

    @GameTest(maxTicks = 100)
    public void aHopperFillsItAndTheTransferApiDrainsIt(TestContext context) {
        GoodsBoxBlockEntity crate = crate(context);
        context.setBlockState(AT.up(), Blocks.HOPPER);
        context.getBlockEntity(AT.up(), HopperBlockEntity.class).setStack(0, new ItemStack(Items.APPLE, 5));
        context.runAtTick(80, () -> {
            context.assertTrue(crate.count() == 5 && crate.item() == Items.APPLE, "the hopper moved 5 apples in, found " + crate.count());
            Storage<ItemVariant> side = ItemStorage.SIDED.find(context.getWorld(), context.getAbsolutePos(AT), Direction.DOWN);
            context.assertTrue(side != null, "the crate is found through the Transfer API");
            try (Transaction transaction = Transaction.openOuter()) {
                long moved = side.extract(ItemVariant.of(Items.APPLE), 2, transaction);
                transaction.commit();
                context.assertTrue(moved == 2 && crate.count() == 3, "2 apples drawn off, 3 left");
            }
            context.complete();
        });
    }

    @GameTest
    public void aComparatorReadsTheFill(TestContext context) {
        GoodsBoxBlockEntity crate = crate(context);
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(AT);
        context.assertTrue(world.getBlockState(pos).getComparatorOutput(world, pos, Direction.NORTH) == 0, "empty reads 0");
        crate.insert(new ItemStack(Items.APPLE), 1);
        context.assertTrue(world.getBlockState(pos).getComparatorOutput(world, pos, Direction.NORTH) == 1, "one apple reads 1");
        for (int i = 0; i < CRATE_APPLES / STACK; i++) crate.insert(new ItemStack(Items.APPLE, STACK), STACK);
        context.assertTrue(crate.count() == CRATE_APPLES, "a crate holds ten stacks, found " + crate.count());
        context.assertTrue(world.getBlockState(pos).getComparatorOutput(world, pos, Direction.NORTH) == 15, "full reads 15");
        context.complete();
    }

    @GameTest(maxTicks = 40)
    public void aComparatorThroughASolidBlockDropsWhenTheBoxIsBroken(TestContext context) {
        GoodsBoxBlockEntity crate = crate(context);
        // placed in world positions: the test context's relative positions turn half round even in an unturned test
        ServerWorld world = context.getWorld();
        BlockPos box = context.getAbsolutePos(AT);
        BlockPos reader = box.east(2);
        world.setBlockState(box.east(), Blocks.STONE.getDefaultState());
        world.setBlockState(reader.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(reader, Blocks.COMPARATOR.getDefaultState().with(ComparatorBlock.FACING, Direction.WEST));
        for (int i = 0; i < CRATE_APPLES / STACK; i++) crate.insert(new ItemStack(Items.APPLE, STACK), STACK);
        context.runAtTick(10, () -> {
            int full = ((ComparatorBlockEntity) world.getBlockEntity(reader)).getOutputSignal();
            context.assertTrue(full == 15, "the comparator reads the full crate through the stone, found " + full);
            world.setBlockState(box, Blocks.AIR.getDefaultState());
        });
        context.runAtTick(20, () -> {
            int gone = ((ComparatorBlockEntity) world.getBlockEntity(reader)).getOutputSignal();
            context.assertTrue(gone == 0, "the comparator drops once the crate is broken, found " + gone);
            context.complete();
        });
    }

    @GameTest
    public void breakingSpillsEveryItem(TestContext context) {
        GoodsBoxBlockEntity crate = crate(context);
        crate.insert(new ItemStack(Items.IRON_INGOT, STACK), STACK);
        crate.insert(new ItemStack(Items.IRON_INGOT, STACK), STACK);
        crate.insert(new ItemStack(Items.IRON_INGOT, 2), 2);
        context.setBlockState(AT, Blocks.AIR);
        context.expectItemsAt(Items.IRON_INGOT, AT, 2, 2 * STACK + 2);
        context.complete();
    }

    @GameTest
    public void theContentsSurviveASave(TestContext context) {
        GoodsBoxBlockEntity crate = crate(context);
        crate.insert(new ItemStack(Items.APPLE, 52), 52);
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(AT);
        BlockState state = world.getBlockState(pos);
        NbtCompound saved = crate.createNbtWithIdentifyingData(world.getRegistryManager());
        BlockEntity loaded = BlockEntity.createFromNbt(pos, state, saved, world.getRegistryManager());
        context.assertTrue(loaded instanceof GoodsBoxBlockEntity box && box.item() == Items.APPLE && box.count() == 52,
            "52 apples are read back");
        GoodsBoxBlockEntity empty = new GoodsBoxBlockEntity(pos, state);
        BlockEntity reloaded = BlockEntity.createFromNbt(pos, state, empty.createNbtWithIdentifyingData(world.getRegistryManager()),
            world.getRegistryManager());
        context.assertTrue(reloaded instanceof GoodsBoxBlockEntity box && box.isEmpty(), "an empty box reads back empty");
        context.complete();
    }

    @GameTest
    public void aQuickSecondUsePutsInEveryMatchingStack(TestContext context) {
        crate(context);
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(AT);
        UUID id = UUID.randomUUID();
        ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(id, "goods_" + id.toString().substring(0, 8)));
        player.setPosition(Vec3d.ofBottomCenter(pos.up()));
        for (int slot = 0; slot < 3; slot++) player.getInventory().setStack(slot, new ItemStack(Items.APPLE, STACK));
        player.getInventory().setStack(3, new ItemStack(Items.IRON_INGOT, 5));
        player.getInventory().setSelectedSlot(0);
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
        world.getBlockState(pos).onUseWithItem(player.getMainHandStack(), world, player, Hand.MAIN_HAND, hit);
        GoodsBoxBlockEntity box = context.getBlockEntity(AT, GoodsBoxBlockEntity.class);
        context.assertTrue(box.count() == STACK && player.getMainHandStack().isEmpty(), "the first use puts in the held stack");
        world.getBlockState(pos).onUse(world, player, hit);
        context.assertTrue(box.count() == 3 * STACK, "the second use puts in the other apples, found " + box.count());
        context.assertTrue(player.getInventory().getStack(3).getCount() == 5, "the iron stays with the player");
        context.complete();
    }

    // datagen writes the list the client's atlas reads from the crate tag (which takes in the basket's); this checks the
    // shipped list against the tag as the game resolves it, and names every id that differs
    @GameTest
    public void theGoodsSpriteListMatchesWhatACrateCanHold(TestContext context) throws IOException {
        Path file = FabricLoader.getInstance().getModContainer(MiddleEarth.MOD_ID).orElseThrow().findPath(SPRITE_LIST).orElseThrow();
        GoodsSpriteList list;
        try (Reader reader = Files.newBufferedReader(file)) {
            list = GoodsSpriteList.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
        Set<String> listed = new TreeSet<>();
        for (Identifier id : list.items()) listed.add(id.toString());
        Set<String> storable = new TreeSet<>();
        for (RegistryEntry<Item> entry : Registries.ITEM.iterateEntries(GoodsTags.CRATE_STORABLE)) {
            Identifier id = Registries.ITEM.getId(entry.value());
            if (list.namespaces().contains(id.getNamespace())) storable.add(id.toString());
        }
        Set<String> toAdd = new TreeSet<>(storable);
        toAdd.removeAll(listed);
        Set<String> toRemove = new TreeSet<>(listed);
        toRemove.removeAll(storable);
        context.assertTrue(toAdd.isEmpty() && toRemove.isEmpty(),
            SPRITE_LIST + " is out of step with the crate tag; add " + toAdd + ", remove " + toRemove);
        context.complete();
    }
}
