package net.sevenstars.middleearth.datageneration.providers;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.minecraft.data.DataOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.DataWriter;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;

import net.sevenstars.middleearth.features.smithing.client.TongsHolds;
import net.sevenstars.middleearth.features.smithing.client.datagen.TongsHoldContent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Data generation for the tongs holds: one client asset per held piece, at
 * {@code assets/<item namespace>/tongs_holds/<item path>.json}, so a vanilla item's hold lands in minecraft's.
 */
public class TongsHoldsProvider implements DataProvider {
    private final DataOutput.PathResolver holds;

    public TongsHoldsProvider(FabricDataOutput output) {
        this.holds = output.getResolver(DataOutput.OutputType.RESOURCE_PACK, "tongs_holds");
    }

    @Override
    public CompletableFuture<?> run(DataWriter writer) {
        Map<Item, TongsHolds.Hold> all = new LinkedHashMap<>();
        TongsHoldContent.generate((item, hold) -> {
            if (all.put(item, hold) != null) {
                throw new IllegalStateException("Two tongs holds for " + Registries.ITEM.getId(item));
            }
        });
        List<CompletableFuture<?>> writes = new ArrayList<>();
        all.forEach((item, hold) -> writes.add(DataProvider.writeCodecToPath(writer, TongsHolds.Hold.CODEC, hold,
            holds.resolveJson(Registries.ITEM.getId(item)))));
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }

    @Override
    public String getName() {
        return "Tongs holds";
    }
}
