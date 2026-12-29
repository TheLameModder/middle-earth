package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.StackWithSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.storage.NbtReadView;
import net.minecraft.test.TestContext;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.StoneTransitionsME;
import net.sevenstars.middleearth.features.building.StoneBlockSetRegistryME;
import net.sevenstars.middleearth.registries.RegistryAliasesME;

import java.util.function.IntFunction;

/**
 * Dropped and renamed content still loads in old worlds: each dropped flecked stone and stone gravel comes back as its
 * replacement, block, item and chunk palette entry alike, and the renamed Himring biomes decode from their old names.
 * The rock bands left are real rocks: chert where limestone or chalk meets another rock, none elsewhere. Retired mobs
 * leave nothing behind: their types and eggs are gone, and old eggs in saved containers load as empty slots.
 */
public class RetiredContentTests {
    // mobs dropped with nothing in their place: saved ones and their eggs simply go
    private static final String[] RETIRED_MOBS = {"heron", "wild_boar"};

    @GameTest
    public void droppedBlocksLoadAsTheirReplacements(TestContext context) {
        for (RegistryAliasesME.RemovedAlias alias : RegistryAliasesME.removedBlocks) {
            Block replacement = Registries.BLOCK.get(alias.newId());
            context.assertTrue(replacement != Blocks.AIR && Registries.BLOCK.getId(replacement).equals(alias.newId()),
                    alias.newId() + " is not a block");
            for (String namespace : new String[]{MiddleEarth.MOD_ID, MiddleEarth.OLD_MOD_ID}) {
                Identifier old = Identifier.of(namespace, alias.oldName());
                context.assertTrue(Registries.BLOCK.get(old) == replacement, old + " loads as " + Registries.BLOCK.get(old));
                context.assertTrue(Registries.ITEM.get(old) != Items.AIR && Registries.ITEM.get(old) == replacement.asItem(),
                        "the " + old + " item loads as " + Registries.ITEM.get(old));
                assertSavedState(context, old, replacement);
            }
        }
        context.complete();
    }

    @GameTest
    public void renamedBiomesDecodeFromOldNames(TestContext context) {
        Registry<Biome> biomes = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        RegistryAliasesME.renamedBiomes.forEach((oldName, newName) -> {
            // the alias is only added once the new biome has loaded, so a missing biome file shows up here
            context.assertTrue(biomes.getEntry(MiddleEarth.id(newName)).isPresent(), newName + " is not a loaded biome");
            RegistryEntry<Biome> decoded = biomes.getEntryCodec()
                    .parse(NbtOps.INSTANCE, NbtString.of(MiddleEarth.id(oldName).toString())).result().orElse(null);
            context.assertTrue(decoded != null && decoded.matchesId(MiddleEarth.id(newName)),
                    oldName + " decodes as " + (decoded == null ? "nothing" : decoded.getIdAsString()) + ", not " + newName);
        });
        context.complete();
    }

    @GameTest
    public void bandsAreRealRocks(TestContext context) {
        Block chert = StoneBlockSetRegistryME.CHERT_SET.baseBlocks.base();
        Block limestone = StoneBlockSetRegistryME.LIMESTONE_SET.baseBlocks.base();
        Block chalk = StoneBlockSetRegistryME.CHALK_SET.baseBlocks.base();
        assertBand(context, limestone, Blocks.STONE, chert);
        assertBand(context, Blocks.STONE, limestone, chert);
        assertBand(context, chalk, limestone, chert);
        assertBand(context, Blocks.GRANITE, Blocks.STONE, null);
        assertBand(context, Blocks.DEEPSLATE, StoneBlockSetRegistryME.NURGON_SET.baseBlocks.base(), null);
        context.complete();
    }

    private static void assertBand(TestContext context, Block a, Block b, Block expected) {
        BlockState band = StoneTransitionsME.between(a, b);
        boolean ok = expected == null ? band == null : band != null && band.isOf(expected);
        context.assertTrue(ok, "between " + a + " and " + b + " lies " + band + ", not " + expected);
    }

