package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.random.Random;
import net.sevenstars.middleearth.entity.appearance.AppearanceOptions;
import net.sevenstars.middleearth.entity.appearance.PlayerAppearance;
import net.sevenstars.middleearth.resources.datas.common.EntityCategories;
import net.sevenstars.middleearth.resources.datas.races.Race;
import net.sevenstars.middleearth.resources.datas.races.RaceLookup;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;

import java.util.UUID;

/**
 * A player's height range overlaps fully between the sexes: a woman may be as tall as the tallest men and a man as
 * short as the shortest women. The server check and the applied height agree, and anything past that is refused.
 */
public class AppearanceHeightTests {
    private static final float STEP = 0.01F;

    /** A race whose men reach taller and whose women reach shorter, so widening changes both ranges. */
    private static Race overlappingRace(ServerWorld world) {
        return RaceLookup.getAllRaces(world).stream().filter(race -> {
            float[] male = AppearanceOptions.heightRange(race, EntityCategories.MALE);
            float[] female = AppearanceOptions.heightRange(race, EntityCategories.FEMALE);
            return male != null && female != null && male[1] > female[1] && female[0] < male[0]
                && AppearanceOptions.of(world, race.getId()).hasCategory(EntityCategories.MALE)
                && AppearanceOptions.of(world, race.getId()).hasCategory(EntityCategories.FEMALE);
        }).findFirst().orElse(null);
    }

    private static void check(TestContext context, ServerWorld world, Race race, EntityCategories category, float height, boolean allowed) {
        AppearanceOptions options = AppearanceOptions.of(world, race.getId());
        PlayerAppearance look = options.randomise(race, category, true, Random.create(1)).withHeight(height);
        String who = category.name().toLowerCase() + " " + race.getId() + " at " + height;
        context.assertEquals(allowed, options.allows(look, race), who + " passes the server check");
        if (!allowed) {
            return;
        }
        UUID id = UUID.randomUUID();
        ServerPlayerEntity player = FakePlayer.get(world, new GameProfile(id, "look_" + id.toString().substring(0, 8)));
        PlayerDataService.setRace(player, world, race.getId());
        player.setAttached(PlayerAppearance.APPEARANCE, look);
        PlayerAppearance.applyHeight(player);
        context.assertTrue(Math.abs(player.getAttributeBaseValue(EntityAttributes.SCALE) - height) < 1.0E-4, who + " is applied as chosen");
    }

    @GameTest
    public void theSexesOverlapFully(TestContext context) {
        ServerWorld world = context.getWorld();
        Race race = overlappingRace(world);
        context.assertTrue(race != null, "no race has taller men and shorter women");
        float[] male = AppearanceOptions.heightRange(race, EntityCategories.MALE);
        float[] female = AppearanceOptions.heightRange(race, EntityCategories.FEMALE);

        check(context, world, race, EntityCategories.FEMALE, male[1], true);
        check(context, world, race, EntityCategories.MALE, female[0], true);
        check(context, world, race, EntityCategories.FEMALE, male[1] + STEP, false);
        check(context, world, race, EntityCategories.FEMALE, female[0] - STEP, false);
        check(context, world, race, EntityCategories.MALE, female[0] - STEP, false);
        check(context, world, race, EntityCategories.MALE, male[1] + STEP, false);
        context.complete();
    }

    @GameTest
    public void npcsAndRandomLooksKeepTheUsualRange(TestContext context) {
        ServerWorld world = context.getWorld();
        Race race = overlappingRace(world);
        context.assertTrue(race != null, "no race has taller men and shorter women");
        float[] female = AppearanceOptions.heightRange(race, EntityCategories.FEMALE);
        float[] widened = AppearanceOptions.playerHeightRange(race, EntityCategories.FEMALE);
        context.assertTrue(widened[1] > female[1], "the player range is wider than the NPC range");
        AppearanceOptions options = AppearanceOptions.of(world, race.getId());
        Random random = Random.create(7);
        for (int i = 0; i < 200; i++) {
            float height = options.randomise(race, EntityCategories.FEMALE, true, random).height();
            context.assertTrue(height >= female[0] - 1.0E-4F && height <= female[1] + 1.0E-4F, "a random look left the usual range: " + height);
        }
        context.complete();
    }
}
