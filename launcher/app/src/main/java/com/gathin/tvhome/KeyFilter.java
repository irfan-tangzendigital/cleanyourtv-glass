package com.gathin.tvhome;

/**
 * Keys an accessibility helper must never swallow. Android keycodes (so JVM tests need no KeyEvent).
 * DPAD, BACK, ENTER and a short HOME have to reach the focused app; InputKeyService only owns long-press
 * HOME (Control Center, observed, not consumed) and mapped buttons such as YouTube.
 */
final class KeyFilter {

    static final int HOME = 3;
    static final int BACK = 4;
    static final int DPAD_UP = 19;
    static final int DPAD_DOWN = 20;
    static final int DPAD_LEFT = 21;
    static final int DPAD_RIGHT = 22;
    static final int DPAD_CENTER = 23;
    static final int ENTER = 66;
    static final int NUMPAD_ENTER = 160;

    private KeyFilter() {
    }

    /** True for keys that must always be passed through, including short HOME. */
    static boolean passthrough(int keyCode) {
        switch (keyCode) {
            case HOME:
            case BACK:
            case DPAD_UP:
            case DPAD_DOWN:
            case DPAD_LEFT:
            case DPAD_RIGHT:
            case DPAD_CENTER:
            case ENTER:
            case NUMPAD_ENTER:
                return true;
            default:
                return false;
        }
    }

    /**
     * Whether {@code onKeyEvent} may return true. Navigation keys never, even if {@code owned} (a mapped
     * app_keys entry, an input key, volume). Owned non-navigation keys (YouTube button, TV Input) may.
     */
    static boolean consume(int keyCode, boolean owned) {
        return owned && !passthrough(keyCode);
    }

    /** {@code onKeyEvent} returns this when a handler throws, so the key still reaches the app. */
    static boolean consumeOnError() {
        return false;
    }
}
