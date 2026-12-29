package net.sevenstars.middleearth.features.ruinworks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.Optional;
import java.util.stream.Stream;

/**
 * One kind of ruin pottery, from data (`data/middle-earth/middle-earth/ruin_vessel/*.json`): the broken vessel found
 * in a ruin, the culture's shard that mends it, and the vessel it becomes. A file naming a block that isn't a broken
 * vessel fails the data load by name. How many shards make it whole is the broken block's own.
 */
public record RuinVessel(BrokenVesselBlock broken, Item shard, Block mended) {
    private static final Codec<BrokenVesselBlock> BROKEN = Registries.BLOCK.getCodec().comapFlatMap(
        block -> block instanceof BrokenVesselBlock vessel ? DataResult.success(vessel)
            : DataResult.error(() -> Registries.BLOCK.getId(block) + " is not a broken vessel"),
        vessel -> vessel);

    public static final Codec<RuinVessel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        BROKEN.fieldOf("broken").forGetter(RuinVessel::broken),
        Registries.ITEM.getCodec().fieldOf("shard").forGetter(RuinVessel::shard),
        Registries.BLOCK.getCodec().fieldOf("mended").forGetter(RuinVessel::mended)
    ).apply(instance, RuinVessel::new));

    /** How many shards make it whole. */
    public int shards() {
        return broken.whole();
    }

    /** The vessel a broken block belongs to. */
    public static Optional<RuinVessel> ofBroken(RegistryWrapper.WrapperLookup lookup, Block broken) {
        return all(lookup).filter(vessel -> vessel.broken() == broken).findFirst();
    }

    /** The vessel a culture's shard mends; each shard mends one kind. */
    public static Optional<RuinVessel> ofShard(RegistryWrapper.WrapperLookup lookup, Item shard) {
        return all(lookup).filter(vessel -> vessel.shard() == shard).findFirst();
    }

    private static Stream<RuinVessel> all(RegistryWrapper.WrapperLookup lookup) {
        return lookup.getOptional(RuinWorks.VESSEL).stream().flatMap(RegistryWrapper.Impl::streamEntries)
            .map(RegistryEntry::value);
    }
}
