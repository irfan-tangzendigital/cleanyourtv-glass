package com.gathin.tvhome;

/**
 * HOME-hold decision for the Control Center, so JVM tests need no Handler or KeyEvent.
 *
 * <p>A short press whose up is processed late (slow main thread) must not open the panel: the
 * timer re-checks {@code held} and elapsed time, and a short up always wins even if the timer
 * already fired in the same frame.
 */
final class HomeHold {

    static final long HOLD_MS = 500;

    private boolean held;
    private long downTime;
    /** The timer already opened the panel for this press (a race with a short up). */
    private boolean opened;

    void onDown(long downTime) {
        held = true;
        this.downTime = downTime;
        opened = false;
    }

    void onUp() {
        held = false;
    }

    void onCancel() {
        held = false;
    }

    void onUnbind() {
        held = false;
        downTime = 0;
        opened = false;
    }

    boolean held() {
        return held;
    }

    boolean opened() {
        return opened;
    }

    /**
     * Timer callback. Open only if the key is still down, enough time has passed, and Glass is
     * not in front (a long HOME while Glass is showing goes to launcherx). Never closes a panel.
     */
    boolean shouldOpen(long now, boolean glassInFront, long holdMs) {
        if (!held || glassInFront) return false;
        if (now - downTime < holdMs) return false;
        opened = true;
        return true;
    }

    /** Short HOME up: never keep the panel, even if {@link #shouldOpen} already returned true. */
    boolean shouldDismissOnUp(boolean shortPress) {
        return shortPress;
    }
}
