package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Every Middle-earth structure template names only blocks that exist. A template whose palette names a removed id
 * would place air there; this reads each template's raw palette, before the game swaps unknown names for air.
 */
public class TemplatePaletteTests {
    private static final String STRUCTURES = "structure";

    @GameTest(maxTicks = 400)
    public void everyTemplateNamesRegisteredBlocks(TestContext context) {
        Map<Identifier, Resource> templates = context.getWorld().getServer().getResourceManager()
                .findResources(STRUCTURES, id -> id.getNamespace().equals(MiddleEarth.MOD_ID) && id.getPath().endsWith(".nbt"));
        context.assertTrue(templates.size() > 100, "found " + templates.size() + " Middle-earth templates");
        List<String> problems = new ArrayList<>();
        templates.forEach((file, resource) -> {
            try (InputStream in = resource.getInputStream()) {
                Set<String> unknown = unknownNames(NbtIo.readCompressed(in, NbtSizeTracker.ofUnlimitedBytes()));
                if (!unknown.isEmpty()) problems.add(file.getPath() + ": " + unknown);
            } catch (IOException e) {
                problems.add(file.getPath() + ": unreadable (" + e.getMessage() + ")");
            }
        });
        context.assertTrue(problems.isEmpty(), "templates naming blocks that don't exist: " + problems);
        context.complete();
    }

    // palette names in the mod's namespace that are neither a block nor an old name kept for one
    private static Set<String> unknownNames(NbtCompound template) {
        Set<String> unknown = new TreeSet<>();
        List<NbtList> palettes = new ArrayList<>();
        template.getList("palette").ifPresent(palettes::add);
        template.getList("palettes").ifPresent(all -> {
            for (NbtElement palette : all) palettes.add((NbtList) palette);
        });
        for (NbtList palette : palettes) {
            for (NbtElement entry : palette) {
                String name = ((NbtCompound) entry).getString("Name", "");
                Identifier id = Identifier.tryParse(name);
                if (id == null || !id.getNamespace().equals(MiddleEarth.MOD_ID)) continue;
                if (!Registries.BLOCK.containsId(id) && Registries.BLOCK.get(id) == Blocks.AIR) unknown.add(name);
            }
        }
        return unknown;
    }
}
