package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.entity.EntityType;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.features.wildlife.MountRiderList;
import net.sevenstars.middleearth.features.wildlife.animals.ShirePonies;
import net.sevenstars.middleearth.features.wildlife.animals.Stoutsnouts;
import net.sevenstars.middleearth.resources.datas.common.RaceType;

import java.util.LinkedHashMap;
import java.util.Map;

/** Who may ride each race-bound mount: ponies carry Hobbits and Dwarves, Stoutsnouts carry Dwarves alone. */
public final class MountRiderEntries {
    private MountRiderEntries() {}

    public static Map<Identifier, MountRiderList> entries() {
        Map<Identifier, MountRiderList> riders = new LinkedHashMap<>();
        add(riders, Stoutsnouts.GREAT_STOUTSNOUT, MountRiderList.of(RaceType.DWARF));
        add(riders, ShirePonies.SHIRE_PONY, MountRiderList.of(RaceType.HOBBIT, RaceType.DWARF));
        add(riders, Stoutsnouts.STOUTSNOUT_BOAR, MountRiderList.of(RaceType.DWARF));
        return riders;
    }

    // Each file is named after its mount's entity id
    private static void add(Map<Identifier, MountRiderList> riders, EntityType<?> mount, MountRiderList list) {
        riders.put(Registries.ENTITY_TYPE.getId(mount), list);
    }
}
