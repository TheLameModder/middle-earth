package net.sevenstars.middleearth.wheel.datagen;

import com.google.gson.JsonObject;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.SmithingItems;
import net.sevenstars.middleearth.features.smithing.item.TemperatureDataComponent;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.item.ToolItemsME;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.middleearth.registries.content.rings.RingMetalRegistry;
import net.sevenstars.middleearth.wheel.ActionWheel;
import net.sevenstars.middleearth.wheel.WheelCall;
import net.sevenstars.middleearth.wheel.WheelOption;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Datagen: the action wheels. Each names what it opens on (blocks, a block state property, an entity, or the item held),
 * its title and options; the option hooks (conditions, actions, sources) are the ids registered in ActionWheels.
 */
public final class ActionWheelContent {
    private static final String DEFAULT_TITLE = "wheel.middle-earth.select_option";
    private static final int HOT = 100;
    private static final int BENCH_PRIORITY = 1;

    private ActionWheelContent() {
    }

    public static void bootstrap(Registerable<ActionWheel> context) {
        smithing(context);
        cooking(context);
        refinery(context);
        fellowship(context);
    }

    private static void smithing(Registerable<ActionWheel> context) {
        List<Block> foundries = List.of(SmithingBlocks.FOUNDRY, SmithingBlocks.DWARVEN_FOUNDRY, SmithingBlocks.ELVEN_FOUNDRY,
            SmithingBlocks.ORCISH_FOUNDRY);
        wheel(context, "casting_bench", blocks(List.of(SmithingBlocks.CASTING_BENCH), "crucible.mould_title")
            .source(call("casting_bench_moulds")));
        wheel(context, "crucible", blocks(foundries, "crucible.title").source(call("crucible_recipes"))
            .options(option("empty", Items.BUCKET, "crucible.empty").condition(call("crucible_has_contents"))
                .action(call("crucible_empty"))));
        wheel(context, "crucible_bench", blocks(foundries, "crucible.mould_title").priority(BENCH_PRIORITY)
            .condition(call("foundry_section", "section", "bench")).source(call("crucible_moulds")));
        wheel(context, "crucible_vessel", blocks(List.of(SmithingBlocks.CRUCIBLE), "crucible_vessel.title")
            .held(List.of(SmithingItems.CRUCIBLE))
            .options(option("empty_unmelted", Items.BUCKET, "crucible_vessel.empty_unmelted")
                .condition(call("vessel_has_inputs")).action(call("vessel_empty_inputs"))));
        wheel(context, "shaping_anvil", blocks(List.of(SmithingBlocks.STONE_ANVIL, SmithingBlocks.TREATED_ANVIL,
            SmithingBlocks.DWARVEN_TREATED_ANVIL, SmithingBlocks.ELVEN_TREATED_ANVIL, SmithingBlocks.ORCISH_TREATED_ANVIL),
            "anvil.select_shape").source(call("anvil_shapes")));
    }

    private static void cooking(Registerable<ActionWheel> context) {
        wheel(context, "cooking_pot", blocks(List.of(CookingBlocks.CROCKPOT, SmithingBlocks.COAL_FORGE), "cooking_pot.title")
            .options(
                option("take_last", Items.BOWL, "cooking_pot.take_last").condition(call("pot_has_ingredients"))
                    .action(call("pot_take_last")),
                option("empty", Items.BUCKET, "cooking_pot.empty").condition(call("pot_not_empty")).action(call("pot_empty")),
                option("lift", CookingBlocks.CROCKPOT, "cooking_pot.lift").condition(call("pot_liftable")).action(call("pot_lift")),
                option("exit", Items.BARRIER, "cooking_pot.exit").action(call("pot_exit"))));
        wheel(context, "keg", blocks(List.of(BrewBlocks.KEG, BrewBlocks.BIG_KEG, BrewBlocks.BIG_KEG_PART), "keg.title")
            .options(
                option("empty", Items.BUCKET, "keg.empty").condition(call("keg_not_empty")).action(call("keg_empty")),
                option("exit", Items.BARRIER, "keg.exit").action(call("keg_exit"))));
    }

    private static void refinery(Registerable<ActionWheel> context) {
        Option ring = option("ring", hotRing(), "refinery.ring").condition(call("refinery_idle")).children(
            option("ingots", Items.GOLD_INGOT, "refinery.ingots").title("refinery.select_metal")
                .source(call("refinery_ring_metals")),
            option("catalysts", ResourceItemsME.CITRINE_SHARD, "refinery.catalysts").title("refinery.select_catalysts")
                .requires(call("knows_ring_lore", "page", MiddleEarth.id("of_purging_the_dross").toString()))
                .locked(ToolItemsME.LOST_LORE_PAGE, "refinery.locked_dross").condition(call("refinery_has_metal"))
                .source(call("refinery_catalysts")));
        wheel(context, "refinery_crucible", new Wheel(refineryParts(), DEFAULT_TITLE).properties(Map.of("part", "pot"))
            .options(ring,
                option("alloy", hot(ResourceItemsME.BRONZE_INGOT), "refinery.alloy").title("refinery.select_alloy")
                    .condition(call("refinery_idle")).source(call("refinery_alloys")),
                option("smelt", MiddleEarth.id("wheel/smelting"), "refinery.smelt").title("refinery.select_metal")
                    .condition(call("refinery_idle")).source(call("refinery_ores")),
                option("empty", Items.BUCKET, "refinery.empty").condition(call("refinery_has_contents"))
                    .action(call("refinery_empty"))));
    }

