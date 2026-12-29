package net.sevenstars.middleearth.commands.custom;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.sevenstars.middleearth.commands.CommandRegistryME;
import net.sevenstars.middleearth.perf.cpu.CoreBudget;
import net.sevenstars.middleearth.perf.memory.MemoryGovernor;
import net.sevenstars.middleearth.perf.net.NetStats;

/**
 * /middle_earth perf, for game masters: "threads" shows the core budget's permits and health and the heap; "net" shows
 * the packet meter's traffic since its last "net reset".
 */
public final class CommandPerf {
    private CommandPerf() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess access,
                                CommandManager.RegistrationEnvironment environment) {
        dispatcher.register(CommandManager.literal(CommandRegistryME.BASE_COMMAND)
                .then(CommandManager.literal("perf")
                        .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                        .then(CommandManager.literal("threads").executes(context -> {
                            for (String line : CoreBudget.describe()) {
                                context.getSource().sendFeedback(() -> Text.literal(line), false);
                            }
                            String memory = MemoryGovernor.describe();
                            context.getSource().sendFeedback(() -> Text.literal(memory), false);
                            return 1;
                        }))
                        .then(CommandManager.literal("net")
                                .executes(context -> {
                                    for (String line : NetStats.describe()) {
                                        context.getSource().sendFeedback(() -> Text.literal(line), false);
                                    }
                                    return 1;
                                })
                                .then(CommandManager.literal("reset").executes(context -> {
                                    NetStats.reset();
                                    context.getSource().sendFeedback(() -> Text.literal("Packet meter reset"), false);
                                    return 1;
                                })))));
    }
}
