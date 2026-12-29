package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.world.ChunkTaskScheduler;
import net.minecraft.server.world.ServerChunkLoadingManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerChunkLoadingManager.class)
public interface ServerChunkLoadingManagerAccessor {
    @Accessor("worldGenScheduler")
    ChunkTaskScheduler middleearth$getWorldGenScheduler();

    @org.spongepowered.asm.mixin.gen.Invoker("isAnyPlayerTicking")
    boolean middleearth$isAnyPlayerTicking(net.minecraft.util.math.ChunkPos pos);

    @Accessor("chunkHolders")
    it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<net.minecraft.server.world.ChunkHolder> middleearth$getChunkHolders();

    @Accessor("chunksBeingSavedCount")
    java.util.concurrent.atomic.AtomicInteger middleearth$getChunksBeingSavedCount();

    @Accessor("chunksToSave")
    it.unimi.dsi.fastutil.longs.LongSet middleearth$getChunksToSave();

    @Accessor("unloadTaskQueue")
    java.util.Queue<Runnable> middleearth$getUnloadTaskQueue();

    @Accessor("loaders")
    java.util.List<?> middleearth$getLoaders();

    @Accessor("chunksToUnload")
    it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<net.minecraft.server.world.ChunkHolder> middleearth$getChunksToUnload();
}
