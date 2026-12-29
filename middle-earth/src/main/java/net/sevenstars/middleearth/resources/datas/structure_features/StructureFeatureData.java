package net.sevenstars.middleearth.resources.datas.structure_features;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.sevenstars.middleearth.block.special.beds.BedTag;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.StringIdentifiable;
import net.sevenstars.middleearth.block.special.structureManager.marker.MarkerKind;
import net.sevenstars.middleearth.features.npcs.classes.data.StationKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

// Worked out at datagen. Positions are the template's, before rotation
public record StructureFeatureData(List<Bed> beds, List<List<BlockPos>> tables, List<Station> stations, List<BlockPos> seats,
                                   List<BlockPos> doors, List<BlockPos> ladders, List<Marker> markers, List<Manager> managers, List<Store> stores) {
    public record Manager(BlockPos pos, Optional<Identifier> data) {
        public static final Codec<Manager> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Manager::pos),
                Identifier.CODEC.optionalFieldOf("data").forGetter(Manager::data)
        ).apply(instance, Manager::new));
    }

    public record Station(StationKind kind, BlockPos pos) {
        public static final Codec<Station> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                StationKind.CODEC.fieldOf("kind").forGetter(Station::kind),
                BlockPos.CODEC.fieldOf("pos").forGetter(Station::pos)
        ).apply(instance, Station::new));
    }

    // Value is what to spawn, count how many. Animals only come back if respawns is set
    public record Marker(MarkerKind kind, BlockPos pos, Direction facing, String value, int count, boolean respawns) {
        public static final Codec<Marker> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                MarkerKind.CODEC.fieldOf("kind").forGetter(Marker::kind),
                BlockPos.CODEC.fieldOf("pos").forGetter(Marker::pos),
                Direction.CODEC.optionalFieldOf("facing", Direction.NORTH).forGetter(Marker::facing),
                Codec.STRING.optionalFieldOf("value", "").forGetter(Marker::value),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Marker::count),
                Codec.BOOL.optionalFieldOf("respawns", false).forGetter(Marker::respawns)
        ).apply(instance, Marker::new));

        public Marker(MarkerKind kind, BlockPos pos, Direction facing) {
            this(kind, pos, facing, "", 1, false);
        }
    }

    // No tag means travellers can sleep in it. Store: the builder's pick, else nearest its work
    // Links are tied by the builder and used when manual
    public record Bed(BlockPos pos, Optional<BedTag> tag, Optional<BlockPos> store, List<BlockPos> links, boolean manual, Optional<BlockPos> manager) {
        public static final Codec<Bed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Bed::pos),
                BedTag.CODEC.optionalFieldOf("tag").forGetter(Bed::tag),
                BlockPos.CODEC.optionalFieldOf("store").forGetter(Bed::store),
                BlockPos.CODEC.listOf().optionalFieldOf("links", List.of()).forGetter(Bed::links),
                Codec.BOOL.optionalFieldOf("manual", false).forGetter(Bed::manual),
                BlockPos.CODEC.optionalFieldOf("manager").forGetter(Bed::manager)
        ).apply(instance, Bed::new));
    }

    // Where goods are kept. workshop, stockroom and warehouse are chests (goods: the item tags or ids kept there; station:
    // the workplace a workshop serves); a slot is an empty place where a store may go and an anchor where a store alcove
    // or annex may be built
    public record Store(BlockPos pos, Kind kind, List<Identifier> goods, Optional<BlockPos> station) {
        public static final Codec<Store> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Store::pos),
                Kind.CODEC.fieldOf("kind").forGetter(Store::kind),
                Identifier.CODEC.listOf().optionalFieldOf("goods", List.of()).forGetter(Store::goods),
                BlockPos.CODEC.optionalFieldOf("station").forGetter(Store::station)
        ).apply(instance, Store::new));

        public enum Kind implements StringIdentifiable {
            WORKSHOP, STOCKROOM, WAREHOUSE, SLOT, ANCHOR;

            public static final Codec<Kind> CODEC = StringIdentifiable.createCodec(Kind::values);

            public boolean holdsGoods() {
                return this == WORKSHOP || this == STOCKROOM || this == WAREHOUSE;
            }

            @Override
            public String asString() {
                return name().toLowerCase(Locale.ROOT);
            }
        }
    }

    public static final Codec<StructureFeatureData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.list(Bed.CODEC).optionalFieldOf("beds", List.of()).forGetter(StructureFeatureData::beds),
            Codec.list(Codec.list(BlockPos.CODEC)).optionalFieldOf("tables", List.of()).forGetter(StructureFeatureData::tables),
            Codec.list(Station.CODEC).optionalFieldOf("stations", List.of()).forGetter(StructureFeatureData::stations),
            Codec.list(BlockPos.CODEC).optionalFieldOf("seats", List.of()).forGetter(StructureFeatureData::seats),
            Codec.list(BlockPos.CODEC).optionalFieldOf("doors", List.of()).forGetter(StructureFeatureData::doors),
            Codec.list(BlockPos.CODEC).optionalFieldOf("ladders", List.of()).forGetter(StructureFeatureData::ladders),
            Codec.list(Marker.CODEC).optionalFieldOf("markers", List.of()).forGetter(StructureFeatureData::markers),
            Codec.list(Manager.CODEC).optionalFieldOf("managers", List.of()).forGetter(StructureFeatureData::managers),
            Codec.list(Store.CODEC).optionalFieldOf("stores", List.of()).forGetter(StructureFeatureData::stores)
    ).apply(instance, StructureFeatureData::new));

    /** The stores, with each bed's own store read as a workshop, as pieces made before the stores list have them. */
    public List<Store> allStores() {
        List<Store> all = new ArrayList<>(stores);
        for (Bed bed : beds)
            bed.store().ifPresent(store -> all.add(new Store(store, Store.Kind.WORKSHOP, List.of(), Optional.empty())));
        return all;
    }
}
