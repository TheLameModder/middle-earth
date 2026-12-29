package net.sevenstars.middleearth.features.curing.compat;

import me.shedaniel.rei.api.common.registry.display.ServerDisplayRegistry;
import me.shedaniel.rei.api.common.util.EntryIngredients;
import net.minecraft.server.MinecraftServer;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.config.GameplayConfigME;
import net.sevenstars.middleearth.features.cooking.compat.CookingDisplay;
import net.sevenstars.middleearth.features.cooking.compat.DryingDisplays;
import net.sevenstars.middleearth.features.curing.Cure;
import net.sevenstars.middleearth.features.curing.Curing;
import net.sevenstars.middleearth.features.curing.SaltingRecipe;

import java.util.List;

/** The cures on the drying rack's REI page: the raw piece and its salt, and what the rack cures it into in air and in smoke. */
public final class CureDisplays {
    private static final String NOTE = "rei." + MiddleEarth.MOD_ID + ".curing";

    private CureDisplays() {}

    public static void register(ServerDisplayRegistry registry, MinecraftServer server) {
        String minutes = String.valueOf(Math.max(1, GameplayConfigME.DRYING_SECONDS * GameplayConfigME.CURING_TIME_FACTOR / 60));
        server.getRegistryManager().getOptional(Curing.CURE).ifPresent(cures -> cures.forEach(cure -> {
            var inputs = List.of(EntryIngredients.of(cure.input()), EntryIngredients.ofItemTag(SaltingRecipe.SALT));
            registry.add(new CookingDisplay(DryingDisplays.DRYING_RACK.getIdentifier(), inputs,
                List.of(EntryIngredients.of(cure.air())), NOTE, List.of(minutes)));
            if (!cure.smoked().isOf(cure.air().getItem())) {
                registry.add(new CookingDisplay(DryingDisplays.DRYING_RACK.getIdentifier(), inputs,
                    List.of(EntryIngredients.of(cure.smoked())), NOTE + ".smoked", List.of()));
            }
        }));
    }
}
