package net.sevenstars.middleearth.mixin.world;

import net.minecraft.block.pattern.CachedBlockPosition;
import net.minecraft.server.command.CloneCommand;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.world.placed.PlacedCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** Blocks copied by /clone count as player-placed, unless switched off; spots a move empties lose their flags. */
@Mixin(CloneCommand.class)
public class CloneCommandPlacedMixin {
    @Inject(method = "execute", at = @At("RETURN"))
    private static void me$clone(ServerCommandSource source, @Coerce Object begin, @Coerce Object end, @Coerce Object destination,
                                 Predicate<CachedBlockPosition> filter, @Coerce Object mode, boolean strict, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() <= 0) return;
        CloneDimensionalPosAccessor from = (CloneDimensionalPosAccessor) begin;
        CloneDimensionalPosAccessor to = (CloneDimensionalPosAccessor) end;
        CloneDimensionalPosAccessor at = (CloneDimensionalPosAccessor) destination;
        BlockBox sourceBox = BlockBox.create(from.me$position(), to.me$position());
        BlockPos origin = at.me$position();
        BlockBox target = BlockBox.create(origin, origin.add(sourceBox.getDimensions()));
        PlacedCommands.afterCloneSource(from.me$dimension(), sourceBox);
        PlacedCommands.afterCopy(source, at.me$dimension(), target);
    }
}
