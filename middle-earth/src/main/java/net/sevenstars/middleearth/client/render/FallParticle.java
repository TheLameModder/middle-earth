package net.sevenstars.middleearth.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

/**
 * The particles of a waterfall's foot (WaterAmbience). Mist: a few large, soft, pale puffs rolling slowly out and up
 * from where the water lands, larger under higher falls. Spray: droplets flung up and out from the impact, falling
 * back within a second. Both use vanilla's own sprites (the cloud puff and the splash drop), tinted.
 */
@Environment(EnvType.CLIENT)
public class FallParticle extends BillboardParticle {
    private static final float MIST_ALPHA = 0.32F, SPRAY_ALPHA = 0.85F;
    private final SpriteProvider sprites;
    private final boolean mist;
    private final float peakAlpha;

    FallParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz, SpriteProvider sprites,
                 boolean mist, float size) {
        super(world, x, y, z, sprites.getFirst());
        this.sprites = sprites;
        this.mist = mist;
        if (mist) {
            // rolling slowly out from the landing point and up
            this.velocityX = (random.nextDouble() - 0.5) * 0.06;
            this.velocityY = 0.01 + random.nextDouble() * 0.015;
            this.velocityZ = (random.nextDouble() - 0.5) * 0.06;
            this.collidesWithWorld = false;
            this.gravityStrength = -0.004F;
            this.velocityMultiplier = 0.94F;
            this.maxAge = 30 + random.nextInt(21);
            this.scale = size;
            this.peakAlpha = MIST_ALPHA;
            float grey = 0.86F + random.nextFloat() * 0.08F;
            setColor(grey, grey + 0.03F, grey + 0.05F);
        } else {
            this.velocityX = vx;
            this.velocityY = vy;
            this.velocityZ = vz;
            this.collidesWithWorld = true;
            this.gravityStrength = 0.9F;
            this.velocityMultiplier = 0.97F;
            this.maxAge = 8 + random.nextInt(9);
            this.scale = 0.1F + random.nextFloat() * 0.06F;
            this.peakAlpha = SPRAY_ALPHA;
            setColor(0.88F, 0.94F, 1F);
        }
        setAlpha(mist ? 0F : peakAlpha);
        updateSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (dead) return;
        updateSprite(sprites);
        float life = age / (float) maxAge;
        // mist fades in over its first fifth and out over the rest; spray only fades out at the end
        setAlpha(mist ? peakAlpha * Math.min(life * 5F, 1F) * (1F - life) : peakAlpha * Math.min(1F, (1F - life) * 3F));
        if (mist) scale *= 1.012F;
    }

    @Override
    protected RenderType getRenderType() {
        return RenderType.PARTICLE_ATLAS_TRANSLUCENT;
    }

    /** Spray takes vx..vz as its velocity; mist takes vx as its size and makes its own slow drift. */
    public record Factory(SpriteProvider sprites, boolean mist) implements ParticleFactory<SimpleParticleType> {
        @Override
        public @Nullable Particle createParticle(SimpleParticleType type, ClientWorld world, double x, double y, double z,
                                                 double vx, double vy, double vz, Random random) {
            return new FallParticle(world, x, y, z, vx, vy, vz, sprites, mist, mist ? (float) vx : 0F);
        }
    }
}
