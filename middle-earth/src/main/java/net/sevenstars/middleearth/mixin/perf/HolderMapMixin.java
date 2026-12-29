package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.crash.CrashException;
import net.minecraft.world.chunk.WorldChunk;
import net.sevenstars.middleearth.perf.HolderMapView;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.io.Writer;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The visible holder map is kept up to date in place instead of copied whole on each tick the holders change (see
 * HolderMapView). The live map's two writes are recorded, the copy is replaced by the replay, and every read of the
 * visible map that can come from another thread takes the read lock: the holder lookup, the crash report and the dump.
 * Every walk of it on the server thread is bracketed as an open walk, so a publish reached mid-walk copies instead of
 * changing the walked map; the holder stream, consumed after its method returns, walks a copy of its own.
 * The lookup is a redirect rather than a wrap: it runs for every chunk lookup on the server and lighting threads, and
 * a wrap would allocate on each.
 */
@Mixin(ServerChunkLoadingManager.class)
public abstract class HolderMapMixin implements HolderMapView.Owner {
    @Shadow @Final ServerWorld world;
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> currentChunkHolders;
    @Shadow private volatile Long2ObjectLinkedOpenHashMap<ChunkHolder> chunkHolders;
    @Unique private final HolderMapView<ChunkHolder> middleearth$view = new HolderMapView<>();
    @Unique private Thread middleearth$serverThread;

    @Override
    public HolderMapView<?> middleearth$holderView() {
        return middleearth$view;
    }

    @Inject(method = "<init>", at = @At("TAIL"), require = 1)
    private void middleearth$rememberServerThread(CallbackInfo ci) {
        middleearth$serverThread = world.getServer().getThread();
    }

    @WrapOperation(method = "setLevel", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;put(JLjava/lang/Object;)Ljava/lang/Object;"), require = 1, allow = 1)
    private Object middleearth$recordPut(Long2ObjectLinkedOpenHashMap<ChunkHolder> map, long key, Object holder, Operation<Object> original) {
        if (map == currentChunkHolders) middleearth$view.recordPut(key, (ChunkHolder) holder);
        return original.call(map, key, holder);
    }

    @WrapOperation(method = "unloadChunks", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;remove(J)Ljava/lang/Object;"), require = 1, allow = 1)
    private Object middleearth$recordRemove(Long2ObjectLinkedOpenHashMap<ChunkHolder> map, long key, Operation<Object> original) {
        if (map == currentChunkHolders) middleearth$view.recordRemove(key);
        return original.call(map, key);
    }

    // vanilla assigns the result to the visible map: the same map, replayed, or a fresh copy swapped in under the lock
    @WrapOperation(method = "updateHolderMap", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;clone()Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;"), require = 1, allow = 1)
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> middleearth$publish(Long2ObjectLinkedOpenHashMap<ChunkHolder> live,
                                                                       Operation<Long2ObjectLinkedOpenHashMap<ChunkHolder>> original) {
        Long2ObjectLinkedOpenHashMap<ChunkHolder> visible = chunkHolders;
        if (middleearth$view.replay(visible, live)) return visible;
        Long2ObjectLinkedOpenHashMap<ChunkHolder> fresh = original.call(live);
        long stamp = middleearth$view.beginWrite();
        try {
            chunkHolders = fresh;
        } finally {
            middleearth$view.endWrite(stamp);
        }
        return fresh;
    }

    @Redirect(method = "getChunkHolder", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;get(J)Ljava/lang/Object;"), require = 1, allow = 1)
    private Object middleearth$lookup(Long2ObjectLinkedOpenHashMap<ChunkHolder> visible, long key) {
        if (Thread.currentThread() == middleearth$serverThread) return visible.get(key);
        return middleearth$view.readGet(visible, key);
    }

    @WrapMethod(method = "crash", require = 1)
    private CrashException middleearth$crashReport(IllegalStateException exception, String details, Operation<CrashException> original) {
        long stamp = middleearth$openWalk();
        try {
            return original.call(exception, details);
        } finally {
            middleearth$closeWalk(stamp);
        }
    }

    @WrapMethod(method = "dump", require = 1)
    private void middleearth$dump(Writer writer, Operation<Void> original) throws IOException {
        long stamp = middleearth$openWalk();
        try {
            original.call(writer);
        } finally {
            middleearth$closeWalk(stamp);
        }
    }

    @WrapMethod(method = "forEachChunk", require = 1)
    private void middleearth$forEachChunk(Consumer<WorldChunk> action, Operation<Void> original) {
        long stamp = middleearth$openWalk();
        try {
            original.call(action);
        } finally {
            middleearth$closeWalk(stamp);
        }
    }

    @WrapMethod(method = "save(Z)V", require = 1)
    private void middleearth$save(boolean flush, Operation<Void> original) {
        long stamp = middleearth$openWalk();
        try {
            original.call(flush);
        } finally {
            middleearth$closeWalk(stamp);
        }
    }

    @WrapMethod(method = "saveChunks", require = 1)
    private void middleearth$saveChunks(BooleanSupplier shouldKeepTicking, Operation<Void> original) {
        long stamp = middleearth$openWalk();
        try {
            original.call(shouldKeepTicking);
        } finally {
            middleearth$closeWalk(stamp);
        }
    }

    @WrapMethod(method = "collectSpawningChunks", require = 1)
    private void middleearth$collectSpawningChunks(List<WorldChunk> chunks, Operation<Void> original) {
        long stamp = middleearth$openWalk();
        try {
            original.call(chunks);
        } finally {
            middleearth$closeWalk(stamp);
        }
    }

    // the stream is consumed after this method returns, beyond any bracket: it walks a copy (a rare call, at loading)
    @ModifyExpressionValue(method = "getChunkHolders", at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/world/ServerChunkLoadingManager;chunkHolders:Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;"),
            require = 1, allow = 1)
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> middleearth$streamCopy(Long2ObjectLinkedOpenHashMap<ChunkHolder> visible) {
        long stamp = middleearth$openWalk();
        try {
            return visible.clone();
        } finally {
            middleearth$closeWalk(stamp);
        }
    }

    // on the server thread an open walk (returns 0); elsewhere the read lock (returns its stamp, never 0)
    @Unique
    private long middleearth$openWalk() {
        if (Thread.currentThread() == middleearth$serverThread) {
            middleearth$view.beginIteration();
            return 0L;
        }
        return middleearth$view.beginRead();
    }

    @Unique
    private void middleearth$closeWalk(long stamp) {
        if (stamp == 0L) middleearth$view.endIteration();
        else middleearth$view.endRead(stamp);
    }
}