    @GameTest
    public void retiredMobsAndTheirEggsAreGone(TestContext context) {
        for (String mob : RETIRED_MOBS)
            for (String namespace : new String[]{MiddleEarth.MOD_ID, MiddleEarth.OLD_MOD_ID}) {
                Identifier type = Identifier.of(namespace, mob), egg = Identifier.of(namespace, mob + "_spawn_egg");
                context.assertTrue(!Registries.ENTITY_TYPE.containsId(type), type + " is still an entity type");
                context.assertTrue(!Registries.ITEM.containsId(egg), egg + " is still an item");
            }
        context.complete();
    }

    // Old eggs in a saved chest or player inventory leave their slots empty; the rest of the container still loads,
    // and the bad stacks go to the error report, logged once per container, rather than failing the load
    @GameTest
    public void retiredEggsLoadAsEmptySlots(TestContext context) {
        RegistryWrapper.WrapperLookup registries = context.getWorld().getRegistryManager();
        NbtCompound saved = new NbtCompound();
        saved.put("Items", retiredEggsAndAStick());

        BlockPos pos = new BlockPos(0, 1, 0);
        context.setBlockState(pos, Blocks.CHEST);
        ChestBlockEntity chest = context.getBlockEntity(pos, ChestBlockEntity.class);
        ErrorReporter.Impl chestErrors = new ErrorReporter.Impl();
        chest.read(NbtReadView.create(chestErrors, registries, saved));
        assertOnlyTheStickLoaded(context, "chest", chest::getStack, chest.size(), chestErrors);

        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        NbtCompound playerData = new NbtCompound();
        playerData.put("Inventory", retiredEggsAndAStick());
        ErrorReporter.Impl playerErrors = new ErrorReporter.Impl();
        player.getInventory().readData(NbtReadView.create(playerErrors, registries, playerData).getTypedListView("Inventory", StackWithSlot.CODEC));
        assertOnlyTheStickLoaded(context, "player inventory", player.getInventory()::getStack, player.getInventory().size(), playerErrors);
        context.complete();
    }

    // an egg of each retired mob in slots 0 and 1, and a stick in slot 2 that has to survive them
    private static NbtList retiredEggsAndAStick() {
        NbtList items = new NbtList();
        for (int slot = 0; slot < RETIRED_MOBS.length; slot++)
            items.add(savedStack(slot, MiddleEarth.id(RETIRED_MOBS[slot] + "_spawn_egg")));
        items.add(savedStack(RETIRED_MOBS.length, Identifier.ofVanilla("stick")));
        return items;
    }

    private static NbtCompound savedStack(int slot, Identifier id) {
        NbtCompound stack = new NbtCompound();
        stack.putByte("Slot", (byte) slot);
        stack.putString("id", id.toString());
        stack.putInt("count", 1);
        return stack;
    }

    private static void assertOnlyTheStickLoaded(TestContext context, String where, IntFunction<ItemStack> slots, int size,
                                                 ErrorReporter.Impl errors) {
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = slots.apply(slot);
            boolean expected = slot == RETIRED_MOBS.length ? stack.isOf(Items.STICK) : stack.isEmpty();
            context.assertTrue(expected, where + " slot " + slot + " loaded as " + stack);
        }
        context.assertTrue(!errors.isEmpty(), "the " + where + " reported no problem with the retired eggs");
    }

    // a chunk palette entry of the old block decodes the way a loading chunk reads it
    private static void assertSavedState(TestContext context, Identifier id, Block block) {
        NbtCompound entry = new NbtCompound();
        entry.putString("Name", id.toString());
        BlockState state = BlockState.CODEC.parse(NbtOps.INSTANCE, entry).result().orElse(null);
        context.assertTrue(state != null && state.isOf(block), id + " loaded as " + state);
    }
}
