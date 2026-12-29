package net.sevenstars.middleearth.features.ruinworks.station;

import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.Item;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.registration.BlockRegistrar;
import net.sevenstars.middleearth.datageneration.content.TranslationEntries;
import net.sevenstars.middleearth.datageneration.content.tags.MineablePickaxe;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The ruined forges, treated anvils and foundries placed in the old sites, and the synced
 * `middle-earth:ruin_station` data saying how each is mended. They have no items: ruins are found, not carried, and
 * breaking one drops its salvage. Pistons can't move them, so no cell is ever pushed out of its ruin.
 */
public final class RuinStations {
    public static final RegistryKey<Registry<RuinStation>> STATION = RegistryKey.ofRegistry(MiddleEarth.id("ruin_station"));
    public static final TagKey<Item> HAMMERS = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("smithing_hammers"));

    private static final float STRENGTH = 1.65F;

    public static final Block RUINED_ELVEN_FORGE = register("ruined_elven_forge", RuinedForgeBlock::new);
    public static final Block RUINED_DWARVEN_FORGE = register("ruined_dwarven_forge", RuinedForgeBlock::new);
    public static final Block RUINED_ELVEN_TREATED_ANVIL = register("ruined_elven_treated_anvil",
        settings -> new RuinedAnvilBlock(settings, () -> SmithingBlocks.ELVEN_TREATED_ANVIL));
    public static final Block RUINED_DWARVEN_TREATED_ANVIL = register("ruined_dwarven_treated_anvil",
        settings -> new RuinedAnvilBlock(settings, () -> SmithingBlocks.DWARVEN_TREATED_ANVIL));
    public static final Block RUINED_ELVEN_FOUNDRY = register("ruined_elven_foundry", RuinedFoundryBlock::new);
    public static final Block RUINED_DWARVEN_FOUNDRY = register("ruined_dwarven_foundry", RuinedFoundryBlock::new);

    public static final List<Block> ALL = List.of(RUINED_ELVEN_FORGE, RUINED_DWARVEN_FORGE, RUINED_ELVEN_TREATED_ANVIL,
        RUINED_DWARVEN_TREATED_ANVIL, RUINED_ELVEN_FOUNDRY, RUINED_DWARVEN_FOUNDRY);

    private static final Map<String, String> NAMES = Map.ofEntries(
        Map.entry(blockKey("ruined_elven_forge"), "Ruined Elven Forge"),
        Map.entry(blockKey("ruined_dwarven_forge"), "Ruined Dwarven Forge"),
        Map.entry(blockKey("ruined_elven_treated_anvil"), "Ruined Elven Treated Anvil"),
        Map.entry(blockKey("ruined_dwarven_treated_anvil"), "Ruined Dwarven Treated Anvil"),
        Map.entry(blockKey("ruined_elven_foundry"), "Ruined Elven Foundry"),
        Map.entry(blockKey("ruined_dwarven_foundry"), "Ruined Dwarven Foundry"),
        Map.entry(RuinBlock.CRACKED_KEY, "Cracked. To patch it: %s"),
        Map.entry(RuinBlock.PATCHED_KEY, "Patched. To finish it: %s"),
        Map.entry(RuinBlock.NEEDS_KEY, "%s × %s"),
        Map.entry(RuinBlock.MISSING_KEY, "Still needed: %s"),
        Map.entry(RuinBlock.BLOWS_KEY, "%s more blows of a smithing hammer"),
        Map.entry(RuinedFoundryBlock.NO_ROOM_KEY, "The hoist needs the two blocks above the hearth clear"));

    private RuinStations() {
    }

    /** Called from the ruin works feature: the data, the names and the pickaxe tag. */
    public static void register() {
        DynamicRegistries.registerSynced(STATION, RuinStation.CODEC);
        NAMES.forEach(TranslationEntries.manualEntries::put);
        MineablePickaxe.blocks.addAll(ALL);
    }

    private static Block register(String name, Function<AbstractBlock.Settings, Block> factory) {
        return BlockRegistrar.register(name, factory, AbstractBlock.Settings.copy(Blocks.BRICKS).strength(STRENGTH)
            .requiresTool().nonOpaque().pistonBehavior(PistonBehavior.BLOCK));
    }

    private static String blockKey(String name) {
        return "block." + MiddleEarth.MOD_ID + "." + name;
    }
}
