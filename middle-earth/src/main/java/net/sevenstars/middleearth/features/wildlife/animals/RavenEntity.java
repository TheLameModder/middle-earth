package net.sevenstars.middleearth.features.wildlife.animals;

import net.minecraft.block.BlockState;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.control.FlightMoveControl;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.ai.pathing.BirdNavigation;
import net.minecraft.entity.ai.pathing.EntityNavigation;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.chunk.ProtoChunk;
import org.jetbrains.annotations.Nullable;
import net.sevenstars.middleearth.entity.EntityTypeTagsME;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

// Ravens of Erebor: ambient birds that crow-hop about on the ground, roost in tree tops and on branches, and take
// wing when a player comes close. Parrot-style flight. A hard cap keeps a few at most around any spot so the sky
// never fills. Always adults: they don't breed and the models have no young form.
public class RavenEntity extends AnimalEntity implements Flutterer {
    // feathers from the assets repo textures: common dark, black, grey (old) and the rare bald one
    public static final int DARK = 0, BLACK = 1, GREY = 2, BALD = 3;
    private static final int CAP = 4, CAP_RANGE = 48;
    private static final TrackedData<Integer> VARIANT = DataTracker.registerData(RavenEntity.class, TrackedDataHandlerRegistry.INTEGER);
    // Airborne push at speed 1.0, divided by the bird's flying speed: about 9 blocks a second cruising.
    // Vanilla's fixed push tops out under 2 blocks a second, slower than a walking player
    private static final float CRUISE_PUSH = 0.04F, BRAKE_RANGE = 6.0F;
    // Crow hop: a two-footed bound of about 0.4 blocks and a quarter block of lift, then a pause
    private static final double HOP_PUSH = 0.095, HOP_LIFT = 0.16, STEP_LIFT = 0.42;
    // hop timing in ticks: the window that counts as a hop, the pause between hops, the client animation length
    private static final int HOP_TICKS = 14, HOP_PAUSE_MIN = 6, HOP_PAUSE_SPREAD = 9, DOUBLE_HOP_ODDS = 4, HOP_ANIM_TICKS = 7;
    // blocks: the probe for a step ahead, and the hop shortens near the target so it lands on it
    private static final double STEP_PROBE = 0.6, HOP_SHORTEN = 4.0, MIN_HOP = 0.05, MIN_BRAKE = 0.3;
    private static final byte HOP_STATUS = 77;
    // Any other move from the ground starts with a takeoff jump. Air drag on a flutterer is 0.91 a tick, so it
    // climbs about 3 blocks before the move control takes over
    private static final double TAKEOFF_LIFT = 0.25;

    public final AnimationState idleState = new AnimationState();
    public final AnimationState flyState = new AnimationState();
    public final AnimationState hopState = new AnimationState();
    private int hopAge = -HOP_TICKS, hopPause;
    // set while the forage goal runs; ground travel then goes by hops instead of a slide
    @Nullable
    private Vec3d hopTarget;
    // set by the raven's own goals: never slides along the ground. The thrush keeps vanilla ground movement
    private boolean groundHopper;

    public RavenEntity(EntityType<? extends AnimalEntity> type, World world) {
        super(type, world);
        moveControl = new FlightMoveControl(this, 10, false);
        setPathfindingPenalty(PathNodeType.DANGER_FIRE, -1.0F);
        setPathfindingPenalty(PathNodeType.DAMAGE_FIRE, -1.0F);
    }

    public static DefaultAttributeContainer.Builder createRavenAttributes() {
        return AnimalEntity.createAnimalAttributes()
            .add(EntityAttributes.MAX_HEALTH, 6.0)
            .add(EntityAttributes.FLYING_SPEED, 0.4)
            .add(EntityAttributes.MOVEMENT_SPEED, 0.2);
    }

