package net.sevenstars.middleearth.features.generation.worldfeatures.platedfood;

import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.block.plate.PlateBlockEntity;
import net.sevenstars.middleearth.features.generation.worldfeatures.chain.ChainFeatureConfig;

/**
 * A plate set down by worldgen with a loot table to fill it. Generation only records the table, its seed and that the
 * plate was placed; the plate's own server ticker rolls the loot once the chunk is live, since a worldgen region is no
 * server world and has no loot context.
 */
public class PlatedFoodFeature extends Feature<PlatedFoodFeatureConfig> {

    public PlatedFoodFeature(Codec<PlatedFoodFeatureConfig> configCodec) {
        super(configCodec);
    }

    @Override
    public boolean generate(FeatureContext<PlatedFoodFeatureConfig> context) {
        BlockPos blockPos = context.getOrigin();
        StructureWorldAccess structureWorldAccess = context.getWorld();
        Random random = context.getRandom();
        PlatedFoodFeatureConfig config = context.getConfig();
        Identifier lootTableIdentifier = config.lootTable;

        this.setBlockState(structureWorldAccess, blockPos, config.plate);

        if (structureWorldAccess.getBlockEntity(blockPos) instanceof PlateBlockEntity plateBlockEntity) {
            plateBlockEntity.setLootTable(RegistryKey.of(RegistryKeys.LOOT_TABLE, lootTableIdentifier), random.nextLong());
            plateBlockEntity.setBlockPlaced();
        }
        return true;
    }
}
