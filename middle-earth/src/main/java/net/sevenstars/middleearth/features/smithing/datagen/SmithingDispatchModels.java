package net.sevenstars.middleearth.features.smithing.datagen;

import net.minecraft.client.data.ItemModelOutput;
import net.minecraft.client.data.ItemModels;
import net.minecraft.client.render.item.model.EmptyItemModel;
import net.minecraft.client.render.item.model.ItemModel;
import net.minecraft.client.render.item.model.special.SpecialModelTypes;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.client.renderer.handheld.TongsPieceModelRenderer;
import net.sevenstars.middleearth.features.smithing.SmithingItems;
import net.sevenstars.middleearth.features.smithing.client.CrucibleTongsRenderer;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.ToolItemsME;

import java.util.List;

import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.basic;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.laidDownOrHeld;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.slotOrWorld;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.withComponent;
import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;

/**
 * Datagen: the smithing items whose look depends on what they hold: the smithing tongs with a piece in their
 * jaws, and the crucible tongs with a load.
 */
public final class SmithingDispatchModels {
    private SmithingDispatchModels() {
    }

    public static void generate(ItemModelOutput output) {
        registerSpecialTypes();
        for (Item tongs : List.of(ToolItemsME.COPPER_SMITHING_TONGS, ToolItemsME.STEEL_SMITHING_TONGS)) {
            output.accept(tongs, smithingTongs(Registries.ITEM.getId(tongs).getPath()));
        }
        output.accept(SmithingItems.CRUCIBLE_TONGS, laidDownOrHeld(basic(item("crucible_tongs")),
            withComponent(DataComponentTypesME.CRUCIBLE_LOAD,
                ItemModels.special(item("crucible_tongs_held"), CrucibleTongsRenderer.Unbaked.INSTANCE),
                basic(item("crucible_tongs_held_open")))));
    }

    // The client entrypoint registers these renderer types for play; data generation does not run it, and encoding a
    // definition that names one needs it registered. Registering the same pair again is harmless.
    private static void registerSpecialTypes() {
        SpecialModelTypes.ID_MAPPER.put(MiddleEarth.id("tongs_piece"), TongsPieceModelRenderer.Unbaked.CODEC);
        SpecialModelTypes.ID_MAPPER.put(MiddleEarth.id("crucible_tongs"), CrucibleTongsRenderer.Unbaked.CODEC);
    }

    // holding a piece: the open tongs, the piece itself drawn in their jaws, and in the slot the jaw over the piece
    private static ItemModel.Unbaked smithingTongs(String name) {
        ItemModel.Unbaked holding = basic(item("ring/" + name + "_holding"));
        return withComponent(DataComponentTypes.CONTAINER, ItemModels.composite(holding,
                ItemModels.special(item("ring/" + name + "_holding"), TongsPieceModelRenderer.Unbaked.INSTANCE),
                slotOrWorld(basic(item("ring/" + name + "_jaw")), new EmptyItemModel.Unbaked())),
            basic(item("ring/" + name)));
    }
}
