package net.sevenstars.middleearth.datageneration.providers.tags;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagProvider;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.concurrent.CompletableFuture;

import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.BASIC_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.CARADHRAS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.CARADHRAS_BASE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.CARADHRAS_PEAKS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.CELEBDIL;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.CELEBDIL_BASE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.CELEBDIL_PEAKS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.DOLOMITE_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.DRIPSTONE_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.EREGION;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.EREGION_FOREST;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.EREGION_GLADE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.FANGORN;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.FANGORN_FOOTHILLS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.FANUIDHOL;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.FANUIDHOL_BASE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.FANUIDHOL_PEAKS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.FUNGUS_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.GLOWWORM_GROTTO;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.GNAWED_TUNNELS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.GORGOROTH;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.GORGOROTH_ASHEN_WOODS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.GORGOROTH_DELTA;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.HIMRING_CROWN;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.HIMRING_SLOPES;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.ICE_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.IZHERABAN_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.LIMESTONE_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.LUSH_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.MISTY_MOUNTAINS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.MISTY_MOUNTAINS_BASE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.MITHRIL_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.MOUNTAIN_CAVE;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.MOUNT_DOOM;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.NAMELESS_DEEPS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.OCEAN_COAST;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.RIVER;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.TAUR_NU_FUIN;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.TOL_FUIN_HIGHLANDS;
import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.TOL_MORWEN;

/** The has_structure biome tags of our named sites, the mines and the Misty caves: where each structure may start. */
public class StructureBiomeTagProvider extends FabricTagProvider<Biome> {
    public StructureBiomeTagProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registriesFuture) {
        super(output, RegistryKeys.BIOME, registriesFuture);
    }

    private static TagKey<Biome> site(String name) {
        return TagKey.of(RegistryKeys.BIOME, MiddleEarth.id("has_structure/" + name));
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup lookup) {
        builder(site("ent_house")).add(FANGORN);
        builder(site("wellinghall")).add(FANGORN, FANGORN_FOOTHILLS);
        builder(site("eregion_mirdain_ruin")).add(EREGION, EREGION_FOREST, EREGION_GLADE);
        builder(site("moria_west_gate")).add(EREGION, RIVER, MISTY_MOUNTAINS_BASE, MISTY_MOUNTAINS);
        builder(site("himring_fortress")).add(HIMRING_CROWN, HIMRING_SLOPES);
        builder(site("stone_of_the_hapless")).add(TOL_MORWEN);
        builder(site("sunken_gondolin_ruin")).add(OCEAN_COAST);
        builder(site("tarn_aeluin_shrine")).add(TOL_FUIN_HIGHLANDS);
        builder(site("tol_fuin_watch_tower")).add(TOL_FUIN_HIGHLANDS);
        builder(site("taur_nu_fuin_camp")).add(TAUR_NU_FUIN);
        builder(site("mordor_ruin_biomes")).add(MOUNT_DOOM, GORGOROTH, GORGOROTH_ASHEN_WOODS, GORGOROTH_DELTA);
        builder(site("misty_mine_peaks")).add(CARADHRAS_BASE, CARADHRAS, CARADHRAS_PEAKS, CELEBDIL_BASE, CELEBDIL, CELEBDIL_PEAKS,
                FANUIDHOL_BASE, FANUIDHOL, FANUIDHOL_PEAKS);
        builder(site("misty_caves_biomes")).add(IZHERABAN_CAVE, LIMESTONE_CAVE, DOLOMITE_CAVE, DRIPSTONE_CAVE, MOUNTAIN_CAVE, BASIC_CAVE,
                LUSH_CAVE, FUNGUS_CAVE, ICE_CAVE, MITHRIL_CAVE, NAMELESS_DEEPS, GNAWED_TUNNELS, GLOWWORM_GROTTO);
    }

    @Override
    public String getName() {
        return "Structure biome tags";
    }
}
