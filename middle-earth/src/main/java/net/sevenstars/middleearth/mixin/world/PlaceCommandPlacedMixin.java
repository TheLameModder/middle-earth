package net.sevenstars.middleearth.mixin.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.command.PlaceCommand;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.features.world.placed.PlacedCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Everything /place builds counts as player-placed, unless switched off (see PlacedCommands). A template fills a known
 * box; a feature, jigsaw or structure can reach anywhere, so the blocks it sets are collected while it runs.
 */
@Mixin(PlaceCommand.class)
public class PlaceCommandPlacedMixin {
    @Inject(method = "executePlaceTemplate", at = @At("RETURN"))
    private static void me$placeTemplate(ServerCommandSource source, Identifier id, BlockPos pos, BlockRotation rotation, BlockMirror mirror,
                                         float integrity, int seed, boolean strict, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() <= 0) return;
        BlockBox box = PlacedCommands.templateBox(source, id, pos, rotation, mirror);
        if (box != null) PlacedCommands.afterCopy(source, source.getWorld(), box);
    }

    @WrapMethod(method = "executePlaceFeature")
    private static int me$placeFeature(ServerCommandSource source, RegistryEntry.Reference<ConfiguredFeature<?, ?>> feature, BlockPos pos,
                                       Operation<Integer> original) {
        return PlacedCommands.capture(source, () -> original.call(source, feature, pos));
    }

    @WrapMethod(method = "executePlaceJigsaw")
    private static int me$placeJigsaw(ServerCommandSource source, RegistryEntry<StructurePool> pool, Identifier target, int depth, BlockPos pos,
                                      Operation<Integer> original) {
        return PlacedCommands.capture(source, () -> original.call(source, pool, target, depth, pos));
    }

    @WrapMethod(method = "executePlaceStructure")
    private static int me$placeStructure(ServerCommandSource source, RegistryEntry.Reference<Structure> structure, BlockPos pos,
                                         Operation<Integer> original) {
        return PlacedCommands.capture(source, () -> original.call(source, structure, pos));
    }
}
