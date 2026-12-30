package net.sevenstars.middleearth.features.storage.goods;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.of_beasts_and_wild_things.OfBeastsAndWildThings;

import java.util.List;

/**
 * The goods-sprite list shipped with the client: the namespaces it speaks for, and the items in them that a goods box
 * can hold. The client builds its block atlas before it has any item tags, so datagen resolves the crate tag and writes
 * the result here; the atlas source reads it back with the same codec.
 */
public record GoodsSpriteList(List<String> namespaces, List<Identifier> items) {
    public static final Codec<GoodsSpriteList> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.listOf().optionalFieldOf("namespaces", List.of()).forGetter(GoodsSpriteList::namespaces),
        Identifier.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(GoodsSpriteList::items)
    ).apply(instance, GoodsSpriteList::new));
    /** Where the list is shipped: assets/middle-earth/goods/sprites.json. */
    public static final Identifier FILE = MiddleEarth.id("goods/sprites.json");
    /** The namespaces the list speaks for: vanilla, this mod and its companion mod. */
    public static final List<String> NAMESPACES =
        List.of(Identifier.DEFAULT_NAMESPACE, MiddleEarth.MOD_ID, OfBeastsAndWildThings.MOD_ID);
}
