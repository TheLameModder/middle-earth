package net.sevenstars.middleearth.item.items.rings.datagen;

import net.minecraft.advancement.Advancement;
import net.minecraft.advancement.AdvancementCriterion;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.AdvancementFrame;
import net.minecraft.advancement.criterion.Criteria;
import net.minecraft.advancement.criterion.ImpossibleCriterion;
import net.minecraft.advancement.criterion.InventoryChangedCriterion;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.predicate.component.ComponentMapPredicate;
import net.minecraft.predicate.component.ComponentsPredicate;
import net.minecraft.predicate.item.ItemPredicate;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.ToolItemsME;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.middleearth.registries.content.rings.RingLorePageRegistry;
import net.sevenstars.middleearth.registries.content.rings.RingLoreTomeRegistry;
import net.sevenstars.middleearth.resources.datas.rings.RingLorePage;
import net.sevenstars.middleearth.resources.datas.rings.RingLoreTome;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import static net.sevenstars.middleearth.datageneration.providers.advancements.AdvancementDisplays.root;
import static net.sevenstars.middleearth.datageneration.providers.advancements.AdvancementDisplays.secret;
import static net.sevenstars.middleearth.datageneration.providers.advancements.AdvancementDisplays.shown;

/**
 * Datagen: the Ring Lore tab. Its root is earned by holding any lore tome. Each tome has a "found" entry, earned
 * by holding that tome, one entry per page (granted from code as the page is learned, in the tome's page order),
 * and a "restored" entry that needs every page of the tome.
 */
public final class RingLoreAdvancements {
    private static final String KEY = "advancement." + MiddleEarth.MOD_ID + ".ring_lore.";
    private static final String TAB = "ring_lore/";
    private static final Identifier BACKGROUND = Identifier.ofVanilla("block/dark_oak_planks");

    private RingLoreAdvancements() {
    }

    public static void generate(RegistryWrapper.WrapperLookup registries, Consumer<AdvancementEntry> exporter) {
        RegistryEntryLookup<Item> items = registries.getOrThrow(RegistryKeys.ITEM);
        RegistryWrapper.Impl<RingLorePage> pages = registries.getOrThrow(DynamicRegistriesME.RING_LORE_PAGE);
        AdvancementEntry root = export(exporter, MiddleEarth.id(TAB + "root"), Advancement.Builder.createUntelemetered()
            .display(root(tome(RingLoreTomeRegistry.CRAFT_OF_THE_MIRDAIN), Text.translatable(KEY + "root.title"),
                Text.translatable(KEY + "root.description"), BACKGROUND))
            .criterion("found_grimoire", InventoryChangedCriterion.Conditions.items(
                ItemPredicate.Builder.create().items(items, ToolItemsME.RING_LORE_TOME))));
        for (RegistryKey<RingLoreTome> tome : RingLoreTomeRegistry.ALL) {
            tomeEntries(exporter, items, root, tome, pagesOf(pages, tome));
        }
    }

    private static void tomeEntries(Consumer<AdvancementEntry> exporter, RegistryEntryLookup<Item> items,
                                    AdvancementEntry root, RegistryKey<RingLoreTome> tome,
                                    List<RegistryKey<RingLorePage>> pages) {
        Text tomeName = Text.translatable(RingLoreTomeRegistry.translationKey(tome));
        ItemPredicate.Builder thisTome = ItemPredicate.Builder.create().items(items, ToolItemsME.RING_LORE_TOME)
            .components(ComponentsPredicate.Builder.create()
                .exact(ComponentMapPredicate.of(DataComponentTypesME.RING_LORE_TOME, tome)).build());
        AdvancementEntry found = export(exporter, id(tome, "found"), Advancement.Builder.createUntelemetered()
            .parent(root)
            .display(secret(tome(tome), tomeName, Text.translatable(KEY + "found.description"), AdvancementFrame.TASK))
            .criterion("found", InventoryChangedCriterion.Conditions.items(thisTome)));
        for (RegistryKey<RingLorePage> page : pages) {
            ItemStack icon = new ItemStack(ToolItemsME.LOST_LORE_PAGE);
            icon.set(DataComponentTypesME.LORE_PAGE, page);
            export(exporter, id(tome, page.getValue().getPath()), Advancement.Builder.createUntelemetered()
                .parent(found)
                .display(secret(icon, Text.translatable(page.getValue().toTranslationKey("ring_lore_page")),
                    Text.translatable(KEY + "page.description", tomeName), AdvancementFrame.TASK))
                .criterion("learned", impossible()));
        }
        ItemStack whole = tome(tome);
        whole.set(DataComponentTypesME.LORE_PAGES, pages);
        Advancement.Builder restored = Advancement.Builder.createUntelemetered().parent(found)
            .display(shown(whole, Text.translatable(KEY + "restored.title", tomeName),
                Text.translatable(KEY + "restored.description", tomeName), AdvancementFrame.GOAL));
        for (RegistryKey<RingLorePage> page : pages) {
            restored.criterion(page.getValue().getPath(), impossible());
        }
        export(exporter, id(tome, "restored"), restored);
    }

    // a tome's pages in the order the tome binds them
    private static List<RegistryKey<RingLorePage>> pagesOf(RegistryWrapper.Impl<RingLorePage> pages,
                                                         RegistryKey<RingLoreTome> tome) {
        return RingLorePageRegistry.ALL.stream()
            .filter(page -> pages.getOrThrow(page).value().tome().equals(tome))
            .sorted(Comparator.comparingInt(page -> pages.getOrThrow(page).value().order()))
            .toList();
    }

    private static ItemStack tome(RegistryKey<RingLoreTome> tome) {
        ItemStack stack = new ItemStack(ToolItemsME.RING_LORE_TOME);
        stack.set(DataComponentTypesME.RING_LORE_TOME, tome);
        return stack;
    }

    private static Identifier id(RegistryKey<RingLoreTome> tome, String node) {
        return MiddleEarth.id(TAB + tome.getValue().getPath() + "/" + node);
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
