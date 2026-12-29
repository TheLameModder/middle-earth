package net.sevenstars.middleearth.mixin.mines;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.util.ErrorReporter;
import net.minecraft.world.ServerWorldAccess;
import net.sevenstars.middleearth.features.world.structure.StandFill;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

// A template's armour stands are filled from their tables as they spawn: the NBT handed to the entity factory, with its
// Pos already moved to the placed position, goes through StandFill (require = 1, so a mapping change fails at startup)
@Mixin(StructureTemplate.class)
public abstract class StandFillMixin {
    @ModifyArg(method = "spawnEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/structure/StructureTemplate;getEntity(Lnet/minecraft/util/ErrorReporter;Lnet/minecraft/world/ServerWorldAccess;Lnet/minecraft/nbt/NbtCompound;)Ljava/util/Optional;"), index = 2, require = 1)
    private NbtCompound middleearth$fillStand(ErrorReporter reporter, ServerWorldAccess world, NbtCompound nbt) {
        return StandFill.apply(nbt, world);
    }
}
