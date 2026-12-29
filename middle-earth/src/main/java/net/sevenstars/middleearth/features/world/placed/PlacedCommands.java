package net.sevenstars.middleearth.features.world.placed;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.text.Text;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.rule.GameRule;
import net.minecraft.world.rule.GameRuleCategory;
import net.sevenstars.middleearth.MiddleEarth;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;
import java.util.function.IntSupplier;

/**
 * Blocks built with /setblock, /fill, /clone and /place count as player-placed unless switched off: the
 * {@code middle-earth:record_command_blocks} game rule turns it off for the whole world (bench and test worlds), and
 * {@code /placedblocks record false} turns it off for one player's own commands. World generation itself is never
 * recorded; /place feature, jigsaw and structure are, because a command ran them.
 */
public final class PlacedCommands {
    public static final GameRule<Boolean> RECORD_COMMAND_BLOCKS = GameRuleBuilder.forBoolean(true)
        .category(GameRuleCategory.MISC).buildAndRegister(MiddleEarth.id("record_command_blocks"));
    /** A player's own switch; absent means on. */
    public static final AttachmentType<Boolean> RECORDS_COMMANDS = AttachmentRegistry.<Boolean>builder()
        .persistent(Codec.BOOL).copyOnDeath().buildAndRegister(MiddleEarth.id("records_command_blocks"));
    /** The same cap /fill has by default, so a clear can't stall the server. */
    static final int MAX_CLEAR = 32768;
    /** At most this many blocks are collected from one /place, so a runaway feature can't grow it without end. */
    static final int MAX_CAPTURED = 1 << 20;
    // set only on the server thread while a /place feature, jigsaw or structure runs
    private static LongOpenHashSet captured;
    private static Thread capturer;
    private static World captureWorld;
    private static final SimpleCommandExceptionType TOO_BIG = new SimpleCommandExceptionType(
        Text.literal("At most " + MAX_CLEAR + " blocks at a time"));

