package net.sevenstars.middleearth.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.advancement.PlayerAdvancementTracker;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

/**
 * Our recipe advancements became the recipe-unlock index, so an older player file lists thousands of ids that no
 * longer exist. Vanilla warns once for each; these are counted and logged as one line per file instead. The known
 * recipes are kept in the player's recipe book, not here, so nothing is lost. Other missing ids warn as vanilla does.
 */
@Mixin(PlayerAdvancementTracker.class)
public abstract class RetiredRecipeAdvancementLogMixin {
    @Unique
    private static final String RETIRED_PREFIX = "recipes/";

    @Shadow @Final private Path filePath;

    @Unique
    private int middleearth$retired;

    @WrapOperation(method = "method_53639", at = @At(value = "INVOKE",
            target = "Lorg/slf4j/Logger;warn(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V"), require = 1)
    private void middleearth$countRetired(Logger logger, String message, Object id, Object file, Operation<Void> original) {
        if (id instanceof Identifier identifier && identifier.getNamespace().equals(MiddleEarth.MOD_ID)
                && identifier.getPath().startsWith(RETIRED_PREFIX)) {
            middleearth$retired++;
            return;
        }
        original.call(logger, message, id, file);
    }

    @Inject(method = "loadProgressMap", at = @At("TAIL"), require = 1)
    private void middleearth$logRetired(CallbackInfo ci) {
        if (middleearth$retired == 0) return;
        MiddleEarth.LOGGER.logInfoMsg("Dropped " + middleearth$retired + " retired recipe advancements from " + filePath
                + "; the recipes stay in the recipe book");
        middleearth$retired = 0;
    }
}
