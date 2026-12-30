package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.features.npcs.jobs.NpcTier;

import java.util.List;
import java.util.Map;

/**
 * What one resident with this job makes in a day while their settlement is unloaded, and its rough worth in copper.
 * items are plain items by id; stacks are whole stacks with their components (a bottle holding a named brew), each
 * stack's count being the day's amount. tier_scale multiplies both by tier, Novice to Master; each Master also adds
 * master_items and master_stacks. A converter's uses are what one worker takes from the stores for a full day, each
 * from any of its goods tags; with less in stock it makes in proportion. culls: it takes its meat from the herds'
 * spare, as hunters do, so it makes no more than they can give.
 */
public record JobOutput(Map<Identifier, Integer> items, int value, List<Double> tierScale, Map<Identifier, Integer> masterItems,
                        List<ItemStack> stacks, List<ItemStack> masterStacks, List<Use> uses, boolean culls) {
    public static final List<Double> DEFAULT_SCALE = List.of(1.0, 1.25, 1.6, 2.0);
    // Lazy, so the arithmetic here runs in unit tests without the item registry
    private static final Codec<ItemStack> STACK = Codec.lazyInitialized(() -> ItemStack.CODEC);

    /** count items a day, taken from whichever of the goods tags the stores hold. */
    public record Use(List<Identifier> tags, int count) {
        public static final Codec<Use> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.listOf().fieldOf("tags").forGetter(Use::tags),
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(Use::count)
        ).apply(instance, Use::new));
    }

    public static final Codec<JobOutput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("items", Map.of()).forGetter(JobOutput::items),
            Codec.INT.optionalFieldOf("value", 0).forGetter(JobOutput::value),
            Codec.DOUBLE.listOf().optionalFieldOf("tier_scale", DEFAULT_SCALE).forGetter(JobOutput::tierScale),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("master_items", Map.of()).forGetter(JobOutput::masterItems),
            STACK.listOf().optionalFieldOf("stacks", List.of()).forGetter(JobOutput::stacks),
            STACK.listOf().optionalFieldOf("master_stacks", List.of()).forGetter(JobOutput::masterStacks),
            Use.CODEC.listOf().optionalFieldOf("uses", List.of()).forGetter(JobOutput::uses),
            Codec.BOOL.optionalFieldOf("culls", false).forGetter(JobOutput::culls)
    ).apply(instance, JobOutput::new));

    public JobOutput(Map<Identifier, Integer> items, int value) {
        this(items, value, DEFAULT_SCALE, Map.of(), List.of(), List.of());
    }

    public JobOutput(Map<Identifier, Integer> items, int value, List<Double> tierScale, Map<Identifier, Integer> masterItems) {
        this(items, value, tierScale, masterItems, List.of(), List.of());
    }

    public JobOutput(Map<Identifier, Integer> items, int value, List<Double> tierScale, Map<Identifier, Integer> masterItems,
                     List<ItemStack> stacks, List<ItemStack> masterStacks) {
        this(items, value, tierScale, masterItems, stacks, masterStacks, List.of(), false);
    }

    /** Makes its food out of other food or the herds, so it needs a producer or stock of its input. */
    public boolean converts() {
        return culls || !uses.isEmpty();
    }

    public double scale(NpcTier tier) {
        if (tierScale.isEmpty())
            return 1.0;
        return tierScale.get(Math.min(tier.ordinal(), tierScale.size() - 1));
    }

    /** The mean scale over a tier mix, as shares in Novice to Master order that sum to 1. */
    public double scale(double[] shares) {
        double total = 0;
        for (int i = 0; i < shares.length; i++)
            total += shares[i] * scale(NpcTier.byIndex(i));
        return total;
    }
}
