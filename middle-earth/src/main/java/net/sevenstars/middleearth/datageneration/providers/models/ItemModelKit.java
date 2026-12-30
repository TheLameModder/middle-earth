package net.sevenstars.middleearth.datageneration.providers.models;

import net.minecraft.client.data.ItemModelGenerator;
import net.minecraft.client.data.ItemModels;
import net.minecraft.client.data.Models;
import net.minecraft.client.data.TextureMap;
import net.minecraft.item.ItemConvertible;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.MiddleEarth;

/**
 * Datagen: the plain item models a feature's content class asks for, written through the item model generator.
 * A flat icon writes the model and the item's definition; a model with no item of its own (a layer or a sub-model
 * a hand-made definition or a renderer uses) writes the model alone.
 */
public final class ItemModelKit {
    private final ItemModelGenerator generator;

    public ItemModelKit(ItemModelGenerator generator) {
        this.generator = generator;
    }

    /** The mod's item texture or model at this path under {@code item/}. */
    public static Identifier item(String path) {
        return MiddleEarth.id("item/" + path);
    }

    /** The mod's block texture or model at this path under {@code block/}. */
    public static Identifier block(String path) {
        return MiddleEarth.id("block/" + path);
    }

    public static Identifier vanillaItem(String path) {
        return Identifier.ofVanilla("item/" + path);
    }

    /** A flat icon from the item's own texture. */
    public void flat(ItemConvertible item) {
        generator.register(item.asItem(), Models.GENERATED);
    }

    /** A flat icon drawn with another texture. */
    public void flat(ItemConvertible item, Identifier texture) {
        Identifier model = Models.GENERATED.upload(item.asItem(), TextureMap.layer0(texture), generator.modelCollector);
        generator.output.accept(item.asItem(), ItemModels.basic(model));
    }

    /** A definition that shows a model already written elsewhere, such as the item's block. */
    public void asModel(ItemConvertible item, Identifier model) {
        generator.output.accept(item.asItem(), ItemModels.basic(model));
    }

    /** A flat model with no item of its own, from the texture of the same path. */
    public void model(String path) {
        model(path, item(path));
    }

    public void model(String path, Identifier texture) {
        Models.GENERATED.upload(item(path), TextureMap.layer0(texture), generator.modelCollector);
    }

    /** A model of two layers, bottom first; the definition using it tints the layers. */
    public void layered(String path, Identifier layer0, Identifier layer1) {
        Models.GENERATED_TWO_LAYERS.upload(item(path), TextureMap.layered(layer0, layer1), generator.modelCollector);
    }

    public void layered(String path, Identifier layer0, Identifier layer1, Identifier layer2) {
        Models.GENERATED_THREE_LAYERS.upload(item(path), TextureMap.layered(layer0, layer1, layer2),
            generator.modelCollector);
    }
}
