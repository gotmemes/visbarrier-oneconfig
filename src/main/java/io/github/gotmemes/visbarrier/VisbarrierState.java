package io.github.gotmemes.visbarrier;

import io.github.gotmemes.visbarrier.config.VisbarrierConfig;
import io.github.gotmemes.visbarrier.render.BarrierRefresher;
import io.github.gotmemes.visbarrier.util.Messages;

/**
 * Whether barriers are shown. Runtime-only, as in 1.8.9: every launch starts with barriers hidden,
 * so you never join a server with them already showing.
 */
public final class VisbarrierState {

    // Written on the client thread, read by the chunk compile workers.
    private static volatile boolean barriersVisible = false;

    private VisbarrierState() {
    }

    public static boolean barriersVisible() {
        return barriersVisible;
    }

    /**
     * Flips visibility and re-meshes the barrier sections. From the key, the action-bar message
     * obeys the "Keybind Notifications" switch; from the command it always shows.
     */
    public static void toggle(boolean fromKey) {
        setVisible(!barriersVisible);
        if (!fromKey || VisbarrierConfig.keybindNotifications) {
            Messages.toggled(Messages.BARRIER_VISIBILITY, barriersVisible);
        }
    }

    /** Sets visibility without a message; re-meshes only if it changed. */
    public static void setVisible(boolean visible) {
        if (barriersVisible != visible) {
            barriersVisible = visible;
            BarrierRefresher.request();
        }
    }
}
