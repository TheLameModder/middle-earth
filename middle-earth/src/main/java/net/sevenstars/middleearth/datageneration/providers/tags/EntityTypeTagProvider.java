package net.sevenstars.middleearth.datageneration.providers.tags;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagProvider;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.EntityTypeTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.entity.EntitiesME;
import net.sevenstars.middleearth.entity.EntityTypeTagsME;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;
import net.sevenstars.middleearth.features.wildlife.animals.EastAnimals;
import net.sevenstars.middleearth.features.wildlife.animals.ShirePonies;
import net.sevenstars.middleearth.features.wildlife.animals.Stoutsnouts;
import net.sevenstars.middleearth.features.wildlife.saddlebags.Saddlebags;

import java.util.concurrent.CompletableFuture;

/**
 * Entity type tags: which animals are game, livestock, prey or mounts, and which of our creatures join vanilla's
 * groups. Wild Things animals are optional, so the tags still load without that mod.
 */
public class EntityTypeTagProvider extends FabricTagProvider<EntityType<?>> {
    private static final String WILD_THINGS = "wild-things";
    private static final TagKey<EntityType<?>> SHADOW_BEASTS = TagKey.of(RegistryKeys.ENTITY_TYPE, MiddleEarth.id("shadow_beasts"));

    public EntityTypeTagProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registriesFuture) {
        super(output, RegistryKeys.ENTITY_TYPE, registriesFuture);
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup lookup) {
        hunting();
        mounts();
        vanillaGroups();
    }

    private void hunting() {
        builder(EntityTypeTagsME.GAME).add(key(EntityType.RABBIT)).addOptional(wild("deer")).addOptional(wild("pheasant"));
        builder(EntityTypeTagsME.WILD_LIVESTOCK).add(key(EntityType.COW), key(EntityType.PIG), key(EntityType.SHEEP), key(EntityType.CHICKEN))
                .addOptional(wild("duck")).addOptional(wild("goose"));
        builder(SHADOW_BEASTS).add(key(EntitiesME.WARG), key(EntitiesME.CAVE_TROLL), key(EntitiesME.STONE_TROLL));
        builder(EntityTypeTagsME.NPC_ENEMIES).add(key(EntitiesME.SNOW_TROLL), key(EntitiesME.STONE_TROLL), key(EntitiesME.CAVE_TROLL),
                key(EntitiesME.WARG), key(EntitiesME.GAURHOTH)).addTag(SHADOW_BEASTS);
        builder(EntityTypeTagsME.WARG_PREY).addOptional(wild("deer")).add(key(EntityType.RABBIT), key(EntityType.SHEEP), key(EntityType.GOAT),
                key(EntitiesME.BROADHOOF_GOAT), key(EntitiesME.GREAT_HORN), key(ShirePonies.SHIRE_PONY));
        builder(EntityTypeTagsME.WARG_PREY_WHEN_TAMED).add(key(EntitiesME.BROADHOOF_GOAT), key(EntitiesME.GREAT_HORN));
    }

    private void mounts() {
        builder(Saddlebags.CAN_WEAR).add(key(EntityType.HORSE), key(EntityType.DONKEY), key(EntityType.MULE), key(EntityType.CAMEL),
                key(ShirePonies.SHIRE_PONY), key(EntitiesME.BROADHOOF_GOAT), key(EntitiesME.GREAT_HORN), key(EntitiesME.WARG),
                key(Stoutsnouts.STOUTSNOUT_BOAR));
        // ridden through water like a horse: they swim with a rider and throw them only when they go under
        builder(EntityTypeTags.CAN_FLOAT_WHILE_RIDDEN).add(key(ShirePonies.SHIRE_PONY), key(EntitiesME.BROADHOOF_GOAT), key(EntitiesME.GREAT_HORN),
                key(Stoutsnouts.STOUTSNOUT_BOAR));
        builder(EntityTypeTags.DISMOUNTS_UNDERWATER).add(key(ShirePonies.SHIRE_PONY), key(EntitiesME.BROADHOOF_GOAT), key(EntitiesME.GREAT_HORN),
                key(Stoutsnouts.STOUTSNOUT_BOAR));
        builder(EntityTypeTags.POWDER_SNOW_WALKABLE_MOBS).add(key(ShirePonies.SHIRE_PONY));
    }

    private void vanillaGroups() {
        builder(EntityTypeTags.AQUATIC).add(key(DeepCreatures.LUNG_KRAKEN), key(DeepCreatures.BLIND_CAVE_FISH));
        builder(EntityTypeTags.AXOLOTL_HUNT_TARGETS).add(key(DeepCreatures.BLIND_CAVE_FISH));
        builder(EntityTypeTags.CAN_BREATHE_UNDER_WATER).add(key(DeepCreatures.BLIND_CAVE_FISH));
        builder(EntityTypeTags.NOT_SCARY_FOR_PUFFERFISH).add(key(DeepCreatures.BLIND_CAVE_FISH));
        builder(EntityTypeTags.FALL_DAMAGE_IMMUNE).add(key(EastAnimals.RAVEN), key(EastAnimals.THRUSH));
        builder(EntityTypeTags.UNDEAD).add(key(EntitiesME.BARROW_WIGHT), key(EntitiesME.BARROW_WIGHT_ENCHANTER), key(DeepCreatures.FUNGUS_DWARF),
                key(DeepCreatures.FUNGUS_ORC), key(DeepCreatures.FUNGUS_GOBLIN), key(DeepCreatures.FUNGUS_TROLL));
    }

    private static RegistryKey<EntityType<?>> key(EntityType<?> type) {
        return Registries.ENTITY_TYPE.getKey(type).orElseThrow();
    }

    private static RegistryKey<EntityType<?>> wild(String name) {
        return RegistryKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of(WILD_THINGS, name));
    }
}
