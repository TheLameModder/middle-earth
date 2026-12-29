package net.sevenstars.middleearth.features.smithing.item;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.metal.MetalTypes;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.block.castingbench.CastingBenchBlock;
import net.sevenstars.middleearth.features.smithing.block.castingbench.CastingBenchClicks;
import net.sevenstars.middleearth.features.smithing.block.crucible.CrucibleRecipes;
import net.sevenstars.middleearth.features.smithing.block.crucible.CrucibleVesselBlockEntity;
import net.sevenstars.middleearth.features.smithing.recipe.AlloyingRecipe;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What a crucible in tongs pours into: a casting bench's moulds (CastingBenchClicks), or a standing Crucible, which takes
 * molten metal of its own kind up to a full pot of 64 ingots, counting what is molten or set in it and what its unmelted
 * load will make. Metal poured into a crucible mixes its heat with what was there, by amount.
 */
public final class PourTarget {
    private static final String LANG = "message." + MiddleEarth.MOD_ID + ".crucible.";
    // inside a standing Crucible, in its pixels
    private static final float FLOOR = 4, RIM = 12;

    private PourTarget() {}

    public static boolean isVessel(World world, BlockPos pos) {
        return world.getBlockState(pos).isOf(SmithingBlocks.CRUCIBLE);
    }

    public static boolean accepts(World world, BlockPos pos) {
        return CastingBenchBlock.isBench(world, pos) || isVessel(world, pos);
    }

    /** Where the stream lands: the bench's landing cell, or the middle of a crucible's metal (its floor when empty). */
    public static Vec3d land(World world, BlockPos pos) {
        if (!isVessel(world, pos)) return CastingBenchClicks.top(world, pos);
        float metal = Math.min(1F, (float) vessel(world, pos).storage() / CrucibleLoad.FULL);
        float y = Math.max(FLOOR + 0.15F, FLOOR + (RIM - FLOOR) * metal - 0.3F);
        return new Vec3d(pos.getX() + 0.5, pos.getY() + y / 16, pos.getZ() + 0.5);
    }

    /** Why the held load can't be poured here, or null if it can. */
    public static @Nullable Text refusal(World world, BlockPos pos, CrucibleLoad held) {
        if (!isVessel(world, pos)) return CastingBenchClicks.refusal(world, pos, held);
        if (held.storage() <= 0) return Text.translatable("message." + MiddleEarth.MOD_ID + ".casting_bench.no_metal");
        if (!held.molten(world.getTime())) return Text.translatable("message." + MiddleEarth.MOD_ID + ".casting_bench.cold");
        CrucibleLoad in = vessel(world, pos);
        if (in.storage() > 0 && !in.metal().equals(held.metal())) return Text.translatable(LANG + "other_metal");
        if (in.fill() >= 1F) return Text.translatable(LANG + "vessel_full");
        return null;
    }

    /**
     * Starts a pour from a smith's crucible tongs into the target at {@code pos}, from the nearest side with room to
     * stand; null once it runs (or already runs), else why not. It then runs on as the tongs tick in the smith's main
     * hand. A player is held still through it; a creature should stand at that side's {@link PourStance} spot.
     */
    public static @Nullable Text startPour(ServerWorld world, LivingEntity smith, ItemStack tongs, BlockPos pos) {
        CrucibleLoad held = CrucibleTongsItem.load(tongs);
        if (held == null || held.storage() <= 0) return Text.translatable("message." + MiddleEarth.MOD_ID + ".casting_bench.no_metal");
        // neither a bench nor a standing crucible: nowhere here to pour into
        if (!accepts(world, pos)) return Text.translatable(LANG + "no_room");
        Text refused = refusal(world, pos, held);
        if (refused != null) return refused;
        if (CrucibleTongsItem.pouring(tongs)) return null;
        Direction side = PourStance.side(world, smith, pos, land(world, pos));
        if (side == null) return Text.translatable(LANG + "no_room");
        tongs.set(DataComponentTypesME.CRUCIBLE_POUR, new CruciblePour(pos.toImmutable(), world.getTime(), side));
        if (smith instanceof PlayerEntity player) CrucibleTongsItem.lock(player, true);
        return null;
    }

    /** Shows a refusal to a player smith; a creature has no one to tell. */
    public static void tell(LivingEntity smith, Text message) {
        if (smith instanceof PlayerEntity player) player.sendMessage(message, true);
    }

    /** Pours from the tongs into the target at {@code pos}; returns the tongs' load after (the same load if nothing poured). */
    public static CrucibleLoad pour(ServerWorld world, LivingEntity smith, BlockPos pos, CrucibleLoad held) {
        if (!isVessel(world, pos)) return CastingBenchClicks.pour(world, smith, pos, held);
        Text refused = refusal(world, pos, held);
        if (refused == null && !inputsMake(world, vessel(world, pos), held)) refused = Text.translatable(LANG + "other_metal");
        if (refused != null) {
            tell(smith, refused);
            return held;
        }
        if (!(world.getBlockEntity(pos) instanceof CrucibleVesselBlockEntity vessel)) return held;
        CrucibleLoad in = vessel.load();
        int amount = Math.min(held.storage(), room(world, in, held));
        if (amount <= 0) {
            tell(smith, Text.translatable(LANG + "vessel_full"));
            return held;
        }
        long now = world.getTime();
        float heat = (in.heatAt(now) * in.storage() + held.heatAt(now) * amount) / (in.storage() + amount);
        vessel.setLoad(new CrucibleLoad(in.inputs(), in.storage() + amount, held.metal(), heat, now));
        Vec3d at = land(world, pos);
        world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_LAVA_POP, SoundCategory.BLOCKS, 0.7F, 0.9F);
        world.spawnParticles(ParticleTypes.SMOKE, at.x, at.y + 0.2, at.z, 6, 0.15, 0.05, 0.15, 0.01);
        int left = held.storage() - amount;
        return left <= 0 ? new CrucibleLoad(held.inputs(), 0, "empty", 0, held.since())
            : new CrucibleLoad(held.inputs(), left, held.metal(), held.heat(), held.since());
    }

    private static CrucibleLoad vessel(World world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof CrucibleVesselBlockEntity vessel ? vessel.load() : CrucibleLoad.EMPTY;
    }

    // whatever the target's unmelted load melts into must be the poured metal
    private static boolean inputsMake(ServerWorld world, CrucibleLoad in, CrucibleLoad held) {
        if (in.inputs().isEmpty()) return true;
        RecipeEntry<AlloyingRecipe> entry = CrucibleRecipes.match(world, in.inputs(), null);
        MetalTypes out = entry == null ? null : CrucibleRecipes.metal(entry.value());
        return out == null || out.getName().equals(held.metal());
    }

    // room left in a full pot after what is in it and what its unmelted load will make
    private static int room(ServerWorld world, CrucibleLoad in, CrucibleLoad held) {
        List<ItemStack> kinds = new ArrayList<>();
        int items = 0;
        for (ItemStack stack : in.inputs()) {
            kinds.add(stack.copyWithCount(1));
            items += stack.getCount();
        }
        MetalTypes metal = MetalTypes.fromValue(held.metal());
        int per = items == 0 ? 0 : CrucibleRecipes.perItem(world, kinds, metal == null ? MetalTypes.EMPTY : metal, null);
        if (items > 0 && per <= 0) per = 144;
        return CrucibleLoad.FULL - in.storage() - items * per;
    }
}