    // also used by the thrush: each kind counts only its own birds against the cap
    public static <T extends RavenEntity> boolean canSpawn(EntityType<T> type, WorldAccess world, SpawnReason reason, BlockPos pos, Random random) {
        if (!MobEntity.canMobSpawn(type, world, reason, pos, random)) return false;
        if (world instanceof ChunkRegion region) return countGenerated(type, region, pos, CAP_RANGE) < CAP;
        return world.getEntitiesByType(type, new Box(pos).expand(CAP_RANGE), e -> true).size() < CAP;
    }

    // While a chunk generates, its entities exist only as saved data in the proto chunks, so they are counted there
    static int countGenerated(EntityType<?> type, ChunkRegion region, BlockPos pos, int range) {
        String id = EntityType.getId(type).toString();
        ChunkPos center = new ChunkPos(pos);
        int radius = range >> 4, count = 0;
        for (int x = center.x - radius; x <= center.x + radius; x++)
            for (int z = center.z - radius; z <= center.z + radius; z++) {
                if (!region.isChunkLoaded(x, z) || !(region.getChunk(x, z) instanceof ProtoChunk chunk)) continue;
                for (NbtCompound entity : chunk.getEntities())
                    if (id.equals(entity.getString("id", ""))) count++;
            }
        return count;
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new EscapeDangerGoal(this, 1.25));
        goalSelector.add(2, new FleeEntityGoal<>(this, PlayerEntity.class, 6.0F, 1.0, 1.3));
        goalSelector.add(2, new FleeEntityGoal<>(this, LivingEntity.class, 6.0F, 1.0, 1.3, living -> living.getType().isIn(EntityTypeTagsME.WILD_PREDATORS)));
        goalSelector.add(3, new RoostGoal(this));
        goalSelector.add(4, new ForageGoal(this));
        groundHopper = true;
        goalSelector.add(5, new FlyGoal(this, 1.0));
        goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
        goalSelector.add(7, new LookAroundGoal(this));
    }

    @Override
    protected EntityNavigation createNavigation(World world) {
        // vanilla only takes targets standing on a solid block, so flee, panic and wander never found one in the open
        BirdNavigation nav = new BirdNavigation(this, world) {
            @Override
            public boolean isValidPosition(BlockPos pos) {
                return this.world.getBlockState(pos).getCollisionShape(this.world, pos).isEmpty()
                    && !this.world.getFluidState(pos).isIn(FluidTags.LAVA);
            }
        };
        nav.setCanOpenDoors(false);
        nav.setCanSwim(true);
        return nav;
    }

    @Override
    public void tickMovement() {
        super.tickMovement();
        Vec3d v = getVelocity();
        if (isInAir() && v.y < 0.0) setVelocity(v.multiply(1.0, 0.6, 1.0));
    }

    // The push eases off over the last few blocks to the move target, so a fast bird lands instead of circling
    @Override
    protected float getOffGroundSpeed() {
        if (!isInAir()) return super.getOffGroundSpeed();
        float push = CRUISE_PUSH / (float) Math.max(0.1, getAttributeValue(EntityAttributes.FLYING_SPEED));
        // the move control has already gone back to waiting by now; a forward input means it steered this tick
        // on a path, the distance is to the path's end: every node is a block or so away, and braking on those
        // would crawl the whole flight
        if (forwardSpeed != 0.0F) {
            BlockPos end = getNavigation().isIdle() ? null : getNavigation().getTargetPos();
            double dx = (end != null ? end.getX() + 0.5 : moveControl.getTargetX()) - getX();
            double dy = (end != null ? end.getY() + 0.5 : moveControl.getTargetY()) - getY();
            double dz = (end != null ? end.getZ() + 0.5 : moveControl.getTargetZ()) - getZ();
            push *= (float) Math.clamp(Math.sqrt(dx * dx + dy * dy + dz * dz) / BRAKE_RANGE, MIN_BRAKE, 1.0);
        }
        return push;
    }

    @Override
    public void travel(Vec3d input) {
        if (isTouchingWater()) {
            super.travel(input);
            return;
        }
        if (hopTarget != null) {
            if (isOnGround() && --hopPause <= 0) hop();
            super.travel(Vec3d.ZERO);
            return;
        }
        // steered from the ground by anything but the forage goal: take off rather than glide. Paths go node by
        // node, so even a long trip starts with a neighbouring block as the target
        boolean steered = input.z != 0.0 || input.y != 0.0;
        if (groundHopper && isOnGround() && steered) {
            Vec3d v = getVelocity();
            setVelocity(v.x, TAKEOFF_LIFT, v.z);
        }
        super.travel(input);
    }

    private void hop() {
        double dx = hopTarget.x - getX(), dz = hopTarget.z - getZ(), d = Math.sqrt(dx * dx + dz * dz);
        if (d < MIN_HOP) return;
        dx /= d;
        dz /= d;
        float yaw = (float) (MathHelper.atan2(dz, dx) * MathHelper.DEGREES_PER_RADIAN) - 90.0F;
        setYaw(yaw);
        setBodyYaw(yaw);
        BlockPos ahead = BlockPos.ofFloored(getX() + dx * STEP_PROBE, getY() + 0.5, getZ() + dz * STEP_PROBE);
        boolean step = !getEntityWorld().getBlockState(ahead).getCollisionShape(getEntityWorld(), ahead).isEmpty();
        double push = Math.min(HOP_PUSH, d / HOP_SHORTEN);
        setVelocity(dx * push, step ? STEP_LIFT : HOP_LIFT, dz * push);
        // now and then a quick double hop
        hopPause = random.nextInt(DOUBLE_HOP_ODDS) == 0 ? 1 : HOP_PAUSE_MIN + random.nextInt(HOP_PAUSE_SPREAD);
        hopAge = age;
        getEntityWorld().sendEntityStatus(this, HOP_STATUS);
    }

    @Override
    public void handleStatus(byte status) {
        if (status == HOP_STATUS) {
            hopAge = age;
            hopState.start(age);
        } else super.handleStatus(status);
    }

    private boolean isHopping() {
        return age - hopAge < HOP_TICKS;
    }

    @Override
    public void tick() {
        super.tick();
        if (getEntityWorld().isClient()) {
            flyState.setRunning(isInAir(), age);
            idleState.setRunning(!isInAir(), age);
            if (age - hopAge > HOP_ANIM_TICKS) hopState.stop();
        }
    }

    // a hop leaves the ground only briefly: it doesn't count as flight, so the wings stay folded
    @Override
    public boolean isInAir() {
        return !isOnGround() && !isHopping();
    }

    @Override
    protected void fall(double heightDifference, boolean onGround, BlockState state, BlockPos landedPosition) {
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public PassiveEntity createChild(ServerWorld world, PassiveEntity mate) {
        return null;
    }

    @Override
    public EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason reason, @Nullable EntityData data) {
        int roll = random.nextInt(20);
        dataTracker.set(VARIANT, roll < 9 ? DARK : roll < 17 ? BLACK : roll < 19 ? GREY : BALD);
        return super.initialize(world, difficulty, reason, data == null ? new PassiveData(false) : data);
    }

    public int getVariant() {
        return dataTracker.get(VARIANT);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(VARIANT, DARK);
    }

    @Override
    protected void writeCustomData(WriteView view) {
        super.writeCustomData(view);
        view.putInt("Variant", getVariant());
    }

    @Override
    protected void readCustomData(ReadView view) {
        super.readCustomData(view);
        dataTracker.set(VARIANT, view.getInt("Variant", DARK));
        if (isBaby()) setBaby(false);
    }

    // placeholder calls until the birds get their own: the parrot's, pitched per kind
    protected float callPitch() {
        return 0.6F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENTITY_PARROT_AMBIENT;
    }

    @Override
    public float getSoundPitch() {
        return super.getSoundPitch() * callPitch();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_PARROT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_PARROT_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.ENTITY_PARROT_STEP, 0.15F, 0.8F);
    }

    private static boolean isTreeBlock(BlockState state) {
        return state.isIn(BlockTags.LEAVES) || state.isIn(BlockTags.LOGS);
    }

    // Short walks over open ground, by crow hops. Never from a perch, in water or toward a ledge
    private static class ForageGoal extends Goal {
        private final RavenEntity raven;
        @Nullable
        private Vec3d target;
        // odds per check, spot tries, walk radius and the closest spot, timeout, arrival distance squared, first pause
        private static final int ODDS = 60, TRIES = 6, RADIUS = 5, MIN_DIST = 2, TIMEOUT = 200, FIRST_PAUSE = 4, FIRST_PAUSE_SPREAD = 6;
        private static final double ARRIVED_SQ = 0.12;
        private int ticks;

        ForageGoal(RavenEntity raven) {
            this.raven = raven;
            setControls(EnumSet.of(Control.MOVE));
        }

        @Override
        public boolean canStart() {
            if (!raven.isOnGround() || raven.isTouchingWater() || raven.getRandom().nextInt(toGoalTicks(ODDS)) != 0) return false;
            World world = raven.getEntityWorld();
            if (isTreeBlock(world.getBlockState(raven.getBlockPos().down()))) return false;
            target = findSpot(world);
            return target != null;
        }

        @Nullable
        private Vec3d findSpot(World world) {
            Random random = raven.getRandom();
            for (int i = 0; i < TRIES; i++) {
                int x = raven.getBlockX() + random.nextInt(2 * RADIUS + 1) - RADIUS, z = raven.getBlockZ() + random.nextInt(2 * RADIUS + 1) - RADIUS;
                if (Math.abs(x - raven.getBlockX()) + Math.abs(z - raven.getBlockZ()) < MIN_DIST || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
                int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (Math.abs(y - raven.getBlockY()) > 1) continue;
                BlockPos ground = new BlockPos(x, y - 1, z);
                BlockState state = world.getBlockState(ground);
                if (isTreeBlock(state) || !state.getFluidState().isEmpty() || !world.getFluidState(ground.up()).isEmpty()) continue;
                return new Vec3d(x + 0.5, y, z + 0.5);
            }
            return null;
        }

        @Override
        public void start() {
            ticks = 0;
            raven.hopTarget = target;
            raven.hopPause = FIRST_PAUSE + raven.getRandom().nextInt(FIRST_PAUSE_SPREAD);
        }

        @Override
        public boolean shouldContinue() {
            if (target == null || ticks >= TIMEOUT || raven.isTouchingWater() || !raven.isOnGround() && !raven.isHopping()) return false;
            double dx = target.x - raven.getX(), dz = target.z - raven.getZ();
            return dx * dx + dz * dz > ARRIVED_SQ;
        }

        @Override
        public void tick() {
            ticks++;
        }

        @Override
        public void stop() {
            raven.hopTarget = null;
            target = null;
        }
    }

    // Perches in a tree top or on a branch: now and then by day for a minute or less, and from dusk until morning
    private static class RoostGoal extends Goal {
        // search: radius, columns sampled, max height difference, column depth, lowest perch over the ground, score jitter
        private static final int RANGE = 20, SAMPLES = 24, MAX_RISE = 24, MAX_DEPTH = 32, MIN_HEIGHT = 3;
        private static final double JITTER = 8.0;
        // odds per check by night and by day; sit, approach timeout and cooldown in ticks
        private static final int NIGHT_ODDS = 20, DAY_ODDS = 400, SIT_MIN = 400, SIT_SPREAD = 800, APPROACH_TIMEOUT = 600;
        private static final int COOLDOWN_MIN = 150, COOLDOWN_SPREAD = 300, REPATH_TICKS = 20;
        // after perches it can't reach in a row: about 1, 3 and 10 s, then the normal cooldown until it roosts again
        private static final int[] RETRY_COOLDOWNS = {10, 30, 100};
        // how near the end of a path must come to the spot over the perch; unreachable perches remembered and skipped
        private static final int PATH_REACH = 1, FAILED_KEEP = 4;
        // how far to look for open sky from under cover; how high over the perch's column to cross
        private static final int EXIT_RANGE = 8, CLEARANCE = 2;
        // longest straight flight at one leg's end, in ticks
        private static final int STEER_TICKS = 60;
        // squared distances: near enough a leg's end to fly straight at it, a leg flown, close enough to drift onto the
        // perch, still on it; drift strength
        private static final double STEER_SQ = 16.0, LEG_DONE_SQ = 1.0, LANDING_SQ = 1.5, ON_PERCH_SQ = 2.0, DRIFT = 0.2;
        private final RavenEntity raven;
        @Nullable
        private BlockPos perch;
        private final ArrayDeque<BlockPos> failed = new ArrayDeque<>(FAILED_KEEP);
        private final List<BlockPos> legs = new ArrayList<>(4);
        private int ticks, sitTicks, cooldown, failures, leg, steerTicks;
        private boolean settled, unreachable;

        RoostGoal(RavenEntity raven) {
            this.raven = raven;
            setControls(EnumSet.of(Control.MOVE));
        }

        @Override
        public boolean canStart() {
            if (cooldown > 0) {
                cooldown--;
                return false;
            }
            boolean night = raven.getEntityWorld().isNight();
            if (raven.isTouchingWater() || raven.getRandom().nextInt(toGoalTicks(night ? NIGHT_ODDS : DAY_ODDS)) != 0) return false;
            perch = findPerch();
            return perch != null;
        }

        // Samples columns around the bird. A tree top is the top of a column standing 3+ blocks over the ground;
        // a branch is a log lower in the column with two free blocks above it. Higher perches score better
        @Nullable
        private BlockPos findPerch() {
            World world = raven.getEntityWorld();
            Random random = raven.getRandom();
            BlockPos.Mutable pos = new BlockPos.Mutable();
            BlockPos best = null;
            double bestScore = 0.0;
            for (int i = 0; i < SAMPLES; i++) {
                int x = raven.getBlockX() + random.nextInt(2 * RANGE + 1) - RANGE, z = raven.getBlockZ() + random.nextInt(2 * RANGE + 1) - RANGE;
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z) - 1;
                if (Math.abs(top - raven.getBlockY()) > MAX_RISE) continue;
                int ground = top;
                while (ground > top - MAX_DEPTH) {
                    BlockState state = world.getBlockState(pos.set(x, ground, z));
                    if (!state.isAir() && !isTreeBlock(state)) break;
                    ground--;
                }
                if (top - ground < MIN_HEIGHT) continue;
                for (int y = top; y >= ground + MIN_HEIGHT; y--) {
                    boolean branch = y < top && world.getBlockState(pos.set(x, y, z)).isIn(BlockTags.LOGS)
                        && world.getBlockState(pos.set(x, y + 1, z)).isAir() && world.getBlockState(pos.set(x, y + 2, z)).isAir();
                    if ((y != top && !branch) || failed.contains(pos.set(x, y, z))) continue;
                    double score = y - ground + random.nextDouble() * JITTER;
                    if (score > bestScore) {
                        bestScore = score;
                        best = new BlockPos(x, y, z);
                    }
                }
            }
            return best;
        }

        @Override
        public void start() {
            ticks = 0;
            settled = false;
            unreachable = false;
            sitTicks = SIT_MIN + raven.getRandom().nextInt(SIT_SPREAD);
            planLegs();
            if (!unreachable) flyLeg();
        }

        // A single search from under a crown runs out of steps before it finds the way out and over, so the flight
        // goes in short legs: out from under cover, up above the perch's column, across, and down onto the perch
        private void planLegs() {
            legs.clear();
            leg = 0;
            World world = raven.getEntityWorld();
            BlockPos from = raven.getBlockPos();
            if (isCovered(world, from)) {
                from = findOpening(world, from);
                if (from == null) {
                    giveUp();
                    return;
                }
                legs.add(from);
            }
            int cruise = Math.max(world.getTopY(Heightmap.Type.MOTION_BLOCKING, perch.getX(), perch.getZ()), perch.getY() + 1) + CLEARANCE;
            legs.add(new BlockPos(from.getX(), cruise, from.getZ()));
            legs.add(new BlockPos(perch.getX(), cruise, perch.getZ()));
            legs.add(perch.up());
        }

        private static boolean isCovered(World world, BlockPos pos) {
            return world.getTopY(Heightmap.Type.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY();
        }

        // the nearest free spot at the bird's height with open sky above, ring by ring
        @Nullable
        private static BlockPos findOpening(World world, BlockPos from) {
            BlockPos.Mutable pos = new BlockPos.Mutable();
            for (int r = 1; r <= EXIT_RANGE; r++)
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                        pos.set(from.getX() + dx, from.getY(), from.getZ() + dz);
                        if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4) || isCovered(world, pos)
                            || !world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) continue;
                        return pos.toImmutable();
                    }
            return null;
        }

        // a leg the search can't reach gives the perch up at once, so another can be tried
        private void flyLeg() {
            steerTicks = 0;
            Path path = raven.getNavigation().findPathTo(legs.get(leg), PATH_REACH);
            if (path != null && path.reachesTarget()) raven.getNavigation().startMovingAlong(path, 1.0);
            else giveUp();
        }

        private void giveUp() {
            unreachable = true;
            if (failed.size() == FAILED_KEEP) failed.removeFirst();
            failed.addLast(perch);
        }

        @Override
        public boolean shouldContinue() {
            if (perch == null || unreachable || raven.isTouchingWater()) return false;
            if (!settled) return ticks < APPROACH_TIMEOUT;
            return (sitTicks > 0 || raven.getEntityWorld().isNight()) && raven.getBlockPos().getSquaredDistance(perch.up()) <= ON_PERCH_SQ;
        }

        @Override
        public void tick() {
            ticks++;
            if (settled) {
                sitTicks--;
                return;
            }
            double tx = perch.getX() + 0.5 - raven.getX(), ty = perch.getY() + 1.0 - raven.getY(), tz = perch.getZ() + 0.5 - raven.getZ();
            if (tx * tx + ty * ty + tz * tz < LANDING_SQ) {
                // close enough: drop the path and drift onto the perch
                raven.getNavigation().stop();
                raven.setVelocity(tx * DRIFT, raven.getVelocity().y, tz * DRIFT);
                if (raven.isOnGround()) {
                    settled = true;
                    failures = 0;
                    failed.clear();
                }
            } else if (raven.getNavigation().isIdle()) {
                // a path counts as done a block or so short of its end, and the bird sinks once it stops, so the rest
                // of the leg is flown straight at its centre
                BlockPos end = legs.get(leg);
                double ex = end.getX() + 0.5, ey = end.getY() + 0.5, ez = end.getZ() + 0.5;
                double dx = ex - raven.getX(), dy = ey - raven.getY(), dz = ez - raven.getZ(), toEnd = dx * dx + dy * dy + dz * dz;
                if (toEnd <= LEG_DONE_SQ && leg < legs.size() - 1) {
                    leg++;
                    flyLeg();
                } else if (toEnd <= STEER_SQ) {
                    // a straight line ignores what's in the way: an end inside a block, or one not reached in a few
                    // seconds because something stands between, gives the perch up
                    World world = raven.getEntityWorld();
                    if (++steerTicks > STEER_TICKS || !world.getBlockState(end).getCollisionShape(world, end).isEmpty()) giveUp();
                    else raven.getMoveControl().moveTo(ex, ey, ez, 1.0);
                } else if (ticks % REPATH_TICKS == 0) flyLeg();
            }
        }

        // steering straight at a leg's end has to happen every tick, or the bird drops between ticks
        @Override
        public boolean shouldRunEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            raven.getNavigation().stop();
            perch = null;
            // counted down in canStart, which runs every other tick: about 15-45 s, shorter while trying other perches
            cooldown = unreachable && failures < RETRY_COOLDOWNS.length ? RETRY_COOLDOWNS[failures++]
                : COOLDOWN_MIN + raven.getRandom().nextInt(COOLDOWN_SPREAD);
        }
    }
}
