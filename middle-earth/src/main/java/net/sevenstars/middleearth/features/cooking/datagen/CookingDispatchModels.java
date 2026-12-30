package net.sevenstars.middleearth.features.cooking.datagen;

import net.minecraft.client.data.ItemModelOutput;
import net.minecraft.client.data.ItemModels;
import net.minecraft.client.render.item.model.ItemModel;
import net.minecraft.client.render.item.property.bool.CustomModelDataFlagProperty;
import net.minecraft.client.render.item.property.select.CustomModelDataStringProperty;
import net.minecraft.client.render.item.model.SelectItemModel;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.cheese.Cheese;
import net.sevenstars.middleearth.features.cooking.herb.HerbItems;
import net.sevenstars.middleearth.features.curing.Salting;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;
import net.sevenstars.middleearth.features.wildlife.EastFish;
import net.sevenstars.middleearth.item.DataComponentTypesME;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.DYED;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.UNTINTED;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.basic;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.dataColour;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.slotOrWorld;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.tinted;
import static net.sevenstars.middleearth.datageneration.providers.models.DispatchModels.withComponent;
import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;

/**
 * Datagen: the cooking items whose look depends on what they hold or how far along they are: salted meat and fish,
 * filled drinking vessels, dyed cheeses and brew bases, and the hung and spit-roast displays.
 */
public final class CookingDispatchModels {
    // custom model data the vessels and displays read: index 0 picks the look, index 1 the stage or a second flag
    private static final int LOOK = 0;
    private static final int STAGE = 1;
    // the roast tint's fallback is white, so an unset roast shows its texture as drawn
    private static final int WHITE = 0xFFFFFF;
    // the cures that can also be smoked hang at a fifth stage once smoke-cured
    private static final int CURING_STAGES = 4;
    private static final int SMOKED_STAGES = 5;
    private static final List<String> ROAST_STAGES = List.of("1", "2", "3", "raw", "seared");

    private CookingDispatchModels() {
    }

    public static void generate(ItemModelOutput output) {
        salted(output);
        vessels(output);
        dyed(output);
        output.accept(HerbItems.HUNG_HERB_DISPLAY, hungDisplay());
        output.accept(CookingItems.SPIT_ROAST_DISPLAY, spitRoastDisplay());
    }

    // Salted meat and fish: the salted look while the salt is on

    private static void salted(ItemModelOutput output) {
        for (Item raw : List.of(DeepCreatures.BLIND_CAVE_FISH_ITEM, EastFish.CARP, EastFish.PERCH, EastFish.PIKE,
            BerryItems.RAW_BACON, CookingItems.RAW_CRAB, CookingItems.RAW_CRAB_CLAW, CookingItems.RAW_POULTRY_LEG,
            CookingItems.RAW_POULTRY_NIBBLES, EastFish.STURGEON, Items.BEEF, Items.COD, Items.MUTTON, Items.PORKCHOP,
            Items.RABBIT, Items.SALMON)) {
            Identifier id = Registries.ITEM.getId(raw);
            output.accept(raw, withComponent(Salting.SALTED, basic(item("salted/" + id.getPath())),
                basic(id.withPrefixedPath("item/"))));
        }
    }

    // Drinking vessels: empty, filled with a dyed brew, sparkling, or (tankards) frothing with a coloured head

    private static void vessels(ItemModelOutput output) {
        for (Item cup : List.of(BrewItems.CERAMIC_CUP, BrewItems.COPPER_CUP, BrewItems.DECANTER, BrewItems.GOLD_CUP,
            BrewItems.SILVER_CUP, BrewItems.WINE_GLASS, BrewItems.WOODEN_CUP)) {
            String name = Registries.ITEM.getId(cup).getPath();
            output.accept(cup, withComponent(DataComponentTypesME.BREW, filled(name), empty(name)));
        }
        for (Item tankard : List.of(BrewItems.IRON_TANKARD, BrewItems.ROPE_TANKARD, BrewItems.WOODEN_TANKARD)) {
            String name = Registries.ITEM.getId(tankard).getPath();
            ItemModel.Unbaked frothy = slotOrWorld(
                tinted(item("vessel/icon/" + name + "_frothy"), UNTINTED, dataColour(LOOK, -1)),
                tinted(item("vessel/" + name + "_frothy"), dataColour(LOOK, -1)));
            output.accept(tankard, withComponent(DataComponentTypesME.BREW,
                ItemModels.condition(new CustomModelDataFlagProperty(LOOK), frothy, filled(name)), empty(name)));
        }
        for (Item bottle : List.of(BrewItems.WIDE_BOTTLE, BrewItems.WINE_BOTTLE)) {
            String name = Registries.ITEM.getId(bottle).getPath();
            ItemModel.Unbaked icon = basic(item("vessel/icon/" + name));
            output.accept(bottle, withComponent(DataComponentTypesME.BREW,
                slotOrWorld(icon, tinted(item("vessel/" + name + "_filled"), DYED)),
                slotOrWorld(icon, basic(item("vessel/" + name)))));
        }
    }