    private static void fellowship(Registerable<ActionWheel> context) {
        wheel(context, "fellowship_player", new Wheel(List.of(), key("fellowship.title")).entities(List.<EntityType<?>>of(EntityType.PLAYER))
            .condition(call("fellowship_any"))
            .options(
                option("invite", Items.WRITABLE_BOOK, "fellowship.invite").condition(call("fellowship_can_invite"))
                    .action(call("fellowship_invite")),
                option("remove", Items.BARRIER, "fellowship.remove").condition(call("fellowship_can_remove"))
                    .action(call("fellowship_remove"))));
    }

    static List<Block> refineryParts() {
        return List.of(DecorativeBlockRegistryME.MORGUL_REFINERY_PART, DecorativeBlockRegistryME.KHAZAD_REFINERY_PART,
            DecorativeBlockRegistryME.EDHEL_REFINERY_PART, DecorativeBlockRegistryME.EDAIN_REFINERY_PART);
    }

    // a heated piece for an icon
    private static ItemStack hot(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponentTypesME.TEMPERATURE_DATA, new TemperatureDataComponent(HOT));
        return stack;
    }

    private static ItemStack hotRing() {
        ItemStack stack = hot(ToolItemsME.RING);
        stack.set(DataComponentTypesME.RING_METAL, RingMetalRegistry.GOLD);
        return stack;
    }

    private static Wheel blocks(List<Block> blocks, String title) {
        return new Wheel(blocks, key(title));
    }

    private static Option option(String id, ItemConvertible icon, String label) {
        return new Option(id, Optional.of(List.of(new ItemStack(icon))), Optional.empty(), key(label));
    }

    private static Option option(String id, ItemStack icon, String label) {
        return new Option(id, Optional.of(List.of(icon)), Optional.empty(), key(label));
    }

    private static Option option(String id, Identifier sprite, String label) {
        return new Option(id, Optional.empty(), Optional.of(sprite), key(label));
    }

    private static String key(String path) {
        return "wheel." + MiddleEarth.MOD_ID + "." + path;
    }

    static WheelCall call(String hook) {
        return WheelCall.of(MiddleEarth.id(hook));
    }

    // a hook with one argument
    private static WheelCall call(String hook, String argument, String value) {
        JsonObject args = new JsonObject();
        args.addProperty(argument, value);
        return new WheelCall(MiddleEarth.id(hook), args);
    }

    private static void wheel(Registerable<ActionWheel> context, String id, Wheel wheel) {
        context.register(RegistryKey.of(DynamicRegistriesME.ACTION_WHEEL, MiddleEarth.id(id)), wheel.build());
    }

    private static final class Wheel {
        private final List<Block> blocks;
        private final String title;
        private Map<String, String> properties = Map.of();
        private List<EntityType<?>> entities = List.of();
        private List<Item> held = List.of();
        private int priority;
        private List<WheelOption> options = List.of();
        private Optional<WheelCall> source = Optional.empty();
        private Optional<WheelCall> condition = Optional.empty();

        Wheel(List<Block> blocks, String title) {
            this.blocks = blocks;
            this.title = title;
        }

        Wheel properties(Map<String, String> properties) {
            this.properties = properties;
            return this;
        }

        Wheel entities(List<EntityType<?>> entities) {
            this.entities = entities;
            return this;
        }

        Wheel held(List<Item> held) {
            this.held = held;
            return this;
        }

        Wheel priority(int priority) {
            this.priority = priority;
            return this;
        }

        Wheel options(Option... options) {
            this.options = List.of(options).stream().map(Option::build).toList();
            return this;
        }

        Wheel source(WheelCall source) {
            this.source = Optional.of(source);
            return this;
        }

        Wheel condition(WheelCall condition) {
            this.condition = Optional.of(condition);
            return this;
        }

        ActionWheel build() {
            return new ActionWheel(blocks, List.of(), properties, entities, held, priority, title, options, source, condition);
        }
    }

    private static final class Option {
        private final String id;
        private final Optional<List<ItemStack>> icon;
        private final Optional<Identifier> sprite;
        private final String label;
        private Optional<String> title = Optional.empty();
        private Optional<WheelCall> requires = Optional.empty();
        private Optional<WheelCall> condition = Optional.empty();
        private Optional<WheelCall> action = Optional.empty();
        private Optional<WheelCall> source = Optional.empty();
        private Optional<List<ItemStack>> lockedIcon = Optional.empty();
        private Optional<String> lockedLabel = Optional.empty();
        private List<WheelOption> children = List.of();

        Option(String id, Optional<List<ItemStack>> icon, Optional<Identifier> sprite, String label) {
            this.id = id;
            this.icon = icon;
            this.sprite = sprite;
            this.label = label;
        }

        Option title(String title) {
            this.title = Optional.of(key(title));
            return this;
        }

        Option requires(WheelCall requires) {
            this.requires = Optional.of(requires);
            return this;
        }

        Option condition(WheelCall condition) {
            this.condition = Optional.of(condition);
            return this;
        }

        Option action(WheelCall action) {
            this.action = Optional.of(action);
            return this;
        }

        Option source(WheelCall source) {
            this.source = Optional.of(source);
            return this;
        }

        // what a locked option shows in place of "???"
        Option locked(ItemConvertible icon, String label) {
            this.lockedIcon = Optional.of(List.of(new ItemStack(icon)));
            this.lockedLabel = Optional.of(key(label));
            return this;
        }

        Option children(Option... children) {
            this.children = List.of(children).stream().map(Option::build).toList();
            return this;
        }

        WheelOption build() {
            return new WheelOption(id, icon, sprite, Optional.of(label), title, requires, condition, action, source, lockedIcon,
                lockedLabel, children);
        }
    }
}
