package net.sevenstars.middleearth.mixin.world;

import net.minecraft.block.pattern.CachedBlockPosition;
import net.minecraft.command.argument.BlockStateArgument;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.command.SetBlockCommand;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.world.placed.PlacedCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** A block set by /setblock counts as player-placed, unless switched off (see PlacedCommands). */
@Mixin(SetBlockCommand.class)
public class SetBlockCommandPlacedMixin {
    @Inject(method = "execute", at = @At("RETURN"))
    private static void me$setBlock(ServerCommandSource source, BlockPos pos, BlockStateArgument block, SetBlockCommand.Mode mode,
                                    Predicate<CachedBlockPosition> filter, boolean strict, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() > 0) PlacedCommands.afterFill(source, new BlockBox(pos), block.getBlockState());
    }
}
