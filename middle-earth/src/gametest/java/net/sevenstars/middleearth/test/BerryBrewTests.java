package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.brew.Brew;
import net.sevenstars.middleearth.features.cooking.herb.Drying;
import net.sevenstars.middleearth.features.cooking.herb.Herb;
import net.sevenstars.middleearth.features.cooking.herb.HerbItems;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;
import net.sevenstars.middleearth.features.drinks.Drinks;
import net.sevenstars.middleearth.features.drinks.HeartyEffect;
import net.sevenstars.middleearth.features.remedies.RemedyHerbs;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;

/** Rowan, juniper and myrtle berries: the Hearty effect, rowan's cure for Dread, and the brews and recipes they make. */
public class BerryBrewTests {
    private static Item me(String path) {
        return Registries.ITEM.get(MiddleEarth.id(path));
    }

    @GameTest
    public void heartyCutsDamageByFivePercentALevel(TestContext context) {
        PigEntity pig = context.spawnEntity(EntityType.PIG, 1, 2, 1);
        var sources = context.getWorld().getDamageSources();
        context.assertTrue(HeartyEffect.reduce(pig, sources.generic(), 20F) == 20F, "no Hearty, no cut");

        pig.addStatusEffect(new StatusEffectInstance(Drinks.HEARTY, 600, 0));
        context.assertTrue(Math.abs(HeartyEffect.reduce(pig, sources.generic(), 20F) - 19F) < 1e-4, "Hearty I takes 5%");
        context.assertTrue(HeartyEffect.reduce(pig, sources.outOfWorld(), 20F) == 20F, "damage that passes through Resistance passes through Hearty");

        pig.addStatusEffect(new StatusEffectInstance(Drinks.HEARTY, 600, 1));
        context.assertTrue(Math.abs(HeartyEffect.reduce(pig, sources.generic(), 20F) - 18F) < 1e-4, "Hearty II takes 10%");

        // through the real damage path: a pig has no armour, so only Hearty II's 10% comes off
        float before = pig.getHealth();
        pig.damage(context.getWorld(), sources.generic(), 4F);
        context.assertTrue(Math.abs(before - pig.getHealth() - 3.6F) < 1e-3, "taking 4 damage with Hearty II loses 3.6 health, lost " + (before - pig.getHealth()));
        context.complete();
    }

    @GameTest
    public void noBrewGivesFullResistance(TestContext context) {
        var brews = context.getWorld().getRegistryManager().getOrThrow(DynamicRegistriesME.BREW);
        brews.streamEntries().forEach(entry -> context.assertFalse(entry.value().effects().stream()
                .anyMatch(e -> e.getEffectType() == net.minecraft.entity.effect.StatusEffects.RESISTANCE),
            entry.registryKey().getValue() + " gives Hearty, not Resistance, which only the great rings give"));
        for (String id : new String[]{"mulled_wine", "simbelmyne_tea", "dwarven_cheese", "orc_draught", "deep_root_ent_draught"}) {
            Brew brew = brews.get(MiddleEarth.id(id));
            context.assertTrue(brew != null && brew.effects().stream().anyMatch(e -> e.getEffectType() == Drinks.HEARTY), id + " gives Hearty");
        }
        context.complete();
    }

    @GameTest
    public void rowanBerriesClearDreadAndJuniperOnlySeasons(TestContext context) {
        Item rowan = me("rowan_berries");
        Item juniper = me("juniper_berries");
        context.assertTrue(Herb.of(rowan) == Herb.ROWAN_BERRIES && Herb.ROWAN_BERRIES.cure() == DeepCreatures.DREAD, "rowan seasoning clears Dread");
        context.assertTrue(Herb.of(juniper) == Herb.JUNIPER_BERRIES && Herb.JUNIPER_BERRIES.cure() == null, "juniper seasons without a cure");
        RemedyHerbs.Role role = RemedyHerbs.of(rowan);
        context.assertTrue(role != null && role.clears().contains(DeepCreatures.DREAD), "rowan in the mortar clears Dread");
        context.assertTrue(rowan.getDefaultStack().isIn(HerbItems.HERBS) && juniper.getDefaultStack().isIn(HerbItems.HERBS), "both berries are herbs");
        context.assertFalse(HerbItems.DRIED.containsKey(Herb.ROWAN_BERRIES) || HerbItems.DRIED.containsKey(Herb.JUNIPER_BERRIES), "the berries have no dried form");
        context.assertTrue(Drying.of(rowan) == null && Drying.of(juniper) == null, "the berries don't hang on the drying rack");
        context.assertTrue(Registries.ITEM.containsId(MiddleEarth.id("dried_thyme")), "the other herbs keep their dried form");
        context.complete();
    }

    @GameTest
    public void berryBrewsJellyAndDishLoad(TestContext context) {
        var brews = context.getWorld().getRegistryManager().getOrThrow(DynamicRegistriesME.BREW);
        for (String id : new String[]{"rowan_wine", "juniper_mead", "myrtle_wine"})
            context.assertTrue(brews.containsId(MiddleEarth.id(id)), id + " brew loads");
        Brew mead = brews.get(MiddleEarth.id("juniper_mead"));
        context.assertTrue(mead != null && mead.aging() == 4F && mead.effects().stream().anyMatch(e -> e.getEffectType() == Drinks.HEARTY && e.getDuration() == 600),
            "juniper mead gives Hearty for 30 s, stretched to 2 min by ageing");

        TagKey<Item> jams = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("jams"));
        context.assertTrue(me("rowan_jelly").getDefaultStack().isIn(jams), "rowan jelly is a jam, so it makes Bread and Jam");
        context.assertTrue(me("myrtle_berries").getDefaultStack().isIn(TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("cooking_pot_ingredients"))),
            "myrtle berries go in the crockpot");

        var recipes = context.getWorld().getRecipeManager();
        for (String id : new String[]{"rowan_wine_base_from_crockpot", "juniper_mead_from_crockpot", "myrtle_wine_from_crockpot",
                "rowan_jelly_from_crockpot", "venison_with_rowan_jelly"}) {
            Identifier key = MiddleEarth.id(id);
            context.assertTrue(recipes.values().stream().anyMatch(r -> r.id().getValue().equals(key)), id + " recipe loads");
        }
        context.assertTrue(me("venison_with_rowan_jelly").getComponents().contains(net.minecraft.component.DataComponentTypes.FOOD), "the venison dish is food");
        context.complete();
    }
}
