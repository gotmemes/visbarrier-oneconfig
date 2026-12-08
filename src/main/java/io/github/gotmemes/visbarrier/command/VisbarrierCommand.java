package io.github.gotmemes.visbarrier.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import io.github.gotmemes.visbarrier.VisbarrierState;
import io.github.gotmemes.visbarrier.config.VisbarrierConfig;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import org.polyfrost.oneconfig.api.ui.v1.OneConfigUI;
import org.polyfrost.oneconfig.api.ui.v1.page.ModConfigTarget;

/**
 * {@code /visbarrier} toggles barrier visibility; {@code connect} / {@code ct} and {@code notify} /
 * {@code n} are the 1.8.9 subcommands; {@code config} opens the OneConfig page.
 *
 * <p>Requires {@link FabricClientCommandSource#attended()} (26.2+): without it a server could send a
 * clickable chat component that runs {@code /visbarrier} without the user seeing it.</p>
 */
public final class VisbarrierCommand {

    private VisbarrierCommand() {
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        Command<FabricClientCommandSource> connect = ctx -> {
            VisbarrierConfig.toggleConnectedTextures();
            return 1;
        };
        Command<FabricClientCommandSource> notify = ctx -> {
            VisbarrierConfig.toggleKeybindNotifications();
            return 1;
        };
        dispatcher.register(ClientCommands.literal("visbarrier")
                .requires(FabricClientCommandSource::attended)
                .executes(ctx -> {
                    VisbarrierState.toggle(false);
                    return 1;
                })
                .then(ClientCommands.literal("connect").executes(connect))
                .then(ClientCommands.literal("ct").executes(connect))
                .then(ClientCommands.literal("notify").executes(notify))
                .then(ClientCommands.literal("n").executes(notify))
                .then(ClientCommands.literal("config").executes(ctx -> {
                    openConfig(ctx.getSource().getClient());
                    return 1;
                })));
    }

    /**
     * Deferred to the next tick: the chat screen that ran the command closes after it returns and
     * would otherwise replace the screen we open.
     */
    private static void openConfig(Minecraft minecraft) {
        minecraft.schedule(() -> OneConfigUI.open(new ModConfigTarget(VisbarrierConfig.INSTANCE.id, null)));
    }
}
