package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.client.data.ItemModelGenerator;
import net.minecraft.client.data.Model;
import net.minecraft.client.data.Models;
import net.minecraft.client.data.TextureKey;
import net.minecraft.client.data.TextureMap;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Optional;

import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.block;
import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;

/**
 * Datagen: item models that are a parent model with their own textures: the crop stake drawn flat from its block
 * texture, the grooming kits on the dwarven kit's shape, and the silmarils on the gem shape.
 */
public final class ChildItemModels {
    private static final TextureKey FRONT = TextureKey.of("front");
    private static final TextureKey BACK = TextureKey.of("back");

    private static final Model GROOMING_KIT = new Model(Optional.of(item("dwarven_grooming_kit")), Optional.empty(),
        FRONT, BACK, TextureKey.PARTICLE);
    private static final Model GEM = new Model(Optional.of(item("gem")), Optional.empty(), TextureKey.LAYER0,
        TextureKey.LAYER1, TextureKey.LAYER2);

    private ChildItemModels() {
    }

    public static void generate(ItemModelGenerator generator) {
        Models.GENERATED.upload(item("crop_stake"), TextureMap.layer0(block("crop_stake")), generator.modelCollector);
        for (String kit : List.of("crude_grooming_tools", "elven_grooming_set", "hobbit_barbers_kit",
            "mannish_barbers_set")) {
            GROOMING_KIT.upload(item(kit), new TextureMap().put(FRONT, item(kit)).put(BACK, item(kit + "_back"))
                .put(TextureKey.PARTICLE, item(kit)), generator.modelCollector);
        }
        for (String silmaril : List.of("silmaril_of_the_earth", "silmaril_of_the_sea", "silmaril_of_the_sky")) {
            Identifier texture = item("silmaril/" + silmaril);
            GEM.upload(item(silmaril), TextureMap.layered(texture, texture.withSuffixedPath("_fire"),
                texture.withSuffixedPath("_glint")), generator.modelCollector);
        }
    }
}
