package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.world.chunk.PalettesFactory;
import net.minecraft.world.chunk.SerializedChunk;
import net.sevenstars.middleearth.perf.SectionNbt;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Section containers are written to NBT directly on save (SectionNbt); the same compound the codec would build. */
@Mixin(SerializedChunk.class)
public abstract class SectionNbtMixin {
    @Shadow @Final private PalettesFactory containerFactory;

    @WrapOperation(method = "serialize", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/NbtCompound;put(Ljava/lang/String;Lcom/mojang/serialization/Codec;Ljava/lang/Object;)V"), require = 1)
    private <T> void middleearth$directSection(NbtCompound nbt, String key, Codec<T> codec, T value, Operation<Void> original) {
        NbtElement direct = SectionNbt.encode(containerFactory, codec, value);
        if (direct != null) nbt.put(key, direct);
        else original.call(nbt, key, codec, value);
    }
}
