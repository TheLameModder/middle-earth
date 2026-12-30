package net.sevenstars.middleearth.datageneration.providers.loot;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentLevelBasedValue;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.condition.KilledByPlayerLootCondition;
import net.minecraft.loot.condition.LocationCheckLootCondition;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.condition.RandomChanceLootCondition;
import net.minecraft.loot.condition.RandomChanceWithEnchantedBonusLootCondition;
import net.minecraft.loot.entry.EmptyEntry;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.entry.LeafEntry;
import net.minecraft.loot.function.EnchantedCountIncreaseLootFunction;
import net.minecraft.loot.function.LootFunction;
import net.minecraft.loot.function.SetComponentsLootFunction;
import net.minecraft.loot.function.SetCountLootFunction;
import net.minecraft.loot.function.SetDamageLootFunction;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.loot.provider.number.LootNumberProvider;
import net.minecraft.loot.provider.number.UniformLootNumberProvider;
import net.minecraft.predicate.entity.LocationPredicate;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.items.rings.InscriptionWordLootFunction;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;

/**
 * Short builders for the structure, remains, archaeology and creature loot tables, so each table reads as its pools
 * and entries. Our items are named by path and fail the run when missing; parts that need the registries (biomes,
 * looting) come from an instance made per run.
 */
public final class LootKit {
    private final RegistryWrapper.WrapperLookup lookup;

    LootKit(RegistryWrapper.WrapperLookup lookup) {
        this.lookup = lookup;
    }

    static RegistryKey<LootTable> key(String path) {
        return RegistryKey.of(RegistryKeys.LOOT_TABLE, MiddleEarth.id(path));
    }

    /** One of our items by path; a missing one stops the run rather than writing air. */
    static Item me(String path) {
        Identifier id = MiddleEarth.id(path);
        return Registries.ITEM.getOptionalValue(id).orElseThrow(() -> new IllegalStateException("No item " + id + " for a loot table"));
    }

    static LootTable.Builder table() {
        return LootTable.builder();
    }

    static LootPool.Builder pool(float rolls) {
        return LootPool.builder().rolls(ConstantLootNumberProvider.create(rolls));
    }

    static LootPool.Builder pool(LootNumberProvider rolls) {
        return LootPool.builder().rolls(rolls);
    }

    static LootNumberProvider between(float min, float max) {
        return UniformLootNumberProvider.create(min, max);
    }

    static LootNumberProvider exactly(float value) {
        return ConstantLootNumberProvider.create(value);
    }

    static LeafEntry.Builder<?> item(ItemConvertible item) {
        return ItemEntry.builder(item);
    }

    static LeafEntry.Builder<?> item(ItemConvertible item, int weight) {
        return ItemEntry.builder(item).weight(weight);
    }

    static LeafEntry.Builder<?> nothing(int weight) {
        return EmptyEntry.builder().weight(weight);
    }

    static LootFunction.Builder count(float count) {
        return SetCountLootFunction.builder(exactly(count));
    }

    static LootFunction.Builder count(float min, float max) {
        return SetCountLootFunction.builder(between(min, max));
    }

    static LootFunction.Builder damage(float damage) {
        return SetDamageLootFunction.builder(exactly(damage));
    }

    static LootFunction.Builder damage(float min, float max) {
        return SetDamageLootFunction.builder(between(min, max));
    }

    static LootFunction.Builder lorePage(String page) {
        return SetComponentsLootFunction.builder(DataComponentTypesME.LORE_PAGE,
                RegistryKey.of(DynamicRegistriesME.RING_LORE_PAGE, MiddleEarth.id(page)));
    }

    static LootFunction.Builder loreTome(String tome) {
        return SetComponentsLootFunction.builder(DataComponentTypesME.RING_LORE_TOME,
                RegistryKey.of(DynamicRegistriesME.RING_LORE_TOME, MiddleEarth.id(tome)));
    }

    static LootFunction.Builder inscriptionWord() {
        return InscriptionWordLootFunction.builder();
    }

    static LootCondition.Builder chance(float chance) {
        return RandomChanceLootCondition.builder(chance);
    }

    static LootCondition.Builder killedByPlayer() {
        return KilledByPlayerLootCondition.builder();
    }

    /** More of the drop for each level of looting. */
    EnchantedCountIncreaseLootFunction.Builder looting(LootNumberProvider perLevel) {
        return EnchantedCountIncreaseLootFunction.builder(lookup, perLevel);
    }

    /** A chance that grows with looting: base at level one, then so much more per level. */
    LootCondition.Builder lootingChance(float unenchanted, float base, float perLevelAboveFirst) {
        RegistryEntry<Enchantment> looting = lookup.getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(Enchantments.LOOTING);
        EnchantmentLevelBasedValue enchanted = EnchantmentLevelBasedValue.linear(base, perLevelAboveFirst);
        return () -> new RandomChanceWithEnchantedBonusLootCondition(unenchanted, enchanted, looting);
    }

    LootCondition.Builder inBiome(RegistryKey<Biome> biome) {
        return LocationCheckLootCondition.builder(LocationPredicate.Builder.createBiome(lookup.getOrThrow(RegistryKeys.BIOME).getOrThrow(biome)));
    }
}