    // a vessel holding a brew: its slot icon sparkles when the brew does
    private static ItemModel.Unbaked filled(String name) {
        ItemModel.Unbaked icon = ItemModels.condition(new CustomModelDataFlagProperty(STAGE),
            tinted(item("vessel/icon/" + name + "_sparkling"), UNTINTED, DYED, UNTINTED),
            tinted(item("vessel/icon/" + name + "_filled"), UNTINTED, DYED));
        return slotOrWorld(icon, tinted(item("vessel/" + name + "_filled"), DYED));
    }

    private static ItemModel.Unbaked empty(String name) {
        return slotOrWorld(basic(item("vessel/icon/" + name)), basic(item("vessel/" + name)));
    }

    // Dyed cheeses and brew bases

    private static void dyed(ItemModelOutput output) {
        output.accept(Cheese.CURD, tinted(item("cheese_curd"), DYED, UNTINTED));
        output.accept(Cheese.WEDGE, tinted(item("cheese_wedge"), dataColour(LOOK, -1), DYED));
        output.accept(BrewItems.BASE_BOTTLE, tinted(item("brew_base_bottle"), DYED));
        output.accept(BrewItems.BASE_BUCKET, tinted(item("brew_base_bucket"), UNTINTED, DYED));
    }

    // The hung display: what hangs on the rack (look), then how far it has dried (stage)

    private static ItemModel.Unbaked hungDisplay() {
        List<SelectItemModel.SwitchCase<String>> looks = new ArrayList<>();
        for (String look : List.of("thyme", "sage", "marjoram", "parsley", "bay_leaf")) {
            hung(looks, look, CURING_STAGES);
        }
        hung(looks, "barley", SMOKED_STAGES);
        hung(looks, "kelp", CURING_STAGES);
        hung(looks, "tea", SMOKED_STAGES);
        for (String look : List.of("coffee", "yarrow", "comfrey", "feverfew", "chamomile", "mint", "meat")) {
            hung(looks, look, CURING_STAGES);
        }
        for (String look : List.of("cod", "salmon", "cave_fish", "pike", "perch", "carp", "sturgeon", "pork")) {
            hung(looks, look, SMOKED_STAGES);
        }
        for (String look : List.of("poultry_leg", "nibbles", "crab_claw")) {
            hung(looks, look, CURING_STAGES);
        }
        return ItemModels.select(new CustomModelDataStringProperty(LOOK), hungStage("thyme", 0), looks);
    }

    private static void hung(List<SelectItemModel.SwitchCase<String>> looks, String look, int stages) {
        looks.add(ItemModels.switchCase(look, ItemModels.select(new CustomModelDataStringProperty(STAGE),
            hungStage(look, 0), IntStream.range(0, stages)
                .mapToObj(stage -> ItemModels.switchCase(String.valueOf(stage), hungStage(look, stage))).toList())));
    }

    private static ItemModel.Unbaked hungStage(String look, int stage) {
        return basic(item("hung_herb/" + look + "_" + stage));
    }

    // The spit-roast display: which roast (look), then how done it is (stage), tinted by the roast's colour

    private static ItemModel.Unbaked spitRoastDisplay() {
        List<SelectItemModel.SwitchCase<String>> looks = new ArrayList<>();
        for (String look : List.of("pig", "chicken", "pheasant", "swan", "beef_haunch", "venison_haunch",
            "horse_haunch", "mutton_leg")) {
            looks.add(ItemModels.switchCase(look, ItemModels.select(new CustomModelDataStringProperty(STAGE),
                roast(look, "0"), ROAST_STAGES.stream()
                    .map(stage -> ItemModels.switchCase(stage, roast(look, stage))).toList())));
        }
        return ItemModels.select(new CustomModelDataStringProperty(LOOK), roast("pig", "0"), looks);
    }

    private static ItemModel.Unbaked roast(String look, String stage) {
        return tinted(item("roast/" + look + "_" + stage), dataColour(LOOK, WHITE));
    }
}
