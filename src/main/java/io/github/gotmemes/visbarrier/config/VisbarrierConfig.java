package io.github.gotmemes.visbarrier.config;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gotmemes.visbarrier.VisbarrierClient;
import io.github.gotmemes.visbarrier.VisbarrierState;
import io.github.gotmemes.visbarrier.util.Messages;
import org.polyfrost.oneconfig.api.config.v1.Config;
import org.polyfrost.oneconfig.api.config.v1.Property;
import org.polyfrost.oneconfig.api.config.v1.Tree;
import org.polyfrost.oneconfig.api.config.v1.annotations.Keybind;
import org.polyfrost.oneconfig.api.config.v1.annotations.MasterToggle;
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch;
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindHelper;
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindManager;
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind;

/**
 * OneConfig page: the saved settings and the toggle key. Barrier visibility itself is not here: it
 * is runtime-only ({@link VisbarrierState}), so every launch starts hidden.
 */
public final class VisbarrierConfig extends Config {

  public static final String GENERAL = "General";

  @MasterToggle public static boolean enabled = true;

  @Switch(
      title = "Hide Barrier Particles",
      description = "Hide the barrier marker particles while barriers are visible.",
      category = GENERAL,
      subcategory = "Rendering")
  public static boolean hideParticles = true;

  @Switch(
      title = "Keybind Notifications",
      description =
          "Show \"Barrier Visibility: ON/OFF\" above the hotbar when the toggle key is pressed.",
      category = GENERAL,
      subcategory = "Notifications")
  public static boolean keybindNotifications = true;

  // SDL3 scancodes since 26.3: always go through InputConstants, never GLFW constants.
  @Keybind(title = "Toggle Barrier Visibility", category = GENERAL, subcategory = "Rendering")
  public static OneConfigKeybind toggleKey =
      KeybindHelper.builder()
          .key(InputConstants.KEY_GRAVE)
          .name("Toggle Barrier Visibility")
          .category(VisbarrierClient.MOD_NAME)
          .action((Runnable) () -> VisbarrierState.toggle(true))
          .register();

  public static final VisbarrierConfig INSTANCE = new VisbarrierConfig();

  private VisbarrierConfig() {
    super(VisbarrierClient.MOD_ID + ".json", null, VisbarrierClient.MOD_NAME, Category.VISUALS);
    addCallback(
        "enabled",
        (Runnable)
            () -> {
              if (!enabled) {
                VisbarrierState.setVisible(false);
              }
            });
  }

  /**
   * The bind was registered (field initializer) while it still held the default key, so OneConfig's
   * hidden vanilla Controls mirror was created on the default key. Loading the saved key writes it
   * into the bind but not into that mirror, and the first screen Minecraft opens runs OneConfig's
   * reconcile, which sees "mirror == default", resets the bind and saves it. Push the loaded key to
   * the mirror now, before any screen opens (seen on OneConfig 1.9.5).
   */
  @Override
  protected void onInitialized(Tree tree) {
    KeybindManager.refreshMinecraftBinding(toggleKey);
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
