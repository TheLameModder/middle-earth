package net.sevenstars.middleearth.features.ruinworks.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.sevenstars.middleearth.block.special.pots.MendedPotBlock;
import net.sevenstars.middleearth.common.feature.ClientFeature;
import net.sevenstars.middleearth.features.ruinworks.BrokenVesselBlock;
import net.sevenstars.middleearth.features.ruinworks.MendVesselRecipe;
import net.sevenstars.middleearth.features.ruinworks.RuinWorks;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStations;

import java.util.List;

/**
 * Client side of ruin pottery and stations: cut-out edges for the broken vessels, mended pots and ruined stations,
 * and the tooltip lines saying how many shards a broken vessel holds or that a pot was mended. The mended line
 * covers any vessel with the mended state, the Noldorin and Dwarven vases included.
 */
@Environment(EnvType.CLIENT)
public class RuinWorksClient implements ClientFeature {
    @Override
    public void registerClient() {
        RuinWorks.BROKEN.forEach(block -> BlockRenderLayerMap.putBlock(block, BlockRenderLayer.CUTOUT));
        RuinWorks.MENDED_POTS.forEach(block -> BlockRenderLayerMap.putBlock(block, BlockRenderLayer.CUTOUT));
        RuinStations.ALL.forEach(block -> BlockRenderLayerMap.putBlock(block, BlockRenderLayer.CUTOUT));
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> addVesselLine(stack, lines));
    }

    private static void addVesselLine(ItemStack stack, List<Text> lines) {
        if (!(stack.getItem() instanceof BlockItem item)) return;
        if (item.getBlock() instanceof BrokenVesselBlock broken) {
            lines.add(Text.translatable(RuinWorks.SHARDS_KEY, MendVesselRecipe.heldBy(stack), broken.whole()).formatted(Formatting.GRAY));
        } else if (Boolean.TRUE.equals(stack.getOrDefault(DataComponentTypes.BLOCK_STATE, BlockStateComponent.DEFAULT).getValue(MendedPotBlock.MENDED))) {
            lines.add(Text.translatable(RuinWorks.MENDED_KEY).formatted(Formatting.GRAY));
        }
    }
}
