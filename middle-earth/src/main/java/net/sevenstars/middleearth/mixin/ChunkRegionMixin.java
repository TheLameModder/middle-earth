package net.sevenstars.middleearth.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkRegion;
import net.sevenstars.middleearth.features.generation.chunkgen.HoldDecorationGuard;
import net.sevenstars.middleearth.features.generation.chunkgen.StructureShield;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkRegion.class)
public class ChunkRegionMixin implements StructureShield.Holder, HoldDecorationGuard.Cache {
    // set while this region's chunk is decorated, see StructureShield.around
    @Unique private StructureShield.State middleearth$shield;
    @Unique private byte middleearth$holdsNear;

    @Override
    public byte middleearth$holdsNear() {
        return middleearth$holdsNear;
    }

    @Override
    public void middleearth$setHoldsNear(byte answer) {
        middleearth$holdsNear = answer;
    }

    @Override
    public StructureShield.State middleearth$getShield() {
        return middleearth$shield;
    }

    @Override
    public void middleearth$setShield(StructureShield.State state) {
        middleearth$shield = state;
    }

    // setBlockState and the ores ask this before writing; a return-value hook, as a cancellable one built a callback
    // object on every block written during generation. The answer is the same: false where vanilla or the shield says no
    @ModifyReturnValue(method = "isValidForSetBlock", at = @At("RETURN"), require = 1)
    private boolean shieldStructures(boolean valid, BlockPos pos) {
        return valid && !StructureShield.blocks(middleearth$shield, pos);
    }
}
