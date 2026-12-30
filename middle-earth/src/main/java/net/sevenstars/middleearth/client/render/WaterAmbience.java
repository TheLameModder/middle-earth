package net.sevenstars.middleearth.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.sevenstars.middleearth.client.settings.MeOptions;
import net.sevenstars.middleearth.features.generation.biomes.surface.Coasts;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapRuntime;
import net.sevenstars.middleearth.features.water.RiverFlow;
import net.sevenstars.middleearth.features.water.client.WaterLook;
import net.sevenstars.middleearth.particles.ParticleTypeRegistryME;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Spray, mist and the roar of falls, and sea spray on rocks and cliffs, at the River flow lever's Full setting.
 * The falls found are also handed to the water shader, with the water look on at any River flow setting, for the
 * whitewater at their feet.
 * A few random columns near the player are looked at each tick; falls and spray spots found are remembered and given
 * particles under a hard budget, so the cost stays flat however much water is around. A fall's foot throws up mist and
 * spray (FallParticle), nearest falls first, under a per-tier cap on those started each tick and those alive at once,
 * one fall taking at most a quarter of a tick's share.
 */
@Environment(EnvType.CLIENT)
public final class WaterAmbience {
    private static final int REACH = 28;
    private static final int SAMPLES_PER_TICK = 24;
    private static final int MAX_FALLS = 12;
    private static final int MAX_SPRAY = 16;
    private static final int PARTICLES_PER_TICK = 24;
    private static final int FORGET_TICKS = 200;
    private static final int MAX_FALL = 64;
    private static final int CREST_TRIES = 48;
    private static final int CREST_PARTICLES = 6;
    // a fall's pool sits within a block of its lowest falling block: the foam is centred between the two cases
    private static final float FOOT_Y = 0.4f;
    // per tier (Custom low, Medium, High, Ultra): fall particles started a tick, and alive at once. Potato and Low
    // have none: their River flow stops at Flow, and fall particles need Full
    private static final int[] FALL_SPAWN = {16, 24, 48, 96};
    private static final int[] FALL_LIVE = {300, 600, 1200, 2400};
    // the longest each kind is counted alive (mist 30-50 ticks, spray 8-16); a ring longer than both counts them
    private static final int MIST_LIFE = 50, SPRAY_LIFE = 16, LIFE_RING = 64;
    private static final int MIST_EVERY = 3;
    private static final float MIST_SIZE_MAX = 2.5f;
    private static final float SPRAY_LIFT_MAX = 2f;
    private static final int[] ending = new int[LIFE_RING];
    private static int fallLive;
    private static final List<Spot> falls = new ArrayList<>();
    private static final List<Spot> spray = new ArrayList<>();
    private static int ticks;

    private WaterAmbience() {
    }

    private static final class Spot {
        final BlockPos pos;
        final int size;
        int seen;
        int nextSound;

