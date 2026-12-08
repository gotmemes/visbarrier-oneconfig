package io.github.gotmemes.visbarrier;

import io.github.gotmemes.visbarrier.command.VisbarrierCommand;
import io.github.gotmemes.visbarrier.config.VisbarrierConfig;
import io.github.gotmemes.visbarrier.ctm.BarrierModelPlugin;
import io.github.gotmemes.visbarrier.render.BarrierRefresher;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint. Barrier rendering is {@link io.github.gotmemes.visbarrier.mixin.BarrierBlockMixin}
 * (render shape and face culling) plus the CTM model ({@link BarrierModelPlugin}); toggling re-meshes
 * only the barrier sections ({@link BarrierRefresher}).
 */
public final class VisbarrierClient implements ClientModInitializer {
    public static final String MOD_ID = "visbarrier";
    public static final String MOD_NAME = "Visbarrier";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    @Override
    public void onInitializeClient() {
        // Forces OneConfig's queued initialisation now so the saved settings are loaded before the
        // first frame, and the keybind is live in the title screen's first world.
        VisbarrierConfig.INSTANCE.preload();

        BarrierModelPlugin.register();
        ClientTickEvents.END_CLIENT_TICK.register(BarrierRefresher::tick);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                VisbarrierCommand.register(dispatcher));

        LOGGER.info("Visbarrier initialised (connectedTextures={}, keybindNotifications={})",
                VisbarrierConfig.connectedTextures, VisbarrierConfig.keybindNotifications);
    }
}
