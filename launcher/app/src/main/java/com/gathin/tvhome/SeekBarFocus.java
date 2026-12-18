package com.gathin.tvhome;

/**
 * D-pad for a now-playing seek bar. While the bar is merely focused, Left/Right move focus
 * (they must not seek). OK enters scrub; in scrub, Left/Right seek and OK or Back leave scrub
 * without leaving the host. Key codes match Android (21–23, 4, 66, 111) so production and tests
 * share one path. Holding a direction repeats because Android sends another ACTION_DOWN.
 */
final class SeekBarFocus {

    static final int KEY_LEFT = 21, KEY_RIGHT = 22, KEY_OK = 23, KEY_BACK = 4;
    static final int KEY_ENTER = 66, KEY_NUMPAD_ENTER = 160, KEY_ESCAPE = 111;

    static final int PASS = 0, CONSUME = 1, SEEK_LEFT = 2, SEEK_RIGHT = 3,
            MOVE_LEFT = 4, MOVE_RIGHT = 5, ENTER_SCRUB = 6, EXIT_SCRUB = 7;

    boolean scrub;

    int onKey(int key, boolean down) {
        if (key == KEY_ENTER || key == KEY_NUMPAD_ENTER) key = KEY_OK;
        if (key == KEY_ESCAPE) key = KEY_BACK;
        switch (key) {
            case KEY_LEFT:
            case KEY_RIGHT:
                if (scrub) {
                    if (!down) return CONSUME;
                    return key == KEY_RIGHT ? SEEK_RIGHT : SEEK_LEFT;
                }
                return key == KEY_RIGHT ? MOVE_RIGHT : MOVE_LEFT;
            case KEY_OK:
                if (!down) return CONSUME;
                if (scrub) {
                    scrub = false;
                    return EXIT_SCRUB;
                }
                scrub = true;
                return ENTER_SCRUB;
            case KEY_BACK:
                if (!scrub) return PASS;
                if (down) {
                    scrub = false;
                    return EXIT_SCRUB;
                }
                return CONSUME;
            default:
                return PASS;
        }
    }

    void reset() {
        scrub = false;
    }
}
