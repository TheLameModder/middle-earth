package net.sevenstars.middleearth.features.ruinworks.datagen;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricCodecDataProvider;
import net.minecraft.block.Block;
import net.minecraft.data.DataOutput;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.features.ruinworks.BrokenVesselBlock;
import net.sevenstars.middleearth.features.ruinworks.RuinVessel;
import net.sevenstars.middleearth.features.ruinworks.RuinWorks;
import net.sevenstars.middleearth.item.ResourceItemsME;

import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/** Datagen: which shard mends each broken vessel, and the vessel it becomes, named after that vessel. */
public final class RuinVesselProvider extends FabricCodecDataProvider<RuinVessel> {
    public RuinVesselProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries) {
        super(output, registries, DataOutput.OutputType.DATA_PACK, RuinWorks.VESSEL.getValue().getNamespace() + "/" + RuinWorks.VESSEL.getValue().getPath(),
                RuinVessel.CODEC);
    }

    @Override
    protected void configure(BiConsumer<Identifier, RuinVessel> out, RegistryWrapper.WrapperLookup lookup) {
        vessel(out, RuinWorks.BROKEN_NOLDORIN_VASE, ResourceItemsME.NOLDORIN_POTTERY_SHARD, DecorativeBlockRegistryME.NOLDORIN_VASE);
        vessel(out, RuinWorks.BROKEN_DWARVEN_VASE, RuinWorks.DWARVEN_POTTERY_SHARD, DecorativeBlockRegistryME.DWARVEN_VASE);
        vessel(out, RuinWorks.BROKEN_HOLLY_AMPHORA, RuinWorks.EREGION_POTTERY_SHARD, RuinWorks.HOLLY_AMPHORA);
        vessel(out, RuinWorks.BROKEN_RATION_JAR, RuinWorks.FEANOREAN_POTTERY_SHARD, RuinWorks.RATION_JAR);
        vessel(out, RuinWorks.BROKEN_BURIAL_URN, RuinWorks.CARDOLAN_POTTERY_SHARD, RuinWorks.BURIAL_URN);
    }

    private static void vessel(BiConsumer<Identifier, RuinVessel> out, BrokenVesselBlock broken, Item shard, Block mended) {
        out.accept(Registries.BLOCK.getId(mended), new RuinVessel(broken, shard, mended));
    }

    @Override
    public String getName() {
        return "Ruin vessels";
    }
}
