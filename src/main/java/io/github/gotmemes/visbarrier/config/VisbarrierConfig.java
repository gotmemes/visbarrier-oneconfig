package io.github.gotmemes.visbarrier.config;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gotmemes.visbarrier.VisbarrierClient;
import io.github.gotmemes.visbarrier.VisbarrierState;
import io.github.gotmemes.visbarrier.render.BarrierRefresher;
import io.github.gotmemes.visbarrier.util.Messages;
import org.polyfrost.oneconfig.api.config.v1.Config;
import org.polyfrost.oneconfig.api.config.v1.Property;
import org.polyfrost.oneconfig.api.config.v1.Tree;
import org.polyfrost.oneconfig.api.config.v1.annotations.Keybind;
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch;
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindHelper;
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindManager;
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind;

/**
 * OneConfig page: the saved 1.8.9 settings (connected textures, keybind notifications) and the
 * toggle key. Barrier visibility itself is not here: it is runtime-only ({@link VisbarrierState}),
 * so every launch starts hidden.
 */
public final class VisbarrierConfig extends Config {

    public static final String GENERAL = "General";

    @Switch(title = "Connected Textures",
            description = "Join adjacent barriers into one bordered shape instead of outlining every block.",
            category = GENERAL, subcategory = "Rendering")
    public static boolean connectedTextures = true;

    @Switch(title = "Keybind Notifications",
            description = "Show \"Barrier visibility: ON/OFF\" above the hotbar when the toggle key is pressed.",
            category = GENERAL, subcategory = "Notifications")
    public static boolean keybindNotifications = true;

    // SDL3 scancodes since 26.3: always go through InputConstants, never GLFW constants.
    // B is unbound in vanilla 26.3, and was the 1.8.9 default.
    @Keybind(title = "Toggle Barrier Visibility", category = GENERAL, subcategory = "Rendering")
    public static OneConfigKeybind toggleKey = KeybindHelper.builder()
            .key(InputConstants.KEY_B)
            .name("Toggle Barrier Visibility")
            .category(VisbarrierClient.MOD_NAME)
            .action((Runnable) () -> VisbarrierState.toggle(true))
            .register();

    public static final VisbarrierConfig INSTANCE = new VisbarrierConfig();

    private VisbarrierConfig() {
        super(VisbarrierClient.MOD_ID + ".json", null, VisbarrierClient.MOD_NAME, Category.VISUALS);
        // Runs after the field is set (Property.setReferential), from the GUI, the command or a load.
        // Only visible barriers change when CTM flips; hidden ones are not meshed at all.
        addCallback("connectedTextures", (Runnable) BarrierRefresher::requestIfVisible);
    }

    /**
     * The bind was registered (field initializer) while it still held the default key, so
     * OneConfig's hidden vanilla Controls mirror was created on B. Loading the saved key writes it
     * into the bind but not into that mirror, and the first screen Minecraft opens runs OneConfig's
     * reconcile, which sees "mirror == default", resets the bind and saves it. Push the loaded key
     * to the mirror now, before any screen opens (seen on OneConfig 1.9.5).
     */
    @Override
    protected void onInitialized(Tree tree) {
        KeybindManager.refreshMinecraftBinding(toggleKey);
    }

    /** {@code /visbarrier ct}: flips connected textures, saves, and reports. */
    public static void toggleConnectedTextures() {
        boolean now = !connectedTextures;
        if (!setThroughProperty("connectedTextures", now)) {
            connectedTextures = now;
            BarrierRefresher.requestIfVisible();
        }
        INSTANCE.save();
        Messages.toggled(Messages.CONNECTED_TEXTURES, now);
    }

    /** {@code /visbarrier notify}: flips keybind notifications, saves, and reports. */
    public static void toggleKeybindNotifications() {
        boolean now = !keybindNotifications;
        if (!setThroughProperty("keybindNotifications", now)) {
            keybindNotifications = now;
        }
        INSTANCE.save();
        Messages.toggled(Messages.KEYBIND_NOTIFICATIONS, now);
    }

    /** Sets through the property so an open GUI follows and callbacks run; false if not built yet. */
    private static boolean setThroughProperty(String id, boolean value) {
        Tree tree = INSTANCE.getTree();
        Property<?> property = tree != null ? tree.getProp(id) : null;
        if (property == null) {
            return false;
        }
        property.setAs(value);
        return true;
    }
}
