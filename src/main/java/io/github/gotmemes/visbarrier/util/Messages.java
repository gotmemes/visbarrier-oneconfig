package io.github.gotmemes.visbarrier.util;

import io.github.gotmemes.visbarrier.VisbarrierClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Client-side messages. Components and {@link ChatFormatting}, never {@code §} strings. */
public final class Messages {

  public static final String BARRIER_VISIBILITY = "message.visbarrier.barriervisibility";
  public static final String CONNECTED_TEXTURES = "message.visbarrier.connectedtextures";
  public static final String KEYBIND_NOTIFICATIONS = "message.visbarrier.keybindnotifications";

  private Messages() {}

  public static MutableComponent prefixed(Component message) {
    return Component.literal("[" + VisbarrierClient.MOD_NAME + "] ")
        .withStyle(ChatFormatting.GRAY)
        .append(message);
  }

  /** {@code [Visbarrier] <label>: ON/OFF} on the action bar, gray with a green ON or red OFF. */
  public static void toggled(String labelKey, boolean on) {
    overlay(
        prefixed(
            Component.translatable(labelKey)
                .append(": ")
                .withStyle(ChatFormatting.GRAY)
                .append(
                    on
                        ? Component.translatable("message.visbarrier.on")
                            .withStyle(ChatFormatting.GREEN)
                        : Component.translatable("message.visbarrier.off")
                            .withStyle(ChatFormatting.RED))));
  }

  /** Action-bar message, or a log line when there is no world yet (title screen, early init). */
  public static void overlay(Component message) {
    Minecraft minecraft = Minecraft.getInstance();
    if (minecraft == null || minecraft.player == null) {
      VisbarrierClient.LOGGER.info(message.getString());
      return;
    }
    minecraft.gui.hud.setOverlayMessage(message, false);
  }
}
