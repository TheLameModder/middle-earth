package net.sevenstars.middleearth.features.ruinworks.station;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One ruined station's repair, from data (`data/middle-earth/middle-earth/ruin_station/*.json`): the ruin, the
 * working station it becomes, what patches it, and what finishes it, either items or a number of smithing-hammer
 * blows. A file whose ruin isn't a ruined station, whose blows don't fit the ruin, or that leaves the last repair
 * empty fails the data load by name.
 */
public record RuinStation(RuinBlock ruin, Block result, List<Input> patch, List<Input> finish, int blows) {
    /** The most hammer blows a finish can ask for; the anvil's state counts them. */
    public static final int MAX_BLOWS = 8;
    private static final int MAX_INPUT = 64;

    /** So many of one item. */
    public record Input(Item item, int count) {
        public static final Codec<Input> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Registries.ITEM.getCodec().fieldOf("item").forGetter(Input::item),
            Codec.intRange(1, MAX_INPUT).fieldOf("count").forGetter(Input::count)
        ).apply(instance, Input::new));
    }

    private static final Codec<RuinBlock> RUIN = Registries.BLOCK.getCodec().comapFlatMap(
        block -> block instanceof RuinBlock ruin ? DataResult.success(ruin)
            : DataResult.error(() -> Registries.BLOCK.getId(block) + " is not a ruined station"),
        ruin -> ruin);

    public static final Codec<RuinStation> CODEC = RecordCodecBuilder.<RuinStation>create(instance -> instance.group(
        RUIN.fieldOf("ruin").forGetter(RuinStation::ruin),
        Registries.BLOCK.getCodec().fieldOf("result").forGetter(RuinStation::result),
        Input.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("patch").forGetter(RuinStation::patch),
        Input.CODEC.listOf().optionalFieldOf("finish", List.of()).forGetter(RuinStation::finish),
        Codec.intRange(0, MAX_BLOWS).optionalFieldOf("blows", 0).forGetter(RuinStation::blows)
    ).apply(instance, RuinStation::new)).validate(RuinStation::check);

    private static DataResult<RuinStation> check(RuinStation station) {
        Object id = Registries.BLOCK.getId(station.ruin);
        if (station.result == Blocks.AIR) return DataResult.error(() -> id + " has no working station to become");
        if (station.blows > 0 && !(station.ruin instanceof RuinedAnvilBlock)) {
            return DataResult.error(() -> id + " is finished by hammer blows, which only a ruined anvil takes");
        }
        if (station.blows == 0 && station.finish.isEmpty()) return DataResult.error(() -> id + " has nothing to finish it");
        if (station.blows > 0 && !station.finish.isEmpty()) return DataResult.error(() -> id + " names both blows and finishing items");
        return DataResult.success(station);
    }

    /** What the next repair from this stage takes; empty when it takes hammer blows. */
    public List<Input> inputs(RuinStage stage) {
        return stage == RuinStage.CRACKED ? patch : finish;
    }

    /** The inputs as counts per item, merging an item named twice. */
    public static Map<Item, Integer> counts(List<Input> inputs) {
        Map<Item, Integer> counts = new LinkedHashMap<>();
        for (Input input : inputs) counts.merge(input.item(), input.count(), Integer::sum);
        return counts;
    }

    /** The repair of a ruined station block. */
    public static Optional<RuinStation> of(RegistryWrapper.WrapperLookup lookup, Block ruin) {
        return lookup.getOptional(RuinStations.STATION).stream().flatMap(RegistryWrapper.Impl::streamEntries)
            .map(RegistryEntry::value).filter(station -> station.ruin() == ruin).findFirst();
    }
}
