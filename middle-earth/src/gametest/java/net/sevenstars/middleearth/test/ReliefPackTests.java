package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.chunkgen.map.ReliefPack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The relief pack as shipped: files.txt names every file in the pack folder and nothing that isn't there, and every
 * crop of a hand-sculpted place decodes and passes its check.
 */
public class ReliefPackTests {
    private static final String DIR = "assets/middle-earth/relief";
    private static final Set<String> UNLISTED = Set.of("files.txt", "NOTICE.txt");

    @GameTest
    public void packListsEveryFile(TestContext ctx) throws Exception {
        Path dir = FabricLoader.getInstance().getModContainer(MiddleEarth.MOD_ID).orElseThrow().findPath(DIR).orElseThrow();
        TreeSet<String> present = new TreeSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).filter(n -> !UNLISTED.contains(n)).forEach(present::add);
        }
        List<String> listed = ReliefPack.listedFiles();
        StringBuilder failures = new StringBuilder();
        for (String name : present) if (!listed.contains(name)) failures.append(name).append(" isn't in files.txt; ");
        for (String name : listed) if (!present.contains(name)) failures.append(name).append(" is listed but missing; ");
        for (String name : listed) {
            if (!name.startsWith("crop_") || !present.contains(name)) continue;
            try {
                ReliefPack.checkGrid(name);
            } catch (Exception e) {
                failures.append(name).append(" doesn't read: ").append(e.getMessage()).append("; ");
            }
        }
        ctx.assertTrue(failures.isEmpty(), failures.toString());
        ctx.complete();
    }
}
