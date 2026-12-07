package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;

/**
 * How a short HOME becomes Glass while launcherx stays the system home. Consume the key only after
 * MainActivity has started; a failed start, a long press, or a canceled press must pass through so
 * launcherx still gets Home and the remote is never bricked.
 */
final class HomeOverride {

    /** KeyEvent.ACTION_DOWN / ACTION_UP, so JVM tests need no android.view.KeyEvent. */
    static final int ACTION_DOWN = 0;
    static final int ACTION_UP = 1;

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

    /** Consume HOME only when Glass was started. A failed start must pass through. */
    static boolean consume(boolean launched) {
        return launched;
    }

    /**
     * Bring Glass to the front. Returns false if startActivity throws, so the caller can pass HOME
     * through. NEW_TASK for a non-activity context; CLEAR_TOP and REORDER_TO_FRONT for an existing task.
     */
    static boolean startGlass(Context ctx) {
        try {
            ctx.startActivity(new Intent(ctx, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
