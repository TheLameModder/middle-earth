package net.sevenstars.middleearth.features.wildlife.animals;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnLocationTypes;
import net.minecraft.entity.SpawnRestriction;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.SpawnSettings;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.registration.ItemRegistrar;
import net.sevenstars.middleearth.datageneration.content.TranslationEntries;
import net.sevenstars.middleearth.item.utils.ItemGroupsME;

import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.*;

/**
 * Stoutsnout boars, the Dwarves' mount, found in small wild herds in the Iron Hills and about the Lonely Mountain;
 * now and then a Great Stoutsnout runs with one: the same boar at {@link #GREAT_SCALE}, drawn and sized alike.
 */
public class Stoutsnouts {
    public static final float GREAT_SCALE = 1.35F;
    private static final float WIDTH = 1.2F, HEIGHT = 1.2F, EYE = 1.0F;
    // the saddle's top stands 21 px up and 1.5 px behind the middle; a seated player's hips sit 0.103 above their
    // seat, so this puts them on the saddle rather than over it
    private static final float SEAT = 1.21F, SEAT_BACK = -0.094F;
    public static final EntityType<StoutsnoutEntity> STOUTSNOUT_BOAR = register("stoutsnout_boar",
        EntityType.Builder.create(StoutsnoutEntity::new, SpawnGroup.CREATURE).dimensions(WIDTH, HEIGHT).eyeHeight(EYE)
            .passengerAttachments(new Vec3d(0, SEAT, SEAT_BACK)).maxTrackingRange(10));
    public static final Item STOUTSNOUT_BOAR_SPAWN_EGG = ItemRegistrar.register("stoutsnout_boar_spawn_egg", SpawnEggItem::new,
        new Item.Settings().spawnEgg(STOUTSNOUT_BOAR), ItemGroupsME.SPAWN_EGGS_CONTENTS);
    public static final EntityType<GreatStoutsnoutEntity> GREAT_STOUTSNOUT = register("great_stoutsnout",
        EntityType.Builder.create(GreatStoutsnoutEntity::new, SpawnGroup.CREATURE).dimensions(WIDTH * GREAT_SCALE, HEIGHT * GREAT_SCALE)
            .eyeHeight(EYE * GREAT_SCALE).passengerAttachments(new Vec3d(0, SEAT * GREAT_SCALE, SEAT_BACK * GREAT_SCALE)).maxTrackingRange(10));
    public static final Item GREAT_STOUTSNOUT_SPAWN_EGG = ItemRegistrar.register("great_stoutsnout_spawn_egg", SpawnEggItem::new,
        new Item.Settings().spawnEgg(GREAT_STOUTSNOUT), ItemGroupsME.SPAWN_EGGS_CONTENTS);

    private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, MiddleEarth.id(name));
        EntityType<T> type = Registry.register(Registries.ENTITY_TYPE, key, builder.build(key));
        TranslationEntries.entityEntries.add(type);
        return type;
    }

    public static void register() {
        FabricDefaultAttributeRegistry.register(STOUTSNOUT_BOAR, StoutsnoutEntity.createStoutsnoutAttributes());
        FabricDefaultAttributeRegistry.register(GREAT_STOUTSNOUT, GreatStoutsnoutEntity.createGreatStoutsnoutAttributes());
        SpawnRestriction.register(STOUTSNOUT_BOAR, SpawnLocationTypes.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MobEntity::canMobSpawn);
        SpawnRestriction.register(GREAT_STOUTSNOUT, SpawnLocationTypes.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MobEntity::canMobSpawn);
        TruffleGround.register();
        BiomeModifications.create(MiddleEarth.id("stoutsnout_boars")).add(ModificationPhase.ADDITIONS,
            BiomeSelectors.includeByKey(IRON_HILLS_PLAINS, IRON_HILLS_BASE, IRON_HILLS,
                LONELY_MOUNTAIN_FOOTHILLS, LONELY_MOUNTAIN_BASE, LONELY_MOUNTAIN, LONELY_MOUNTAIN_TAIGA),
            ctx -> ctx.getSpawnSettings().addSpawn(SpawnGroup.CREATURE, new SpawnSettings.SpawnEntry(STOUTSNOUT_BOAR, 2, 4), 3));
    }
}
