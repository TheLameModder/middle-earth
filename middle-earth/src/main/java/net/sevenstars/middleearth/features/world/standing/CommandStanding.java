package net.sevenstars.middleearth.features.world.standing;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.command.argument.UuidArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.commands.CommandRegistryME;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.world.settlement.SettlementRecord;
import net.sevenstars.middleearth.features.world.settlement.Settlements;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.middleearth.resources.datas.factions.Faction;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/**
 * Operator commands for standing: /middle_earth standing get|set|add <player> faction <id> | settlement <id> | npc
 * <entity>, plus familiarity <player> <npc> <0-100> and reset <player>. Values are shown values, -2500 to +2500.
 */
public final class CommandStanding {
    private enum Op { GET, SET, ADD }

    /** One layer as a command names it: the faction whose row applies, and the settlement or NPC key. */
    private record Target(Faction faction, Standing.Layer layer, @Nullable UUID key, String label) {}

    private interface TargetReader {
        @Nullable Target read(CommandContext<ServerCommandSource> context) throws CommandSyntaxException;
    }

    private CommandStanding() {}

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess access, CommandManager.RegistrationEnvironment environment) {
        dispatcher.register(literal(CommandRegistryME.BASE_COMMAND)
                .then(literal("standing")
                        .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                        .then(literal("get").then(targets(Op.GET)))
                        .then(literal("set").then(targets(Op.SET)))
                        .then(literal("add").then(targets(Op.ADD)))
                        .then(literal("familiarity").then(argument("player", EntityArgumentType.player())
                                .then(argument("npc", EntityArgumentType.entity())
                                        .then(argument("value", IntegerArgumentType.integer(0, StandingTiers.FAMILIARITY_MAX))
                                                .executes(CommandStanding::familiarity)))))
                        .then(literal("reset").then(argument("player", EntityArgumentType.player())
                                .executes(CommandStanding::reset)))));
    }

    private static RequiredArgumentBuilder<ServerCommandSource, ?> targets(Op op) {
        return argument("player", EntityArgumentType.player())
                .then(branch(op, "faction", argument("faction", IdentifierArgumentType.identifier())
                        .suggests((context, builder) -> CommandSource.suggestIdentifiers(
                                context.getSource().getRegistryManager().getOrThrow(DynamicRegistriesME.FACTION).getIds(), builder)),
                        CommandStanding::faction))
                .then(branch(op, "settlement", argument("settlement", UuidArgumentType.uuid()), CommandStanding::settlement))
                .then(branch(op, "npc", argument("npc", EntityArgumentType.entity()), CommandStanding::npc));
    }

    /** literal(name) then the key argument, which runs at once for get and takes a value for set and add. */
    private static ArgumentBuilder<ServerCommandSource, ?> branch(Op op, String name, RequiredArgumentBuilder<ServerCommandSource, ?> key, TargetReader reader) {
        if (op == Op.GET)
            key.executes(context -> run(context, op, reader));
        else
            key.then(argument("value", IntegerArgumentType.integer(-2 * StandingTier.MAX, 2 * StandingTier.MAX))
                    .executes(context -> run(context, op, reader)));
        return literal(name).then(key);
    }

    private static int run(CommandContext<ServerCommandSource> context, Op op, TargetReader reader) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        ServerPlayerEntity player = EntityArgumentType.getPlayer(context, "player");
        Target target = reader.read(context);
        if (target == null)
            return 0;
        ServerWorld world = player.getEntityWorld();
        if (op == Op.SET)
            Standing.set(player, target.faction(), target.layer(), target.key(), IntegerArgumentType.getInteger(context, "value"));
        else if (op == Op.ADD)
            Standing.change(player, target.faction(), target.layer(), target.key(), IntegerArgumentType.getInteger(context, "value"));
        int shown = Standing.shown(world, player, target.faction(), target.layer(), target.key());
        source.sendFeedback(() -> Text.literal("%s with %s: %d (%s), row %s".formatted(player.getNameForScoreboard(), target.label(),
                shown, StandingTier.of(shown).name().toLowerCase(Locale.ROOT),
                Standing.kind(world, target.faction(), player).name().toLowerCase(Locale.ROOT))), op != Op.GET);
        return shown;
    }

    private static @Nullable Target faction(CommandContext<ServerCommandSource> context) {
        Identifier id = IdentifierArgumentType.getIdentifier(context, "faction");
        Faction faction = context.getSource().getRegistryManager().getOrThrow(DynamicRegistriesME.FACTION).get(id);
        if (faction == null) {
            context.getSource().sendError(Text.literal("No faction " + id + "."));
            return null;
        }
        return new Target(faction, Standing.Layer.FACTION, null, id.toString());
    }

    private static @Nullable Target settlement(CommandContext<ServerCommandSource> context) {
        UUID id = UuidArgumentType.getUuid(context, "settlement");
        ServerWorld world = context.getSource().getWorld();
        SettlementRecord record = Settlements.get(world, id);
        Faction faction = record == null ? null : world.getRegistryManager().getOrThrow(DynamicRegistriesME.FACTION).get(record.faction());
        if (faction == null) {
            context.getSource().sendError(Text.literal("No settlement " + id + " with a known faction in this world."));
            return null;
        }
        return new Target(faction, Standing.Layer.SETTLEMENT, id, "settlement " + id);
    }

    private static @Nullable Target npc(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        Entity entity = EntityArgumentType.getEntity(context, "npc");
        if (!(entity instanceof NpcEntity npc) || npc.getFaction() == null) {
            context.getSource().sendError(Text.literal("Name an NPC that belongs to a faction."));
            return null;
        }
        return new Target(npc.getFaction(), Standing.Layer.PERSONAL, npc.getUuid(), npc.getName().getString());
    }

    private static int familiarity(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = EntityArgumentType.getPlayer(context, "player");
        Entity npc = EntityArgumentType.getEntity(context, "npc");
        int value = IntegerArgumentType.getInteger(context, "value");
        Standing.setFamiliarity(player, npc.getUuid(), value);
        context.getSource().sendFeedback(() -> Text.literal("%s's familiarity with %s: %d".formatted(
                npc.getName().getString(), player.getNameForScoreboard(), value)), true);
        return value;
    }

    private static int reset(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = EntityArgumentType.getPlayer(context, "player");
        Standing.reset(player);
        context.getSource().sendFeedback(() -> Text.literal("Cleared all standing earned by " + player.getNameForScoreboard() + "."), true);
        return 1;
    }
}
