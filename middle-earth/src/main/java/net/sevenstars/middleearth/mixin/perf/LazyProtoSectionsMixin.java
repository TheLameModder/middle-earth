package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.PalettesFactory;
import net.minecraft.world.chunk.ProtoChunk;
import net.sevenstars.middleearth.perf.LazySections;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A fresh ProtoChunk skips the constructor's fill of its section array and fills it, exactly as vanilla would, on the
 * first read of the array (see LazySections). The palettes are kept until then; null means filled or never lazy.
 */
@Mixin(Chunk.class)
public abstract class LazyProtoSectionsMixin implements LazySections.Lazy {
    @Shadow
    private static void fillSectionArray(PalettesFactory palettes, ChunkSection[] sections) {
    }

    @Unique
    @Nullable
    private volatile PalettesFactory middleearth$pendingPalettes;

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/chunk/Chunk;fillSectionArray(Lnet/minecraft/world/chunk/PalettesFactory;[Lnet/minecraft/world/chunk/ChunkSection;)V"),
            require = 1)
    private void middleearth$deferFill(PalettesFactory palettes, ChunkSection[] sections, Operation<Void> original,
                                       @Local(argsOnly = true) @Nullable ChunkSection[] given) {
        if (LazySections.ENABLED && given == null && ((Object) this).getClass() == ProtoChunk.class) {
            middleearth$pendingPalettes = palettes;
            return;
        }
        original.call(palettes, sections);
    }

    @ModifyExpressionValue(method = {"getSectionArray", "getBiomeForNoiseGen"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/chunk/Chunk;sectionArray:[Lnet/minecraft/world/chunk/ChunkSection;",
                    opcode = Opcodes.GETFIELD), require = 2)
    private ChunkSection[] middleearth$fillOnFirstRead(ChunkSection[] sections) {
        if (middleearth$pendingPalettes != null) middleearth$fill(sections);
        return sections;
    }

    // the array's writes come before the volatile clear, so a thread that reads null sees every section filled
    @Unique
    private synchronized void middleearth$fill(ChunkSection[] sections) {
        PalettesFactory palettes = middleearth$pendingPalettes;
        if (palettes == null) return;
        fillSectionArray(palettes, sections);
        middleearth$pendingPalettes = null;
    }

    @Override
    public boolean middleearth$sectionsPending() {
        return middleearth$pendingPalettes != null;
    }
}
