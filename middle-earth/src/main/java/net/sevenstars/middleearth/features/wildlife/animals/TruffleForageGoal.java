package net.sevenstars.middleearth.features.wildlife.animals;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * A tame Stoutsnout set to forage, near its owner, now and then picks a patch of truffle ground, walks to it,
 * sniffs and digs. It turns up a truffle or snorts at nothing.
 */
public class TruffleForageGoal extends Goal {
    private static final int MIN_COOLDOWN = 2400, MAX_COOLDOWN = 4800;
    private static final int SNIFF_TICKS = StoutsnoutEntity.SNIFF_TICKS, DIG_TICKS = StoutsnoutEntity.DIG_TICKS, GIVE_UP_TICKS = 600, REPATH_TICKS = 20;
    private static final double OWNER_RANGE = 16, REACH = 2.0, SPEED = 1.0;
    private static final float FIND_CHANCE = 0.4F;

    private enum Phase { WALK, SNIFF, DIG, DONE }

    private final StoutsnoutEntity boar;
    private long nextTry;
    private @Nullable BlockPos target;
    private Phase phase = Phase.DONE;
    private int ticks, phaseTicks;

    public TruffleForageGoal(StoutsnoutEntity boar) {
        this.boar = boar;
        setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!boar.isForaging()) return false;
        ServerWorld world = getServerWorld(boar);
        long now = world.getTime();
        if (now < nextTry) return false;
        nextTry = now + MIN_COOLDOWN + boar.getRandom().nextInt(MAX_COOLDOWN - MIN_COOLDOWN + 1);
        if (!canForage()) return false;
        target = TruffleGround.find(world, boar.getBlockPos(), boar.getRandom());
        return target != null;
    }

    private boolean canForage() {
        PlayerEntity owner = boar.getOwner();
        return boar.isTame() && !boar.isBaby() && !boar.isSitting() && !boar.hasPassengers() && !boar.isLeashed()
                && boar.getTarget() == null && owner != null && owner.getEntityWorld() == boar.getEntityWorld()
                && owner.squaredDistanceTo(boar) <= OWNER_RANGE * OWNER_RANGE;
    }

    @Override
    public void start() {
        ticks = 0;
        phase = Phase.WALK;
        walk();
    }

    @Override
    public boolean shouldContinue() {
        return target != null && phase != Phase.DONE && ticks < GIVE_UP_TICKS && canForage();
    }

    @Override
    public boolean shouldRunEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (target == null) return;
        ticks++;
        boar.getLookControl().lookAt(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5);
        switch (phase) {
            case WALK -> {
                if (boar.squaredDistanceTo(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5) <= REACH * REACH) {
                    boar.getNavigation().stop();
                    begin(Phase.SNIFF, SNIFF_TICKS, StoutsnoutEntity.SNIFF_STATUS);
                } else if (boar.getNavigation().isIdle() && ticks % REPATH_TICKS == 0) {
                    walk();
                }
            }
            case SNIFF -> {
                if (--phaseTicks <= 0) begin(Phase.DIG, DIG_TICKS, StoutsnoutEntity.DIG_STATUS);
            }
            case DIG -> {
                if (--phaseTicks <= 0) {
                    dig(getServerWorld(boar), target);
                    phase = Phase.DONE;
                }
            }
            case DONE -> { }
        }
    }

    @Override
    public void stop() {
        target = null;
        phase = Phase.DONE;
        boar.getNavigation().stop();
    }

    private void walk() {
        if (target != null) boar.getNavigation().startMovingTo(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5, SPEED);
    }

    private void begin(Phase next, int length, byte status) {
        phase = next;
        phaseTicks = length;
        boar.getEntityWorld().sendEntityStatus(boar, status);
    }

    private void dig(ServerWorld world, BlockPos ground) {
        if (!TruffleGround.isGround(world, ground) || TruffleGround.depleted(world, ground)
                || boar.getRandom().nextFloat() >= FIND_CHANCE * boar.truffleFindBonus()) {
            boar.playSound(SoundEvents.ENTITY_HOGLIN_AMBIENT, 0.6F, 1.2F);
            return;
        }
        give(world, ground);
        if (boar.getRandom().nextFloat() < boar.secondTruffleChance()) give(world, ground);
        TruffleGround.recordFind(world, ground);
        TruffleGround.turn(world, ground);
        boar.playSound(SoundEvents.ENTITY_SNIFFER_DROP_SEED, 1.0F, 0.8F);
    }

    private void give(ServerWorld world, BlockPos ground) {
        boar.forEachGiftedItem(world, TruffleGround.DIG_LOOT, (server, stack) -> drop(server, ground, stack));
    }

    private static void drop(ServerWorld world, BlockPos ground, ItemStack stack) {
        ItemEntity item = new ItemEntity(world, ground.getX() + 0.5, ground.getY() + 1.1, ground.getZ() + 0.5, stack);
        item.setToDefaultPickupDelay();
        world.spawnEntity(item);
    }
}