    private PlacedCommands() {
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> registerCommands(dispatcher));
    }

    /** Whether blocks this command source builds should count as player-placed. */
    public static boolean records(ServerCommandSource source) {
        if (!source.getWorld().getGameRules().getValue(RECORD_COMMAND_BLOCKS)) return false;
        return !(source.getEntity() instanceof ServerPlayerEntity player) || !Boolean.FALSE.equals(player.getAttached(RECORDS_COMMANDS));
    }

    /** After /setblock or /fill: blocks of the placed kind count as built, and emptied spots lose their flags. */
    public static void afterFill(ServerCommandSource source, BlockBox box, BlockState placed) {
        Block block = placed.getBlock();
        boolean record = records(source);
        ServerWorld world = source.getWorld();
        for (BlockPos pos : BlockPos.iterate(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ())) {
            BlockState now = world.getBlockState(pos);
            if (now.isAir()) PlacedBlocks.clearAll(world, pos);
            else if (record && now.isOf(block)) PlacedBlocks.mark(world, pos, PlacedBy.PLAYER);
        }
    }

    /** After /clone or /place template: every solid block in the target box counts as built, and emptied spots lose their flags. */
    public static void afterCopy(ServerCommandSource source, ServerWorld world, BlockBox box) {
        boolean record = records(source);
        for (BlockPos pos : BlockPos.iterate(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ())) {
            if (world.getBlockState(pos).isAir()) PlacedBlocks.clearAll(world, pos);
            else if (record) PlacedBlocks.mark(world, pos, PlacedBy.PLAYER);
        }
    }

    /** After /clone: the source spots a move emptied lose their flags. */
    public static void afterCloneSource(ServerWorld world, BlockBox box) {
        for (BlockPos pos : BlockPos.iterate(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()))
            if (world.getBlockState(pos).isAir()) PlacedBlocks.clearAll(world, pos);
    }

    /** Runs a /place feature, jigsaw or structure, then flags (or clears) every block it set in the source's world. */
    public static int capture(ServerCommandSource source, IntSupplier place) {
        if (captured != null) return place.getAsInt();
        LongOpenHashSet set = new LongOpenHashSet();
        captured = set;
        capturer = Thread.currentThread();
        captureWorld = source.getWorld();
        try {
            return place.getAsInt();
        } finally {
            captured = null;
            capturer = null;
            captureWorld = null;
            flagCaptured(source, set);
        }
    }

    public static boolean capturing() {
        return captured != null;
    }

    /** A block was set while capturing; only the capturing thread's sets in the command's world count. */
    public static void onWorldSet(World world, BlockPos pos) {
        LongOpenHashSet set = captured;
        if (set != null && capturer == Thread.currentThread() && world == captureWorld && set.size() < MAX_CAPTURED) set.add(pos.asLong());
    }

    private static void flagCaptured(ServerCommandSource source, LongOpenHashSet set) {
        boolean record = records(source);
        ServerWorld world = source.getWorld();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (LongIterator it = set.iterator(); it.hasNext(); ) {
            pos.set(it.nextLong());
            if (world.getBlockState(pos).isAir()) PlacedBlocks.clearAll(world, pos);
            else if (record) PlacedBlocks.mark(world, pos, PlacedBy.PLAYER);
        }
    }

    /** The box /place template filled, or null if the template isn't there. */
    public static @Nullable BlockBox templateBox(ServerCommandSource source, Identifier id, BlockPos pos, BlockRotation rotation, BlockMirror mirror) {
        Optional<StructureTemplate> template = source.getServer().getStructureTemplateManager().getTemplate(id);
        return template.map(t -> t.calculateBoundingBox(new StructurePlacementData().setRotation(rotation).setMirror(mirror), pos)).orElse(null);
    }

    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("placedblocks")
            .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
            .then(CommandManager.literal("record")
                .executes(context -> showRecord(context.getSource()))
                .then(CommandManager.argument("on", BoolArgumentType.bool())
                    .executes(context -> setRecord(context.getSource(), BoolArgumentType.getBool(context, "on")))))
            .then(CommandManager.literal("clear")
                .then(CommandManager.argument("from", BlockPosArgumentType.blockPos())
                    .then(CommandManager.argument("to", BlockPosArgumentType.blockPos())
                        .executes(PlacedCommands::clearBox))))
            .then(CommandManager.literal("check")
                .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                    .executes(PlacedCommands::check))));
    }

    private static int showRecord(ServerCommandSource source) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        boolean on = !Boolean.FALSE.equals(player.getAttached(RECORDS_COMMANDS));
        source.sendFeedback(() -> recordText(on), false);
        return on ? 1 : 0;
    }

    private static int setRecord(ServerCommandSource source, boolean on) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        if (on) player.removeAttached(RECORDS_COMMANDS);
        else player.setAttached(RECORDS_COMMANDS, false);
        source.sendFeedback(() -> recordText(on), false);
        return 1;
    }

    private static Text recordText(boolean on) {
        return Text.literal(on ? "Your build commands count as player-placed" : "Your build commands don't count as player-placed");
    }

    private static int clearBox(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        BlockBox box = BlockBox.create(BlockPosArgumentType.getLoadedBlockPos(context, "from"), BlockPosArgumentType.getLoadedBlockPos(context, "to"));
        long volume = (long) box.getBlockCountX() * box.getBlockCountY() * box.getBlockCountZ();
        if (volume > MAX_CLEAR) throw TOO_BIG.create();
        ServerWorld world = source.getWorld();
        for (BlockPos pos : BlockPos.iterate(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()))
            PlacedBlocks.clearAll(world, pos);
        source.sendFeedback(() -> Text.literal("Cleared the placed-block flags of " + volume + " blocks"), true);
        return (int) volume;
    }

    private static int check(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        BlockPos pos = BlockPosArgumentType.getLoadedBlockPos(context, "pos");
        PlacedBy by = PlacedBlocks.is(source.getWorld(), pos, PlacedBy.PLAYER) ? PlacedBy.PLAYER
            : PlacedBlocks.is(source.getWorld(), pos, PlacedBy.SETTLEMENT) ? PlacedBy.SETTLEMENT : null;
        String who = by == null ? "natural" : "placed by " + by.name().toLowerCase(Locale.ROOT);
        source.sendFeedback(() -> Text.literal(pos.toShortString() + " is " + who), false);
        return by == null ? 0 : by.ordinal() + 1;
    }
}