        Spot(BlockPos pos, int size, int seen) {
            this.pos = pos;
            this.size = size;
            this.seen = seen;
        }
    }

    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        RiverFlow.clientInMiddleEarth = world != null && world.getRegistryKey() == DimensionRegistryME.ME_WORLD_KEY;
        if (!RiverFlow.clientInMiddleEarth || client.player == null || client.isPaused()) return;
        boolean full = MeOptions.riverFlow() >= 2;
        if (!full && WaterLook.quality() == 0) {
            falls.clear();
            spray.clear();
            forgetParticles();
            return;
        }
        ticks++;
        fallLive -= ending[ticks % LIFE_RING];
        ending[ticks % LIFE_RING] = 0;
        Random random = world.getRandom();
        BlockPos player = client.player.getBlockPos();
        for (int i = 0; i < SAMPLES_PER_TICK; i++) look(world, player.getX() + random.nextBetween(-REACH, REACH), player.getZ() + random.nextBetween(-REACH, REACH));
        falls.removeIf(s -> ticks - s.seen > FORGET_TICKS || !s.pos.isWithinDistance(player, REACH + 8));
        // below Full only the shader's foam uses the falls found
        if (!full) {
            spray.clear();
            forgetParticles();
            return;
        }
        emitFalls(world, random, player);
        emitSpray(world, random, player, PARTICLES_PER_TICK);
        emitCrests(world, random, player);
    }

    /**
     * Fills out with the feet of up to out.length / 4 remembered falls, nearest the camera first, as the water shader
     * takes them: the pool's centre from the camera's block, then the fall's height in blocks. Returns how many.
     */
    public static int feet(BlockPos camera, float[] out) {
        int count = Math.min(out.length / 4, falls.size());
        long taken = 0;
        for (int n = 0; n < count; n++) {
            int best = nearest(camera, taken);
            taken |= 1L << best;
            Spot s = falls.get(best);
            out[n * 4] = s.pos.getX() - camera.getX() + 0.5f;
            out[n * 4 + 1] = s.pos.getY() - camera.getY() + FOOT_Y;
            out[n * 4 + 2] = s.pos.getZ() - camera.getZ() + 0.5f;
            out[n * 4 + 3] = s.size + 1;
        }
        return count;
    }

    // the nearest remembered fall not yet taken (falls holds at most MAX_FALLS, under 64)
    private static int nearest(BlockPos to, long taken) {
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < falls.size(); i++) {
            if ((taken & (1L << i)) != 0) continue;
            double d = falls.get(i).pos.getSquaredDistance(to);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return best;
    }

    private static void forgetParticles() {
        Arrays.fill(ending, 0);
        fallLive = 0;
    }

    private static int fallTier() {
        return switch (MeOptions.activePreset()) {
            case MEDIUM -> 1;
            case HIGH -> 2;
            case ULTRA -> 3;
            // Custom: by the ambient particles lever (low, medium, high)
            default -> MeOptions.AMBIENT_PARTICLES.effective();
        };
    }

    // a few droplets thrown up where a crest is passing over open water near the shore
    private static void emitCrests(ClientWorld world, Random random, BlockPos player) {
        long time = world.getTime();
        int sea = MiddleEarthChunkGenerator.WATER_HEIGHT, made = 0;
        BlockPos.Mutable at = new BlockPos.Mutable();
        for (int i = 0; i < CREST_TRIES && made < CREST_PARTICLES; i++) {
            float x = player.getX() + random.nextBetween(-REACH, REACH) + random.nextFloat();
            float z = player.getZ() + random.nextBetween(-REACH, REACH) + random.nextFloat();
            float d = RiverFlow.shoreField(x, z);
            if (d < 1.5f || d > 9f) continue;
            float q = RiverFlow.wavePhase(x, z, d, time);
            if (q > 0.03f && q < 0.97f) continue;
            at.set(x, sea, z);
            if (!world.getFluidState(at).isIn(FluidTags.WATER) || !world.isAir(at.up()) || !RiverFlow.seaWater(at.getX(), at.getZ())) continue;
            world.addParticleClient(random.nextInt(4) == 0 ? ParticleTypes.BUBBLE_POP : ParticleTypes.SPLASH, x, sea + 0.92, z,
                    (random.nextDouble() - 0.5) * 0.03, 0.02 + random.nextDouble() * 0.03, (random.nextDouble() - 0.5) * 0.03);
            made++;
        }
    }

    private static void look(ClientWorld world, int x, int z) {
        int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z) - 1;
        BlockPos.Mutable at = new BlockPos.Mutable(x, top, z);
        FluidState fluid = world.getFluidState(at);
        if (fluid.isIn(FluidTags.WATER) && fluid.contains(FlowableFluid.FALLING) && fluid.get(FlowableFluid.FALLING)) {
            int size = 0;
            while (size < MAX_FALL) {
                at.move(0, -1, 0);
                FluidState below = world.getFluidState(at);
                if (!below.isIn(FluidTags.WATER) || !below.contains(FlowableFluid.FALLING) || !below.get(FlowableFluid.FALLING)) break;
                size++;
            }
            if (size >= 2) remember(falls, MAX_FALLS, at.toImmutable().up(), size);
            return;
        }
        // sea spray: a rock or cliff standing at the sea's edge, with open sea beside it
        BlockState block = world.getBlockState(at);
        int sea = MiddleEarthChunkGenerator.WATER_HEIGHT;
        if (top < sea - 1 || top > sea + 12 || block.isAir() || !block.getFluidState().isEmpty()) return;
        MiddleEarthMapRuntime map;
        try {
            map = MiddleEarthMapRuntime.getInstance();
        } catch (RuntimeException e) {
            return;
        }
        if (map == null || Coasts.seaAt(map, x, z) == null) return;
        for (int d = 0; d < 4; d++) {
            int dx = d == 0 ? 1 : d == 1 ? -1 : 0, dz = d == 2 ? 1 : d == 3 ? -1 : 0;
            BlockPos water = new BlockPos(x + dx, sea, z + dz);
            if (!world.getFluidState(water).isIn(FluidTags.WATER) || !world.getFluidState(water.add(dx * 4, 0, dz * 4)).isIn(FluidTags.WATER)) continue;
            remember(spray, MAX_SPRAY, water, Math.max(1, top - sea));
            return;
        }
    }

    private static void remember(List<Spot> spots, int max, BlockPos pos, int size) {
        for (Spot s : spots) {
            if (s.pos.getSquaredDistance(pos) < 9) {
                s.seen = ticks;
                return;
            }
        }
        if (spots.size() >= max) spots.removeFirst();
        spots.add(new Spot(pos, size, ticks));
    }

    // nearest falls first; every fall within reach is still heard
    private static void emitFalls(ClientWorld world, Random random, BlockPos player) {
        int tier = fallTier();
        int spawn = FALL_SPAWN[tier], perFall = Math.max(1, spawn / 4);
        long taken = 0;
        for (int k = 0; k < falls.size(); k++) {
            int index = nearest(player, taken);
            taken |= 1L << index;
            Spot s = falls.get(index);
            int n = Math.min(Math.min(perFall, spawn), Math.min(FALL_LIVE[tier] - fallLive, 1 + s.size / 6));
            if (n > 0) {
                // a faster river over the lip throws its spray harder
                float push = 1f + Math.min(2f, RiverFlow.speed(s.pos.getX(), s.pos.getZ()));
                float height = (float) Math.sqrt(s.size);
                for (int i = 0; i < n; i++) spawnAtFoot(world, random, s, push, height, i % MIST_EVERY == 0);
                spawn -= n;
            }
            if (ticks >= s.nextSound) {
                float volume = Math.min(2.5f, 0.4f + s.size / 16f);
                world.playSoundClient(s.pos.getX() + 0.5, s.pos.getY() + 0.5, s.pos.getZ() + 0.5, SoundEvents.BLOCK_WATER_AMBIENT, SoundCategory.AMBIENT, volume,
                        0.6f + random.nextFloat() * 0.2f - Math.min(0.3f, s.size / 100f), false);
                s.nextSound = ticks + 30 + random.nextInt(20);
            }
        }
    }

    // mist: a soft puff, larger under a higher fall; spray: a drop flung up and out, higher from a taller, faster fall
    private static void spawnAtFoot(ClientWorld world, Random random, Spot s, float push, float height, boolean mist) {
        double x = s.pos.getX() + 0.2 + random.nextDouble() * 0.6, z = s.pos.getZ() + 0.2 + random.nextDouble() * 0.6;
        double y = s.pos.getY() + FOOT_Y + 0.3;
        int life;
        if (mist) {
            world.addParticleClient(ParticleTypeRegistryME.FALL_MIST, x, y + 0.3, z, Math.min(MIST_SIZE_MAX, 0.5f + 0.3f * height), 0, 0);
            life = MIST_LIFE;
        } else {
            double angle = random.nextDouble() * Math.PI * 2, out = 0.08 + random.nextDouble() * 0.07;
            double lift = (0.12 + random.nextDouble() * 0.1) * Math.min(SPRAY_LIFT_MAX, push * (0.6f + height / 6f));
            world.addParticleClient(ParticleTypeRegistryME.FALL_SPRAY, x, y, z, Math.cos(angle) * out, lift, Math.sin(angle) * out);
            life = SPRAY_LIFE;
        }
        ending[(ticks + life) % LIFE_RING]++;
        fallLive++;
    }

    // spray bursts as a wave's crest reaches the rock (the same clock as the waves terrain.fsh draws), with the crash
    // of the nearest break heard
    private static void emitSpray(ClientWorld world, Random random, BlockPos player, int budget) {
        spray.removeIf(s -> ticks - s.seen > FORGET_TICKS || !s.pos.isWithinDistance(player, REACH + 8));
        long time = world.getTime();
        Spot heard = null;
        for (Spot s : spray) {
            if (budget <= 0) break;
            float x = s.pos.getX() + 0.5f, z = s.pos.getZ() + 0.5f, d = RiverFlow.shoreField(x, z);
            if (RiverFlow.wavePhase(x, z, d, time) >= RiverFlow.wavePhase(x, z, d, time - 1)) continue;
            int n = Math.min(budget, 6 + Math.min(10, s.size));
            for (int i = 0; i < n; i++) {
                double px = s.pos.getX() + random.nextDouble(), y = s.pos.getY() + 1, pz = s.pos.getZ() + random.nextDouble();
                world.addParticleClient(i % 2 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, px, y, pz,
                        (random.nextDouble() - 0.5) * 0.08, 0.08 + random.nextDouble() * 0.03 * Math.min(6, s.size), (random.nextDouble() - 0.5) * 0.08);
            }
            budget -= n;
            if (heard == null || s.pos.getSquaredDistance(player) < heard.pos.getSquaredDistance(player)) heard = s;
        }
        if (heard != null) {
            world.playSoundClient(heard.pos.getX() + 0.5, heard.pos.getY() + 0.5, heard.pos.getZ() + 0.5, SoundEvents.ENTITY_PLAYER_SPLASH_HIGH_SPEED,
                    SoundCategory.AMBIENT, Math.min(0.8f, 0.25f + heard.size / 20f), 0.5f + random.nextFloat() * 0.15f, false);
        }
    }
}
