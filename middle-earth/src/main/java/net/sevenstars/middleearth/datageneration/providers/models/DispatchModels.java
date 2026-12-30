package net.sevenstars.middleearth.datageneration.providers.models;

import net.minecraft.client.data.ItemModels;
import net.minecraft.client.render.item.model.ItemModel;
import net.minecraft.client.render.item.property.select.ComponentSelectProperty;
import net.minecraft.client.render.item.property.select.DisplayContextProperty;
import net.minecraft.client.render.item.tint.ConstantTintSource;
import net.minecraft.client.render.item.tint.CustomModelDataTintSource;
import net.minecraft.client.render.item.tint.DyeTintSource;
import net.minecraft.client.render.item.tint.TintSource;
import net.minecraft.component.ComponentType;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Datagen: the pieces the mod's dispatching item definitions are built from, named by what they choose between, so a
 * content class reads as the choice it makes rather than as nested JSON.
 */
public final class DispatchModels {
    /** Where an item lies flat or sits in a frame rather than being held: the slot, the ground and item frames. */
    public static final List<ItemDisplayContext> LAID_DOWN = List.of(ItemDisplayContext.GUI, ItemDisplayContext.GROUND,
        ItemDisplayContext.FIXED);
    /** A tint layer left untinted. */
    public static final TintSource UNTINTED = new ConstantTintSource(-1);
    /** A tint layer coloured by the item's dye, untinted without one. */
    public static final TintSource DYED = new DyeTintSource(-1);

    private DispatchModels() {
    }

    public static ItemModel.Unbaked basic(Identifier model) {
        return ItemModels.basic(model);
    }

    public static ItemModel.Unbaked tinted(Identifier model, TintSource... tints) {
        return ItemModels.tinted(model, tints);
    }

    /** A tint layer coloured by one of the item's custom model data colours. */
    public static TintSource dataColour(int index, int fallback) {
        return new CustomModelDataTintSource(index, fallback);
    }

    /** One model laid down (slot, ground, frame), another in the hand. */
    public static ItemModel.Unbaked laidDownOrHeld(ItemModel.Unbaked laidDown, ItemModel.Unbaked held) {
        return ItemModels.select(new DisplayContextProperty(), held, ItemModels.switchCase(LAID_DOWN, laidDown));
    }

    /** One model in the inventory slot, another everywhere else. */
    public static ItemModel.Unbaked slotOrWorld(ItemModel.Unbaked slot, ItemModel.Unbaked world) {
        return ItemModels.select(new DisplayContextProperty(), world,
            ItemModels.switchCase(ItemDisplayContext.GUI, slot));
    }

    /** One model while the item carries a component, another without it. */
    public static ItemModel.Unbaked withComponent(ComponentType<?> component, ItemModel.Unbaked with,
                                                  ItemModel.Unbaked without) {
        return ItemModels.condition(ItemModels.hasComponentProperty(component), with, without);
    }

    /** A model for one value of a component, the fallback for any other value or none. */
    public static <T> ItemModel.Unbaked whenComponent(ComponentType<T> component, T value, ItemModel.Unbaked model,
                                                      ItemModel.Unbaked fallback) {
        return ItemModels.select(new ComponentSelectProperty<>(component), fallback,
            ItemModels.switchCase(value, model));
    }
}
