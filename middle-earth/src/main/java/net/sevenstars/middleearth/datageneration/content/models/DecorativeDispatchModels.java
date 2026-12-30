package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.client.data.ItemModelOutput;
import net.minecraft.client.render.item.model.ItemModel;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.item.DataComponentTypesME;

import java.util.List;

import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.basic;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.laidDownOrHeld;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.whenComponent;
import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;

/**
 * Datagen: lights that look different in the hand from how they lie in a slot or on the ground (candles, torches,
 * lanterns, some shaded by a switch).
 */
public final class DecorativeDispatchModels {
    private DecorativeDispatchModels() {
    }

    public static void generate(ItemModelOutput output) {
        lights(output);
        lanterns(output);
    }

    // Candles and torches: their own model laid down, the held light in the hand

    private static void lights(ItemModelOutput output) {
        for (Item light : List.of(Items.BLACK_CANDLE, Items.BLUE_CANDLE, Items.BROWN_CANDLE, Items.CANDLE,
            Items.CYAN_CANDLE, Items.GRAY_CANDLE, Items.GREEN_CANDLE, Items.LIGHT_BLUE_CANDLE, Items.LIGHT_GRAY_CANDLE,
            Items.LIME_CANDLE, Items.MAGENTA_CANDLE, Items.ORANGE_CANDLE, Items.PINK_CANDLE, Items.PURPLE_CANDLE,
            Items.RED_CANDLE, Items.SOUL_TORCH, Items.TORCH, Items.WHITE_CANDLE, Items.YELLOW_CANDLE,
            DecorativeBlockRegistryME.CANDLESTICK.asItem())) {
            Identifier id = Registries.ITEM.getId(light);
            output.accept(light, laidDownOrHeld(basic(id.withPrefixedPath("item/")),
                basic(item("held/" + id.getPath()))));
        }
    }

    // Lanterns and lamps that can be shaded (lamp_on false)

    private static void lanterns(ItemModelOutput output) {
        output.accept(Items.LANTERN, shadeable("lantern", basic(Identifier.ofVanilla("item/lantern"))));
        output.accept(Items.SOUL_LANTERN, shadeable("soul_lantern", basic(Identifier.ofVanilla("item/soul_lantern"))));
        output.accept(DecorativeBlockRegistryME.CERAMIC_LAMP.asItem(),
            shadeable("ceramic_lamp", basic(item("ceramic_lamp"))));
    }

    // a light whose shade can be drawn: laid down it shows the flat shaded model when shaded, else its own
    private static ItemModel.Unbaked shadeable(String name, ItemModel.Unbaked laidDown) {
        return laidDownOrHeld(
            whenComponent(DataComponentTypesME.LAMP_ON, false, basic(item("held/shaded_" + name + "_flat")), laidDown),
            whenComponent(DataComponentTypesME.LAMP_ON, false, basic(item("held/shaded_" + name)),
                basic(item("held/" + name))));
    }
}
