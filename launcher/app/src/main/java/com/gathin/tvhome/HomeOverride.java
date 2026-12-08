package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;

/**
 * How a short HOME becomes Glass while launcherx stays the system home.
 *
 * <p>When Glass is already in front, consume both the down and the up so the activity never sees
 * HOME as a click on Settings or Control Center. That start is a reset (close panels, first tile),
 * never a sidebar. When another app is in front, down still passes (fail-open) and up is consumed
 * only after MainActivity has started; a failed start, a long press, or a canceled press must pass
 * through so launcherx still gets Home and the remote is never bricked.
 */
final class HomeOverride {

    /** KeyEvent.ACTION_DOWN / ACTION_UP, so JVM tests need no android.view.KeyEvent. */
    static final int ACTION_DOWN = 0;
    static final int ACTION_UP = 1;

    /** Long press, canceled, or startActivity threw: leave HOME for launcherx. */
    static final int PASS = 0;
    /** Another app is in front: bring Glass forward. */
    static final int BRING_TO_FRONT = 1;
    /** Glass is already in front: close overlays, scroll to the top, focus the first tile. */
    static final int RESET = 2;

    /** Marks the start intent as a Home press so {@link MainActivity#onNewIntent} can reset. */
    static final String EXTRA_HOME = "home";

    private HomeOverride() {
    }

    /**
     * True on a short HOME up that is not canceled. Down, repeats, a long press and a canceled up
     * must not launch.
     */
    static boolean shouldLaunch(int action, boolean canceled, long downTime, long eventTime,
                                long longPressTimeout) {
        return action == ACTION_UP && !canceled
                && HomeKeyService.isShortPress(downTime, eventTime, longPressTimeout);
    }

    /**
     * What a short HOME should do. {@code glassInFront} is {@link MainActivity#inFront}. A long
     * press never reaches this ({@link #shouldLaunch} is false). Never opens Control Center or
     * Settings.
     */
    static int decision(boolean shouldLaunch, boolean glassInFront) {
        if (!shouldLaunch) return PASS;
        return glassInFront ? RESET : BRING_TO_FRONT;
    }

    /** A failed startActivity always passes through. */
    static int withLaunch(int decision, boolean launched) {
        return launched ? decision : PASS;
    }

    /**
     * Consume HOME down when Glass is already in front, including repeats, so the activity never
     * sees the key. When another app is in front, down must pass (fail-open).
     */
    static boolean consumeDown(boolean glassInFront) {
        return glassInFront;
    }

    /**
     * Consume HOME up. Glass in front: always, matching {@link #consumeDown} (accessibility
     * symmetry). Another app in front: only after a successful start.
     */
    static boolean consumeUp(boolean glassInFront, boolean launched) {
        return glassInFront || launched;
    }

    /** Consume HOME only when Glass was started. A failed start must pass through. */
    static boolean consume(boolean launched) {
        return launched;
    }

    static boolean consume(int decision) {
        return decision != PASS;
    }

    /** Short HOME never opens the Control Center or a settings sidebar. */
    static boolean opensSidebar(int decision) {
        return false;
    }

    /**
     * Reset from a row below the dock still does not open Control Center or Settings. The service
     * consumes down and up; the activity swallows any leaked HOME.
     */
    static boolean opensSidebarFromLowerRow() {
        return false;
    }

    /**
     * MainActivity ignores KEYCODE_HOME entirely. A leaked down or up must not click Settings,
     * Control Center, or the top-menu gear.
     */
    static boolean swallowHomeInActivity() {
        return true;
    }

    /**
     * Bring Glass to the front. Returns false if startActivity throws, so the caller can pass HOME
     * through. NEW_TASK for a non-activity context; CLEAR_TOP and REORDER_TO_FRONT for an existing task.
     */
    static boolean startGlass(Context ctx) {
        return startGlass(ctx, false);
    }

    /**
     * @param fromHomeKey add CATEGORY_HOME so {@link MainActivity#onNewIntent} resets Home instead of
     *                    ignoring the intent (an explicit class-only start has no category).
     */
    static boolean startGlass(Context ctx, boolean fromHomeKey) {
        try {
            Intent intent = new Intent(ctx, MainActivity.class)
                    .setAction(Intent.ACTION_MAIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            if (fromHomeKey) {
                intent.addCategory(Intent.CATEGORY_HOME);
                intent.putExtra(EXTRA_HOME, true);
            }
            ctx.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean isHomePress(Intent intent) {
        return intent != null && (intent.hasCategory(Intent.CATEGORY_HOME)
                || intent.getBooleanExtra(EXTRA_HOME, false));
    }
}
