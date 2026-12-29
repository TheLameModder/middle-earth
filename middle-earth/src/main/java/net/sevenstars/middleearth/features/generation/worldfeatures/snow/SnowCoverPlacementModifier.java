package net.sevenstars.middleearth.features.generation.worldfeatures.snow;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.placementmodifier.AbstractConditionalPlacementModifier;
import net.minecraft.world.gen.placementmodifier.PlacementModifierType;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.chunkgen.Snowline;

// A snow feature (sticky snow, powder snow, frost-bitten plants) is placed only where the snow line says snow lies,
// so what a biome paints can never stand below the cover the ground itself was given
public final class SnowCoverPlacementModifier extends AbstractConditionalPlacementModifier {
    public enum Cover implements StringIdentifiable {
        PATCHY("patchy"), LASTING("lasting");

        public static final Codec<Cover> CODEC = StringIdentifiable.createCodec(Cover::values);
        private final String name;

        Cover(String name) {
            this.name = name;
        }

        @Override
        public String asString() {
            return name;
        }
    }

    public static final MapCodec<SnowCoverPlacementModifier> CODEC =
            Cover.CODEC.fieldOf("min").xmap(SnowCoverPlacementModifier::new, m -> m.min);
    public static final PlacementModifierType<SnowCoverPlacementModifier> TYPE = () -> CODEC;

    private final Cover min;

    public SnowCoverPlacementModifier(Cover min) {
        this.min = min;
    }

    public static void register() {
        Registry.register(Registries.PLACEMENT_MODIFIER_TYPE, MiddleEarth.id("snow_cover"), TYPE);
    }

    @Override
    protected boolean shouldPlace(FeaturePlacementContext context, Random random, BlockPos pos) {
        RegistryKey<Biome> key = context.getWorld().getBiome(pos).getKey().orElse(null);
        return switch (min) {
            case PATCHY -> Snowline.patchy(key, pos.getX(), pos.getZ(), pos.getY());
            case LASTING -> Snowline.lasting(key, pos.getX(), pos.getZ(), pos.getY());
        };
    }

    @Override
    public PlacementModifierType<?> getType() {
        return TYPE;
    }
}
