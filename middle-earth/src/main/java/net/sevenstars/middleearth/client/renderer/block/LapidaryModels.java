package net.sevenstars.middleearth.client.renderer.block;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.SimpleUnbakedExtraModel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BlockStateModel;
import net.sevenstars.middleearth.MiddleEarth;

/** The Lapidary Table's moving and swappable parts, baked as loose models for its renderer to place. */
@Environment(EnvType.CLIENT)
public enum LapidaryModels {
    HANDLE("handle"),
    WHEEL("wheel"),
    WHEEL_ENHANCED("wheel_enhanced"),
    WHEEL_KHAZAD("wheel_khazad"),
    LENS("lens"),
    LENS_REFINED("lens_refined"),
    LENS_EXQUISITE("lens_exquisite"),
    LENS_GLASS_REFINED("lens_glass_refined"),
    LENS_GLASS_EXQUISITE("lens_glass_exquisite");

    private final String part;
    private final ExtraModelKey<BlockStateModel> key;

    LapidaryModels(String part) {
        this.part = part;
        this.key = ExtraModelKey.create(() -> "lapidary_table_" + part);
    }

    public BlockStateModel model() {
        return MinecraftClient.getInstance().getBakedModelManager().getModel(key);
    }

    public static void register() {
        ModelLoadingPlugin.register(context -> {
            for (LapidaryModels model : values()) {
                context.addModel(model.key,
                    SimpleUnbakedExtraModel.blockStateModel(MiddleEarth.idFilePath("block", "lapidary_table_" + model.part)));
            }
        });
    }
}
