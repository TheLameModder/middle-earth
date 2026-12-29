package net.sevenstars.middleearth.features.drinks;

import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.feature.Feature;
import net.sevenstars.middleearth.config.GameplayConfigME;
import net.sevenstars.middleearth.datageneration.content.TranslationEntries;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;

import java.util.Map;
import java.util.Optional;

/**
 * The drinks themselves live in brew data; this adds what data can't: the Warmed effect elderberry syrup gives, Hearty
 * (a small cut to damage taken, from juniper mead), and the house brews NPCs pour under their own names.
 */
public class Drinks implements Feature {
    public static final RegistryKey<Registry<NamedBrew>> NAMED_BREW = RegistryKey.ofRegistry(MiddleEarth.id("named_brew"));
    public static final RegistryEntry<StatusEffect> WARMED = Registry.registerReference(Registries.STATUS_EFFECT, MiddleEarth.id("warmed"), new WarmedEffect());
    public static final RegistryEntry<StatusEffect> HEARTY = Registry.registerReference(Registries.STATUS_EFFECT, MiddleEarth.id("hearty"), new HeartyEffect());

    private static final Map<String, String> NAMES = Map.ofEntries(
        Map.entry("effect.middle-earth.warmed", "Warmed"),
        Map.entry("effect.middle-earth.hearty", "Hearty"),
        Map.entry("brew.middle-earth.rowan_wine", "Rowan Wine"),
        Map.entry("brew.middle-earth.rowan_wine.base", "Rowan Must"),
        Map.entry("brew.middle-earth.juniper_mead", "Juniper Mead"),
        Map.entry("brew.middle-earth.juniper_mead.base", "Juniper Mead Must"),
        Map.entry("brew.middle-earth.myrtle_wine", "Myrtle Wine"),
        Map.entry("brew.middle-earth.myrtle_wine.base", "Myrtle Wine"),
        Map.entry("brew.middle-earth.porter", "Porter"),
        Map.entry("brew.middle-earth.porter.base", "Porter Wort"),
        Map.entry("brew.middle-earth.millet_beer", "Millet Beer"),
        Map.entry("brew.middle-earth.millet_beer.base", "Millet Mash"),
        Map.entry("brew.middle-earth.date_wine", "Date Wine"),
        Map.entry("brew.middle-earth.date_wine.base", "Date Must"),
        Map.entry("brew.middle-earth.cardamom_coffee", "Cardamom Coffee"),
        Map.entry("brew.middle-earth.cardamom_coffee.base", "Cardamom Coffee"),
        Map.entry("brew.middle-earth.elderflower_cordial", "Elderflower Cordial"),
        Map.entry("brew.middle-earth.elderflower_cordial.base", "Elderflower Cordial"),
        Map.entry("brew.middle-earth.elderberry_syrup", "Elderberry Syrup"),
        Map.entry("brew.middle-earth.elderberry_syrup.base", "Elderberry Syrup"),
        Map.entry("brew.middle-earth.chamomile_tea", "Chamomile Tea"),
        Map.entry("brew.middle-earth.chamomile_tea.base", "Chamomile Tea"),
        Map.entry("brew.middle-earth.mint_tea", "Mint Tea"),
        Map.entry("brew.middle-earth.mint_tea.base", "Mint Tea"),
        Map.entry("brew.middle-earth.nettle_tea", "Nettle Tea"),
        Map.entry("brew.middle-earth.nettle_tea.base", "Nettle Tea"),
        Map.entry("brew.middle-earth.malt_whisky", "Malt Whisky"),
        Map.entry("brew.middle-earth.malt_whisky.base", "Malt Wash"),
        Map.entry("brew.middle-earth.cane_rum", "Cane Rum"),
        Map.entry("brew.middle-earth.cane_rum.base", "Cane Wash"),
        Map.entry("brew.middle-earth.grape_brandy", "Grape Brandy"),
        Map.entry("brew.middle-earth.grape_brandy.base", "Grape Brandy Wash"),
        Map.entry("brew.middle-earth.apple_brandy", "Apple Brandy"),
        Map.entry("brew.middle-earth.apple_brandy.base", "Apple Brandy Wash"),
        Map.entry("brew.middle-earth.pear_brandy", "Pear Brandy"),
        Map.entry("brew.middle-earth.pear_brandy.base", "Pear Brandy Wash"),
        Map.entry("brew.middle-earth.plum_brandy", "Plum Brandy"),
        Map.entry("brew.middle-earth.plum_brandy.base", "Plum Brandy Wash"),
        Map.entry("brew.middle-earth.cherry_brandy", "Cherry Brandy"),
        Map.entry("brew.middle-earth.cherry_brandy.base", "Cherry Brandy Wash"),
        Map.entry("brew.middle-earth.potato_spirit", "Potato Spirit"),
        Map.entry("brew.middle-earth.potato_spirit.base", "Potato Wash"),
        Map.entry("brew.middle-earth.millet_spirit", "Millet Spirit"),
        Map.entry("brew.middle-earth.millet_spirit.base", "Millet Wash"),
        Map.entry("brew.middle-earth.caraway_spirit", "Caraway Spirit"),
        Map.entry("brew.middle-earth.caraway_spirit.base", "Caraway Wash"),
        Map.entry("brew.middle-earth.date_spirit", "Date Spirit"),
        Map.entry("brew.middle-earth.date_spirit.base", "Date Spirit Wash"),
        Map.entry("rei.middle-earth.category.named_brews", "House Brews"),
        Map.entry("rei.middle-earth.named_brew", "\"%s\", poured by %s"));

    @Override
    public void register() {
        // server only: makers are stamped on the server and REI gets its pages from there
        DynamicRegistries.register(NAMED_BREW, NamedBrew.CODEC);
        NAMES.forEach(TranslationEntries.manualEntries::put);
    }

    /** What an NPC pours: the house brew of its people or place if there is one, else the plain brew. */
    public static BrewContents pour(ServerWorld world, Identifier brew, Identifier job, Identifier faction, BlockPos pos, String maker) {
        Identifier biome = world.getBiome(pos).getKey().map(RegistryKey::getValue).orElse(null);
        String factionPath = faction == null ? "" : faction.getPath();
        return world.getRegistryManager().getOptional(NAMED_BREW).flatMap(registry -> registry.stream()
                .filter(named -> named.matches(brew, job, factionPath, biome)).findFirst())
            .map(named -> new BrewContents(brew, age(named.grades()), Optional.of(named.name()), Optional.of(maker),
                Optional.ofNullable(biome).map(b -> "biome." + b.getNamespace() + "." + b.getPath())))
            .orElse(BrewContents.base(brew));
    }

    /** Days of aging that make a brew fine (one grade) or aged (two). */
    public static int age(int grades) {
        return grades >= 2 ? GameplayConfigME.BREW_AGED_DAYS : grades == 1 ? GameplayConfigME.BREW_FINE_DAYS : 0;
    }
}
