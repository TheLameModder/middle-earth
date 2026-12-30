package net.sevenstars.middleearth.features.storage.goods.client;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.AtlasSourceRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.minecraft.client.render.BlockRenderLayer;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.storage.StorageBlocks;
import net.sevenstars.middleearth.features.storage.goods.GoodsBoxBlock;

/**
 * The goods boxes on the client: the atlas source that builds every item's goods sprite, and the model that draws a
 * box's goods into the chunk mesh. The basket's handles have clear pixels, so it draws on the cutout layer.
 */
public final class GoodsBoxClient {
    private GoodsBoxClient() {
    }

    public static void register() {
        AtlasSourceRegistry.register(MiddleEarth.id("stored_goods"), StoredGoodsAtlasSource.CODEC);
        ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) ->
            ctx.state().getBlock() instanceof GoodsBoxBlock box
                ? new GoodsBoxModel(model, ctx.baker().compute(GoodsSprites.KEY), GoodsLayout.of(box.kind()))
                : model));
        BlockRenderLayerMap.putBlock(StorageBlocks.GOODS_BASKET, BlockRenderLayer.CUTOUT);
    }
}
