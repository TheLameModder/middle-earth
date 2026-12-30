package net.sevenstars.middleearth.features.ruinworks.datagen;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricCodecDataProvider;
import net.minecraft.block.Block;
import net.minecraft.data.DataOutput;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.ruinworks.station.RuinBlock;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStation;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStations;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.SmithingItems;
import net.sevenstars.middleearth.item.ResourceItemsME;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/**
 * Datagen: how each ruined station is mended. Both cultures follow one recipe in their own steel: a forge is patched
 * with bricks and clay and finished with steel, an anvil takes steel then hammer blows, and a foundry is patched with
 * the culture's smooth stone and finished with a crucible and steel.
 */
public final class RuinStationProvider extends FabricCodecDataProvider<RuinStation> {
    private static final int ANVIL_BLOWS = 6;

    public RuinStationProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries) {
        super(output, registries, DataOutput.OutputType.DATA_PACK, RuinStations.STATION.getValue().getNamespace() + "/" + RuinStations.STATION.getValue().getPath(),
                RuinStation.CODEC);
    }

    /** One culture's ruins, the stations they become, and what mends them. */
    private record Culture(Block forge, Block anvil, Block foundry, Block forgeResult, Block anvilResult, Block foundryResult,
                           Item ingot, Item nugget, Item foundryStone) {
    }

    @Override
    protected void configure(BiConsumer<Identifier, RuinStation> out, RegistryWrapper.WrapperLookup lookup) {
        culture(out, new Culture(RuinStations.RUINED_DWARVEN_FORGE, RuinStations.RUINED_DWARVEN_TREATED_ANVIL, RuinStations.RUINED_DWARVEN_FOUNDRY,
                SmithingBlocks.DWARVEN_FORGE, SmithingBlocks.DWARVEN_TREATED_ANVIL, SmithingBlocks.DWARVEN_FOUNDRY,
                ResourceItemsME.KHAZAD_STEEL_INGOT, ResourceItemsME.KHAZAD_STEEL_NUGGET, item("smooth_dolomite")));
        culture(out, new Culture(RuinStations.RUINED_ELVEN_FORGE, RuinStations.RUINED_ELVEN_TREATED_ANVIL, RuinStations.RUINED_ELVEN_FOUNDRY,
                SmithingBlocks.ELVEN_FORGE, SmithingBlocks.ELVEN_TREATED_ANVIL, SmithingBlocks.ELVEN_FOUNDRY,
                ResourceItemsME.EDHEL_STEEL_INGOT, ResourceItemsME.EDHEL_STEEL_NUGGET, item("smooth_diorite")));
    }

    private static void culture(BiConsumer<Identifier, RuinStation> out, Culture culture) {
        add(out, new RuinStation(ruin(culture.forge()), culture.forgeResult(),
                List.of(input(Items.STONE_BRICKS, 6), input(Items.CLAY_BALL, 2)),
                List.of(input(culture.ingot(), 2), input(culture.nugget(), 4)), 0));
        add(out, new RuinStation(ruin(culture.anvil()), culture.anvilResult(),
                List.of(input(culture.ingot(), 4)), List.of(), ANVIL_BLOWS));
        add(out, new RuinStation(ruin(culture.foundry()), culture.foundryResult(),
                List.of(input(culture.foundryStone(), 8), input(Items.BRICK, 4), input(Items.IRON_CHAIN, 2)),
                List.of(input(SmithingItems.CRUCIBLE, 1), input(culture.ingot(), 2), input(culture.nugget(), 4)), 0));
    }

    private static void add(BiConsumer<Identifier, RuinStation> out, RuinStation station) {
        out.accept(Registries.BLOCK.getId(station.ruin()), station);
    }

    private static RuinStation.Input input(Item item, int count) {
        return new RuinStation.Input(item, count);
    }

    private static RuinBlock ruin(Block block) {
        if (block instanceof RuinBlock ruin) return ruin;
        throw new IllegalStateException(Registries.BLOCK.getId(block) + " is not a ruined station");
    }

    private static Item item(String path) {
        Identifier id = MiddleEarth.id(path);
        return Registries.ITEM.getOptionalValue(id).orElseThrow(() -> new IllegalStateException("No item " + id + " for a ruin station"));
    }

    @Override
    public String getName() {
        return "Ruin stations";
    }
}
