package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.brew.Brew;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;
import net.sevenstars.middleearth.features.cooking.brew.DrinkVesselItem;
import net.sevenstars.middleearth.features.drinks.Drinks;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;

/** Whiskies, rum, brandies and the clear spirits: crockpot wash, two-day keg ferment, strength 4, Warmed on two of them; clear spirits never age. */
public class SpiritBrewTests {
    private static final java.util.Set<String> CLEAR = java.util.Set.of("potato_spirit", "millet_spirit", "caraway_spirit");
    private static final String[] SPIRITS = {"malt_whisky", "cane_rum", "grape_brandy", "apple_brandy", "pear_brandy", "plum_brandy",
        "cherry_brandy", "potato_spirit", "millet_spirit", "caraway_spirit", "date_spirit"};

    @GameTest
    public void spiritsAreStrongAndOnlyTwoWarm(TestContext context) {
        var brews = context.getWorld().getRegistryManager().getOrThrow(DynamicRegistriesME.BREW);
        for (String id : SPIRITS) {
            Brew brew = brews.get(MiddleEarth.id(id));
            context.assertTrue(brew != null, id + " brew loads");
            context.assertTrue(brew.strength() == 4 && brew.ferment() == 48000, id + " is strength 4 and ferments two days");
            boolean warms = brew.effects().stream().anyMatch(e -> e.getEffectType() == Drinks.WARMED && e.getDuration() == 1200);
            boolean anyOther = brew.effects().stream().anyMatch(e -> e.getEffectType() != Drinks.WARMED);
            context.assertFalse(anyOther, id + " gives nothing but Warmed");
            context.assertTrue(warms == (id.equals("malt_whisky") || id.equals("caraway_spirit")), id + (warms ? " should not warm" : " should warm for 60 s"));
        }
        context.assertTrue(brews.get(MiddleEarth.id("malt_whisky")).aging() == 3F, "malt whisky's Warmed stretches to 3 min with age");
        context.complete();
    }

    @GameTest
    public void spiritRecipesAndHouseSpiritsLoad(TestContext context) {
        var recipes = context.getWorld().getRecipeManager();
        for (String id : new String[]{"malt_whisky_base_from_crockpot", "cane_rum_base_from_crockpot", "potato_spirit_base_from_crockpot",
                "millet_spirit_base_from_crockpot", "caraway_spirit_base_from_crockpot", "grape_brandy_base_from_red_wine",
                "apple_brandy_base_from_cider", "pear_brandy_base_from_perry", "plum_brandy_base_from_plum_cider",
                "cherry_brandy_base_from_cherry_cider", "date_spirit_base_from_date_wine"}) {
            Identifier key = MiddleEarth.id(id);
            context.assertTrue(recipes.values().stream().anyMatch(r -> r.id().getValue().equals(key)), id + " recipe loads");
        }
        TagKey<Item> ingredients = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("cooking_pot_ingredients"));
        context.assertTrue(Items.POTATO.getDefaultStack().isIn(ingredients) && Items.SUGAR_CANE.getDefaultStack().isIn(ingredients),
            "potatoes and sugar cane go in the crockpot");

        var brews = context.getWorld().getRegistryManager().getOrThrow(DynamicRegistriesME.BREW);
        var named = context.getWorld().getRegistryManager().getOrThrow(Drinks.NAMED_BREW);
        for (String id : new String[]{"ered_luin_malt", "ironfoot_whisky", "erebor_smoked_malt", "corsair_black_rum", "dorwinion_brandy",
                "lebennin_brandy", "southfarthing_apple_brandy", "bree_apple_brandy", "rhun_millet_spirit", "harad_date_spirit"}) {
            var house = named.get(MiddleEarth.id(id));
            context.assertTrue(house != null && brews.containsId(house.brew()), id + " loads and names a real spirit");
        }
        context.complete();
    }

    @GameTest
    public void clearSpiritsStayYoung(TestContext context) {
        var world = context.getWorld();
        var brews = world.getRegistryManager().getOrThrow(DynamicRegistriesME.BREW);
        for (String id : SPIRITS)
            context.assertTrue(brews.get(MiddleEarth.id(id)).ages() != CLEAR.contains(id), id + (CLEAR.contains(id) ? " is drunk young" : " ages"));
        BrewContents young = new BrewContents(MiddleEarth.id("caraway_spirit"), 0, java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty());
        BrewContents old = new BrewContents(MiddleEarth.id("caraway_spirit"), Drinks.age(2), java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty());
        Brew caraway = brews.get(MiddleEarth.id("caraway_spirit"));
        context.assertTrue(BrewContents.grade(old, caraway) == 0, "a kept caraway spirit has no grade");
        context.assertTrue(warmedTicks(world, old, caraway) == 1200 && warmedTicks(world, young, caraway) == 1200, "caraway's Warmed stays 60 s at any age");
        context.assertTrue(DrinkVesselItem.bottle(world, old).getName().getString().equals(DrinkVesselItem.bottle(world, young).getName().getString()),
            "a kept caraway spirit keeps its name");
        Brew malt = brews.get(MiddleEarth.id("malt_whisky"));
        BrewContents oldMalt = new BrewContents(MiddleEarth.id("malt_whisky"), Drinks.age(2), java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty());
        context.assertTrue(warmedTicks(world, oldMalt, malt) == 3600, "aged malt whisky still warms for 3 min");
        context.complete();
    }

    private static int warmedTicks(net.minecraft.server.world.ServerWorld world, BrewContents drink, Brew brew) {
        int grade = BrewContents.effectGrade(world, drink, brew);
        return brew.effects().stream().filter(e -> e.getEffectType() == Drinks.WARMED)
            .map(e -> BrewContents.aged(e, grade, brew)).mapToInt(StatusEffectInstance::getDuration).findFirst().orElse(-1);
    }
}
