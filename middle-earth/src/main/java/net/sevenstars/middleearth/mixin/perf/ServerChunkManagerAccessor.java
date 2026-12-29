package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.world.ChunkLevelManager;
import net.minecraft.server.world.ServerChunkManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The world's level manager, read by StopDiagnostics. */
@Mixin(ServerChunkManager.class)
public interface ServerChunkManagerAccessor {
    @Accessor("levelManager")
    ChunkLevelManager middleearth$getLevelManager();
}
