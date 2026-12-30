package net.sevenstars.middleearth.recipe.lapidary.datagen;

import net.minecraft.advancement.Advancement;
import net.minecraft.advancement.AdvancementCriterion;
import net.minecraft.advancement.AdvancementDisplay;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.AdvancementFrame;
import net.minecraft.advancement.criterion.Criteria;
import net.minecraft.advancement.criterion.ImpossibleCriterion;
import net.minecraft.advancement.criterion.InventoryChangedCriterion;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.predicate.item.ItemPredicate;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.DecorativeItemsME;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.item.items.gems.GemCut;
import net.sevenstars.middleearth.recipe.lapidary.GemKnowledge;
import net.sevenstars.middleearth.recipe.lapidary.LapidaryKnowledge;
import net.sevenstars.middleearth.recipe.lapidary.LapidaryTools;
import net.sevenstars.middleearth.recipe.lapidary.StudyGrade;
import net.sevenstars.middleearth.registries.content.gems.GemTypeRegistry;
import net.sevenstars.middleearth.resources.datas.gems.GemType;

import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static net.sevenstars.middleearth.datageneration.providers.advancements.AdvancementDisplays.root;
import static net.sevenstars.middleearth.datageneration.providers.advancements.AdvancementDisplays.secret;
import static net.sevenstars.middleearth.datageneration.providers.advancements.AdvancementDisplays.secretAnnounced;

/**
 * Datagen: the Lapidary tab. Its root is earned by holding any raw gem. Each gem type then has one entry per study
 * grade, each the parent of the next, granted by the lapidary table as the player's notes on that gem improve; the
 * two tool entries are granted when the player learns to make masterwork and relic tools.
 */
public final class LapidaryAdvancements {
    private static final String KEY = "advancement." + MiddleEarth.MOD_ID + ".lapidary.";
    private static final Identifier ROOT = MiddleEarth.id("lapidary/root");
    private static final Identifier BACKGROUND = Identifier.ofVanilla("block/deepslate_tiles");
    // the stones of the Three: mastering one tells the story of its ring rather than a plain note
    private static final Set<RegistryKey<GemType>> STONES_OF_THE_THREE = Set.of(GemTypeRegistry.ADAMANT,
        GemTypeRegistry.RUBY, GemTypeRegistry.SAPPHIRE);

    // how each grade shows: the cut its icon wears (none: the raw gem), the gem note it reveals, and its frame
    private enum Stage {
        ROUGH_NOTES(StudyGrade.ROUGH_NOTES, Optional.empty(), "host", AdvancementFrame.TASK),
        CAREFUL(StudyGrade.CAREFUL, Optional.of(GemCut.HEXAGON), "depth", AdvancementFrame.TASK),
        THOROUGH(StudyGrade.THOROUGH, Optional.of(GemCut.EMERALD), "region", AdvancementFrame.GOAL),
        MASTERFUL(StudyGrade.MASTERFUL, Optional.of(GemCut.HEXAGON), "lore", AdvancementFrame.CHALLENGE);

        final StudyGrade grade;
        final Optional<GemCut> cut;
        final String note;
        final AdvancementFrame frame;

        Stage(StudyGrade grade, Optional<GemCut> cut, String note, AdvancementFrame frame) {
            this.grade = grade;
            this.cut = cut;
            this.note = note;
            this.frame = frame;
        }
    }

    private LapidaryAdvancements() {
    }

    public static void generate(RegistryWrapper.WrapperLookup registries, Consumer<AdvancementEntry> exporter) {
        AdvancementEntry root = rootEntry(registries, exporter);
        for (RegistryKey<GemType> gem : GemTypeRegistry.ALL) {
            AdvancementEntry parent = root;
            for (Stage stage : Stage.values()) {
                parent = grade(exporter, parent, gem, stage);
            }
        }
        for (LapidaryTools tools : LapidaryTools.values()) {
            tools(exporter, root, tools);
        }
    }

    private static AdvancementEntry rootEntry(RegistryWrapper.WrapperLookup registries,
                                              Consumer<AdvancementEntry> exporter) {
        Item[] rawGems = GemTypeRegistry.ALL.stream().map(ResourceItemsME.RAW_GEMS::get).toArray(Item[]::new);
        ItemPredicate.Builder anyRawGem = ItemPredicate.Builder.create().items(registries.getOrThrow(RegistryKeys.ITEM),
            rawGems);
        return export(exporter, ROOT, Advancement.Builder.createUntelemetered()
            .display(root(new ItemStack(DecorativeItemsME.LAPIDARY_TABLE), Text.translatable(KEY + "root.title"),
                Text.translatable(KEY + "root.description"), BACKGROUND))
            .criterion("has_raw_gem", InventoryChangedCriterion.Conditions.items(anyRawGem)));
    }

    private static AdvancementEntry grade(Consumer<AdvancementEntry> exporter, AdvancementEntry parent,
                                          RegistryKey<GemType> gem, Stage stage) {
        Text gemName = Text.translatable(gem.getValue().toTranslationKey("gem_type"));
        Text title = Text.translatable(KEY + "grade_title", gemName,
            Text.translatable(KEY + "grade." + stage.grade.asString()));
        Text description = stage == Stage.MASTERFUL && !STONES_OF_THE_THREE.contains(gem)
            ? Text.translatable(KEY + "mastered", gemName)
            : Text.translatable(gem.getValue().toTranslationKey("gem_info") + "." + stage.note);
        AdvancementDisplay display = secret(icon(gem, stage), title, description, stage.frame);
        return export(exporter, GemKnowledge.advancementId(gem, stage.grade), Advancement.Builder.createUntelemetered()
            .parent(parent).display(display).criterion("studied", impossible()));
    }

    // the raw gem for the first grade, then the gem cut and set in its type
    private static ItemStack icon(RegistryKey<GemType> gem, Stage stage) {
        if (stage.cut.isEmpty()) {
            return new ItemStack(ResourceItemsME.RAW_GEMS.get(gem));
        }
        ItemStack cut = new ItemStack(ResourceItemsME.CUT_GEMS.get(stage.cut.get()));
        cut.set(DataComponentTypesME.GEM_TYPE, gem);
        return cut;
    }

    private static void tools(Consumer<AdvancementEntry> exporter, AdvancementEntry root, LapidaryTools tools) {
        Item scroll = tools == LapidaryTools.MASTERWORK
            ? ResourceItemsME.MASTERWORK_LAPIDARY_SCROLL : ResourceItemsME.RELIC_LAPIDARY_SCROLL;
        AdvancementFrame frame = tools == LapidaryTools.MASTERWORK ? AdvancementFrame.GOAL : AdvancementFrame.CHALLENGE;
        String key = KEY + "tools." + tools.id();
        export(exporter, LapidaryKnowledge.advancementId(tools), Advancement.Builder.createUntelemetered().parent(root)
            .display(secretAnnounced(new ItemStack(scroll), Text.translatable(key),
                Text.translatable(key + ".description"), frame))
            .criterion("learned", impossible()));
    }

    // granted from code, never by a trigger
    private static AdvancementCriterion<ImpossibleCriterion.Conditions> impossible() {
        return Criteria.IMPOSSIBLE.create(new ImpossibleCriterion.Conditions());
    }

    private static AdvancementEntry export(Consumer<AdvancementEntry> exporter, Identifier id,
                                           Advancement.Builder builder) {
        AdvancementEntry entry = builder.build(id);
        exporter.accept(entry);
        return entry;
    }
}
