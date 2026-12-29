package net.sevenstars.middleearth.mixin.world;

import net.minecraft.block.pattern.CachedBlockPosition;
import net.minecraft.command.argument.BlockStateArgument;
import net.minecraft.server.command.FillCommand;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.util.math.BlockBox;
import net.sevenstars.middleearth.features.world.placed.PlacedCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** Blocks laid by /fill count as player-placed, unless switched off (see PlacedCommands). Its mode enum isn't public. */
@Mixin(FillCommand.class)
public class FillCommandPlacedMixin {
    @Inject(method = "execute", at = @At("RETURN"))
    private static void me$fill(ServerCommandSource source, BlockBox range, BlockStateArgument block, @Coerce Object mode,
                                Predicate<CachedBlockPosition> filter, boolean strict, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() > 0) PlacedCommands.afterFill(source, range, block.getBlockState());
    }
}
