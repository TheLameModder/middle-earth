package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.npcs.routine.HuntYields;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What a settlement hunter brings home from each animal, one file per animal named after it. */
public final class HuntYieldEntries {
    private static final String WILD_THINGS = "wild-things";

    private HuntYieldEntries() {}

    public static Map<Identifier, HuntYields.Entry> entries() {
        Map<Identifier, HuntYields.Entry> entries = new LinkedHashMap<>();
        add(entries, Registries.ENTITY_TYPE.getId(EntityType.CHICKEN), goods(Items.CHICKEN, 1), goods(Items.FEATHER, 2));
        add(entries, Registries.ENTITY_TYPE.getId(EntityType.COW), goods(Items.BEEF, 3), goods(Items.LEATHER, 2), goods(Items.BONE, 1));
        add(entries, wild("deer"), goods(wild("raw_venison"), 2), goods(Items.LEATHER, 2), goods(Items.BONE, 1));
        add(entries, wild("duck"), goods(wild("raw_duck"), 1), goods(wild("duck_feather"), 1));
        add(entries, wild("goose"), goods(wild("raw_goose"), 1), goods(Items.FEATHER, 1));
        add(entries, wild("pheasant"), goods(wild("raw_poultry"), 1), goods(Items.FEATHER, 2));
        add(entries, Registries.ENTITY_TYPE.getId(EntityType.PIG), goods(Items.PORKCHOP, 3));
        add(entries, Registries.ENTITY_TYPE.getId(EntityType.RABBIT), goods(Items.RABBIT, 1), goods(Items.RABBIT_HIDE, 1));
        add(entries, Registries.ENTITY_TYPE.getId(EntityType.SHEEP), goods(Items.MUTTON, 2), goods(Items.BONE, 1));
        return entries;
    }

    private static void add(Map<Identifier, HuntYields.Entry> entries, Identifier entity, HuntYields.Yield... yields) {
        entries.put(MiddleEarth.id(entity.getPath()), new HuntYields.Entry(entity, List.of(yields)));
    }

    private static HuntYields.Yield goods(Item item, int count) {
        return goods(Registries.ITEM.getId(item), count);
    }

    private static HuntYields.Yield goods(Identifier item, int count) {
        return new HuntYields.Yield(item, count);
    }

    private static Identifier wild(String path) {
        return Identifier.of(WILD_THINGS, path);
    }
}
