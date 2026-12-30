package net.sevenstars.middleearth.features.npcs.routine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.world.settlement.SettlementNeeds;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a store is for: the goods its template or overlay names (item ids or goods tags) and the item its template held,
 * if any. Only an empty goods box reads it, to choose what it may be started with.
 */
public record StoreGoods(BlockPos pos, List<Identifier> goods, Optional<Identifier> preferred) {
    public static final Codec<StoreGoods> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(StoreGoods::pos),
            Identifier.CODEC.listOf().optionalFieldOf("goods", List.of()).forGetter(StoreGoods::goods),
            Identifier.CODEC.optionalFieldOf("preferred").forGetter(StoreGoods::preferred)
    ).apply(instance, StoreGoods::new));

    // One entry per position, the last one named winning, as a layout's map keeps them
    public static List<StoreGoods> lastPerPosition(List<StoreGoods> named) {
        Map<BlockPos, StoreGoods> byPos = new LinkedHashMap<>();
        for(StoreGoods goods : named)
            byPos.put(goods.pos(), goods);
        return List.copyOf(byPos.values());
    }

    /** A store that names nothing, so an empty box there takes nothing new. */
    public static StoreGoods none(BlockPos pos) {
        return new StoreGoods(pos, List.of(), Optional.empty());
    }

    public boolean isEmpty() {
        return goods.isEmpty();
    }

    /** Whether the goods name this item, by its id or by a goods tag it is in. */
    public boolean allows(Item item) {
        Identifier id = Registries.ITEM.getId(item);
        for (Identifier entry : goods)
            if (entry.equals(id) || SettlementNeeds.REGISTRY.isIn(id, entry))
                return true;
        return false;
    }

    /** The template's own item, when the goods still allow it. */
    public @Nullable Item preferredItem() {
        if (preferred.isEmpty() || !Registries.ITEM.containsId(preferred.get()))
            return null;
        Item item = Registries.ITEM.get(preferred.get());
        return allows(item) ? item : null;
    }
}
