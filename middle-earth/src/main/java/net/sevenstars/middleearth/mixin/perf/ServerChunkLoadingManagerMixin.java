package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.world.chunk.Chunk;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.perf.SaveStageTimers;
import net.sevenstars.middleearth.perf.UnloadPacing;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

/**
 * Each chunk save copies the chunk, turns it into save data and queues that for the disk. Vanilla caps the queue only
 * for its few saves per tick; chunks unloading behind players, the timed autosave and the save-everything on stop are
 * queued without limit, so when the disk falls behind the queue grows into gigabytes (it ran an 8 GB server out of
 * memory at shutdown, and a 100-player server at autosave). Here unloading pauses while the queue is full (see
 * UnloadPacing), a running server's autosave leaves the rest to the per-tick saves (see AutosavePacing), and on shutdown
 * or during a flush save (save-all flush), a save that would overfill it waits for room, so a flush still writes every
 * queued unload.
 * Turning chunks into save data and compressing it runs on threads of its own (idle unless saving), so the disk thread
 * only writes; GenTraffic closes generation lanes while saves pile up, handing those cores to these threads.
 * -Dmiddleearth.maxSavesInFlight=N (default 256).
 */
@Mixin(ServerChunkLoadingManager.class)
public abstract class ServerChunkLoadingManagerMixin {
    @Unique private static final int MAX_SAVES_IN_FLIGHT = net.sevenstars.middleearth.perf.PerfSettings.number("maxSavesInFlight", 256);
    // a disk that never catches up must not hang the server
    @Unique private static final long MAX_WAIT_NANOS = 30_000_000_000L;

    @Shadow @Final private AtomicInteger chunksBeingSavedCount;
    @Shadow @Final net.minecraft.server.world.ServerWorld world;
    @Shadow @Final private it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<net.minecraft.server.world.ChunkHolder> currentChunkHolders;
    @Shadow @Final private it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<net.minecraft.server.world.ChunkHolder> chunksToUnload;
    @Shadow @Final private java.util.Queue<Runnable> unloadTaskQueue;
    @Unique private long middleearth$waitNanos; // time saves spent waiting, for the stats log

