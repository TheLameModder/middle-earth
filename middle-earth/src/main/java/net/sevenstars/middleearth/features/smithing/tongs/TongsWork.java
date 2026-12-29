package net.sevenstars.middleearth.features.smithing.tongs;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.smithing.block.castingbench.CastingBenchBlockEntity;
import net.sevenstars.middleearth.features.smithing.block.forge.ForgeStation;
import net.sevenstars.middleearth.features.smithing.block.forge.HeatBed;
import net.sevenstars.middleearth.features.smithing.block.shapingAnvil.ShapingAnvilBlockEntity;
import net.sevenstars.middleearth.item.items.rings.RefineryTongsItem;

/**
 * Moving hot metal with tongs between the smithing stations, the one path for every smith: the players' clicks and
 * settlement smiths both come here, so a piece is lifted, set down and quenched the same way whoever holds the tongs.
 * Each move takes the tongs stack the smith holds (the piece lives in its container) and says what happened. The forge
 * and bench moves change the station only on the server, so a client can ask them the same question to predict a click;
 * the anvil and quench are server only. Messages to a player are the caller's.
 */
public final class TongsWork {
    /** What a move did: DONE, or why it did nothing. */
    public enum Result {
        DONE,
        /** Nothing to lift, or the tongs' load does not belong there. */
        NOTHING,
        /** Rings need steel tongs. */
        TOO_WEAK,
        /** No room for the piece. */
        FULL,
        /** The station is busy: a lone crucible in the forge, or a cast still liquid. */
        BLOCKED
    }

    private TongsWork() {}

    /** Empty tongs lift the hottest piece out of a forge's bed. */
    public static Result fromBed(World world, ForgeStation station, LivingEntity smith, ItemStack tongs) {
        HeatBed bed = station.bed();
        if (!RefineryTongsItem.held(tongs).isEmpty() || bed.hottest().isEmpty()) return Result.NOTHING;
        if (!RefineryTongsItem.canGrip(tongs, bed.hottest())) return Result.TOO_WEAK;
        if (!world.isClient()) {
            RefineryTongsItem.hold(tongs, bed.takeHottest());
            moved(world, smith, tongs, station);
        }
        return Result.DONE;
    }

    /** Tongs holding a heatable piece lay it in a forge's bed to heat. */
    public static Result toBed(World world, ForgeStation station, LivingEntity smith, ItemStack tongs) {
        ItemStack piece = RefineryTongsItem.held(tongs);
        if (!RefineryTongsItem.heatable(piece)) return Result.NOTHING;
        if (station.crucible() != null && station.crucibleAlone()) return Result.BLOCKED;
        HeatBed bed = station.bed();
        if (bed.free() < 0) return Result.FULL;
        if (!world.isClient()) {
            bed.place(piece);
            tongs.remove(DataComponentTypes.CONTAINER);
            moved(world, smith, tongs, station);
        }
        return Result.DONE;
    }

    /** Empty tongs lift the piece off a shaping anvil (a stack of cold soft pieces is left to the hand). */
    public static Result fromAnvil(ServerWorld world, ShapingAnvilBlockEntity anvil, LivingEntity smith, ItemStack tongs) {
        ItemStack on = anvil.getStack(0);
        if (!RefineryTongsItem.held(tongs).isEmpty() || on.isEmpty()) return Result.NOTHING;
        if (on.getCount() > 1 && !RefineryTongsItem.isHot(on)) return Result.NOTHING;
        if (!RefineryTongsItem.canGrip(tongs, on)) return Result.TOO_WEAK;
        RefineryTongsItem.hold(tongs, anvil.removeStack(0));
        anvil.update();
        moved(world, smith, tongs, anvil.getPos());
        return Result.DONE;
    }

    /** Tongs set their piece on a shaping anvil: on an empty one, or onto a cold soft piece it can stack with. */
    public static Result toAnvil(ServerWorld world, ShapingAnvilBlockEntity anvil, LivingEntity smith, ItemStack tongs) {
        ItemStack piece = RefineryTongsItem.held(tongs);
        if (piece.isEmpty()) return Result.NOTHING;
        if (anvil.getStack(0).isEmpty()) anvil.setStack(0, piece.copy());
        else if (!anvil.addCold(piece.copy())) return Result.FULL;
        tongs.remove(DataComponentTypes.CONTAINER);
        moved(world, smith, tongs, anvil.getPos());
        return Result.DONE;
    }

    /** Empty tongs lift a set cast off a casting bench. */
    public static Result fromBench(World world, CastingBenchBlockEntity bench, LivingEntity smith, ItemStack tongs) {
        if (!bench.hasCast() || !RefineryTongsItem.held(tongs).isEmpty()) return Result.NOTHING;
        if (bench.liquid(world.getTime())) return Result.BLOCKED;
        if (!world.isClient()) {
            RefineryTongsItem.hold(tongs, bench.take());
            moved(world, smith, tongs, bench.getPos());
        }
        return Result.DONE;
    }

    /**
     * Quenches the held hot piece in the vessel at {@code pos} (a water or oil cauldron, or a filled quenching barrel)
     * and wears the tongs: the cold piece, finished if it was fully shaped, for the smith to put away; EMPTY when there
     * was nothing to quench there.
     */
    public static ItemStack quench(ServerWorld world, BlockPos pos, LivingEntity smith, ItemStack tongs) {
        ItemStack cooled = RefineryTongsItem.quench(world, pos, tongs);
        if (!cooled.isEmpty()) RefineryTongsItem.wear(smith, tongs);
        return cooled;
    }

    private static void moved(World world, LivingEntity smith, ItemStack tongs, ForgeStation station) {
        station.changed();
        moved(world, smith, tongs, station.self().getPos());
    }

    private static void moved(World world, LivingEntity smith, ItemStack tongs, BlockPos pos) {
        RefineryTongsItem.wear(smith, tongs);
        world.playSound(null, pos, SoundEvents.BLOCK_CHAIN_PLACE, SoundCategory.BLOCKS, 0.6F, 1.3F);
    }
}