    // -Dmiddleearth.saveStats=true logs the save backlog every 10 s, for tuning
    @Unique private static final boolean MIDDLEEARTH$STATS = Boolean.getBoolean("middleearth.saveStats");
    @Unique private int middleearth$statsTicks;

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("TAIL"))
    private void middleearth$logStats(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (!MIDDLEEARTH$STATS || ++middleearth$statsTicks % 200 != 0) return;
        Runtime rt = Runtime.getRuntime();
        MiddleEarth.LOGGER.logInfoMsg("[saveStats] saving " + chunksBeingSavedCount.get() + ", unload tasks " + unloadTaskQueue.size()
                + ", waiting to unload " + chunksToUnload.size() + ", holders " + currentChunkHolders.size()
                + ", written " + net.sevenstars.middleearth.perf.SaveHandoffs.WRITTEN.getAndSet(0) + ", in flight " + (net.sevenstars.middleearth.perf.PrecompressedChunks.pendingBytes() >> 20) + " MB, heap used " + ((rt.totalMemory() - rt.freeMemory()) >> 20) + " MB, waited " + middleearth$waitNanos / 1_000_000 + " ms");
        middleearth$waitNanos = 0;
    }

    @Unique private final UnloadPacing middleearth$unloadPacing = new UnloadPacing(MAX_SAVES_IN_FLIGHT);
    @Unique private int middleearth$unloadBacklog;
    // set for the length of a flush save, whose drain of the queued unloads is vanilla's (see UnloadPacing.paces)
    @Unique private boolean middleearth$flushing;

    @WrapMethod(method = "save(Z)V", require = 1)
    private void middleearth$markFlush(boolean flush, Operation<Void> original) {
        boolean was = middleearth$flushing;
        middleearth$flushing = was || flush;
        try {
            original.call(flush);
        } finally {
            middleearth$flushing = was;
        }
    }

    // vanilla's max(0, queued - 2000): the unloads its drain runs regardless of the tick's time budget
    @WrapOperation(method = "unloadChunks", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(II)I"), require = 1, allow = 1)
    private int middleearth$startUnloadDrain(int zero, int overBacklog, Operation<Integer> original) {
        if (!UnloadPacing.paces(world.getServer(), middleearth$flushing)) return original.call(zero, overBacklog);
        middleearth$unloadBacklog = UnloadPacing.backlog(net.sevenstars.middleearth.perf.GenTraffic.heldChunksTight());
        return middleearth$unloadPacing.startDrain(unloadTaskQueue.size(), middleearth$unloadBacklog, middleearth$pacedBehind());
    }

    // each unload of the drain, those past the time budget included
    @WrapOperation(method = "unloadChunks", at = @At(value = "INVOKE", target = "Ljava/util/Queue;poll()Ljava/lang/Object;"), require = 1, allow = 1)
    private Object middleearth$unloadWhileDiskKeepsUp(Queue<?> queue, Operation<Object> original) {
        if (!UnloadPacing.paces(world.getServer(), middleearth$flushing) || middleearth$unloadPacing.mayRun(queue.size(), middleearth$unloadBacklog, middleearth$pacedBehind(), chunksBeingSavedCount.get()))
            return original.call(queue);
        return null; // ends the drain, as an empty queue does
    }

    // unloads within the time budget stay queued while the disk is behind
    @WrapOperation(method = "unloadChunks", at = @At(value = "INVOKE", target = "Ljava/util/function/BooleanSupplier;getAsBoolean()Z"), require = 1, allow = 1)
    private boolean middleearth$unloadInBudget(BooleanSupplier shouldKeepTicking, Operation<Boolean> original) {
        if (UnloadPacing.paces(world.getServer(), middleearth$flushing) && middleearth$pacedBehind()) return false;
        return original.call(shouldKeepTicking);
    }

    // behind by count, or by the bytes of save data still waiting for the disk (see PrecompressedChunks)
    @Unique
    private boolean middleearth$diskBehind() {
        return chunksBeingSavedCount.get() >= MAX_SAVES_IN_FLIGHT || net.sevenstars.middleearth.perf.PrecompressedChunks.overBudget();
    }

    // what the autosave and unload pacing go by; a gametest can hold it behind (see AutosavePacing.forceDiskBehind)
    @Unique
    private boolean middleearth$pacedBehind() {
        return middleearth$diskBehind() || net.sevenstars.middleearth.perf.AutosavePacing.forcedBehind();
    }

    @Unique private static final int MIDDLEEARTH$REFRESH_TICKS = 10;
    @Unique private int middleearth$refreshTicks;

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("TAIL"))
    private void middleearth$refreshSaveBytes(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (++middleearth$refreshTicks % MIDDLEEARTH$REFRESH_TICKS == 0) net.sevenstars.middleearth.perf.PrecompressedChunks.refreshPending();
    }

    @Shadow
    private void markChunkNeedsSaving(net.minecraft.util.math.ChunkPos pos) {
    }

    // the autosave's walk over every holder; once the disk is behind, each chunk it skips is queued for the per-tick saver
    // (see AutosavePacing)
    @WrapOperation(method = "save(Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/world/ServerChunkLoadingManager;save(Lnet/minecraft/server/world/ChunkHolder;J)Z"), require = 1, allow = 1)
    private boolean middleearth$paceAutosave(ServerChunkLoadingManager self, net.minecraft.server.world.ChunkHolder holder, long now,
                                             Operation<Boolean> original) {
        if (!net.sevenstars.middleearth.perf.AutosavePacing.leaveToTickSaver(world.getServer().isRunning(),
                middleearth$pacedBehind()))
            return original.call(self, holder, now);
        if (holder.isAccessible()) markChunkNeedsSaving(holder.getPos());
        net.sevenstars.middleearth.perf.AutosavePacing.left();
        return false;
    }

    // Vanilla turns chunks into save data on the world-generation workers, where saves queue behind generation while
    // the single disk thread waits for them. A few threads of their own keep saving at the disk's pace.
    @Unique private static final java.util.concurrent.ExecutorService MIDDLEEARTH$SERIALIZERS = java.util.concurrent.Executors.newFixedThreadPool(
            net.sevenstars.middleearth.perf.SaveLanes.SAVER_THREADS, new java.util.concurrent.ThreadFactory() {
                private final AtomicInteger count = new AtomicInteger();

                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "ME Chunk Saver " + count.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                }
            });

    @WrapOperation(method = "save(Lnet/minecraft/world/chunk/Chunk;)Z", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"), require = 1, allow = 1)
    private java.util.concurrent.CompletableFuture<?> middleearth$serializeOnSavers(java.util.function.Supplier<?> supplier, java.util.concurrent.Executor vanilla,
                                                                                 Operation<java.util.concurrent.CompletableFuture<?>> original) {
        // compressed here as well, so the world's single disk thread only writes bytes (see PrecompressedChunks)
        // each save takes one of the core budget's save permits while it runs
        long queuedAt = SaveStageTimers.start();
        java.util.function.Supplier<?> encoding = () -> net.sevenstars.middleearth.perf.cpu.CoreBudget.SAVES.run(() -> {
            SaveStageTimers.end(SaveStageTimers.Stage.WAIT_SAVER, queuedAt);
            long built = SaveStageTimers.start();
            Object nbt = supplier.get();
            SaveStageTimers.end(SaveStageTimers.Stage.BUILD, built);
            if (nbt instanceof net.minecraft.nbt.NbtCompound compound) {
                long compressed = SaveStageTimers.start();
                net.sevenstars.middleearth.perf.PrecompressedChunks.encode(compound);
                SaveStageTimers.end(SaveStageTimers.Stage.COMPRESS, compressed);
            }
            return nbt;
        });
        java.util.concurrent.CompletableFuture<?> packing = original.call(encoding, MIDDLEEARTH$SERIALIZERS);
        middleearth$packing = packing;
        return packing;
    }

    // the packing future from the line above, picked up by the handoff below (both run on the server thread in save)
    @Unique private java.util.concurrent.CompletableFuture<?> middleearth$packing;

    @SuppressWarnings("unchecked")
    @WrapOperation(method = "save(Lnet/minecraft/world/chunk/Chunk;)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/world/ServerChunkLoadingManager;set(Lnet/minecraft/util/math/ChunkPos;Ljava/util/function/Supplier;)Ljava/util/concurrent/CompletableFuture;"))
    private java.util.concurrent.CompletableFuture<Void> middleearth$handOffWhenPacked(ServerChunkLoadingManager self, net.minecraft.util.math.ChunkPos pos,
                                                                                    java.util.function.Supplier<net.minecraft.nbt.NbtCompound> join,
                                                                                    Operation<java.util.concurrent.CompletableFuture<Void>> original) {
        java.util.concurrent.CompletableFuture<?> packing = middleearth$packing;
        middleearth$packing = null;
        // without the hand-off, vanilla's disk thread waits for the packing itself, so that wait counts as waiting for the disk
        if (packing == null || !net.sevenstars.middleearth.perf.SaveHandoffs.ENABLED) {
            SaveStageTimers.handedToDisk(pos.toLong());
            return original.call(self, pos, join);
        }
        net.sevenstars.middleearth.perf.SaveHandoffs worker = (net.sevenstars.middleearth.perf.SaveHandoffs) ((VersionedChunkStorageAccessor) self).middleearth$getWorker();
        return worker.middleearth$handOff(pos, (java.util.concurrent.CompletableFuture<net.minecraft.nbt.NbtCompound>) packing,
                nbt -> {
                    SaveStageTimers.handedToDisk(pos.toLong());
                    return original.call(self, pos, (java.util.function.Supplier<net.minecraft.nbt.NbtCompound>) () -> nbt);
                });
    }

    @Inject(method = "save(Lnet/minecraft/world/chunk/Chunk;)Z", at = @At("HEAD"))
    private void middleearth$waitForDisk(Chunk chunk, CallbackInfoReturnable<Boolean> cir) {
        // while the server runs, unloading already pauses for the disk; stalling the tick here froze it for seconds. A flush
        // save is the exception: it drains every queued unload, so each save waits for room as on stop.
        if (!middleearth$diskBehind() || (world.getServer().isRunning() && !middleearth$flushing)) return;
        long start = System.nanoTime();
        try {
            while (middleearth$diskBehind()) {
                // no tick runs while stopping, so the bytes in flight are summed here
                net.sevenstars.middleearth.perf.PrecompressedChunks.refreshPending();
                if (System.nanoTime() - start > MAX_WAIT_NANOS) {
                    MiddleEarth.LOGGER.logWarn("Chunk saves are " + chunksBeingSavedCount.get() + " behind the disk after 30 s; saving on regardless");
                    return;
                }
                LockSupport.parkNanos(1_000_000L);
            }
        } finally {
            middleearth$waitNanos += System.nanoTime() - start;
        }
    }

    @Shadow @Final private net.minecraft.server.world.ChunkTaskScheduler worldGenScheduler;

    // Vanilla's queued turn holds the job itself; this one holds the job's cut-on-dispose link (see ChunkLoaderMixin).
    @Inject(method = "schedule", at = @At("HEAD"), cancellable = true)
    private void middleearth$scheduleByRef(net.minecraft.world.chunk.ChunkLoader loader, CallbackInfo ci) {
        ci.cancel();
        middleearth$schedule(loader);
    }

    @Unique
    private void middleearth$schedule(net.minecraft.world.chunk.ChunkLoader loader) {
        java.util.concurrent.atomic.AtomicReference<net.minecraft.world.chunk.ChunkLoader> ref = ((net.sevenstars.middleearth.perf.LoaderRef) loader).middleearth$ref();
        if (ref.get() == null) return; // cancelled and cleaned up before its first turn
        net.minecraft.world.chunk.AbstractChunkHolder holder = loader.getHolder();
        worldGenScheduler.add(() -> {
            net.minecraft.world.chunk.ChunkLoader live = ref.get();
            if (live == null) return;
            java.util.concurrent.CompletableFuture<?> pending = live.run();
            if (pending != null) pending.thenRun(() -> middleearth$schedule(live));
        }, holder.getPos().toLong(), holder::getCompletedLevel);
    }
}
