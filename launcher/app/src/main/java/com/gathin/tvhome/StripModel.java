package com.gathin.tvhome;

/**
 * Home widget strip: pages (Now Playing, Weather, Prayer), outer/inner focus, and auto-rotate.
 * JVM-safe so tests never hit android.jar. Left/right stop at the ends. Key codes are the
 * Android values (19–23, 4) so production and tests share one path.
 */
final class StripModel {

    static final int PAGE_NOW_PLAYING = 0, PAGE_WEATHER = 1, PAGE_PRAYER = 2;
    static final int CTRL_PREV = 0, CTRL_PLAY = 1, CTRL_NEXT = 2, CTRL_SEEK = 3;

    static final int KEY_UP = 19, KEY_DOWN = 20, KEY_LEFT = 21, KEY_RIGHT = 22, KEY_OK = 23, KEY_BACK = 4;

    static final int ACT_NONE = 0, ACT_CONSUMED = 1, ACT_SLIDE = 2, ACT_ENTER = 3, ACT_EXIT = 4,
            ACT_PREV = 5, ACT_PLAY = 6, ACT_NEXT = 7, ACT_SEEK = 8, ACT_LEAVE = 9;

    static final long ROTATE_MS = 15_000L, RESUME_MS = 30_000L, SLIDE_MS = 200L, SEEK_STEP_MS = 5_000L;

    boolean playing, weather, prayer;
    boolean focused, inner, manual;
    int index, control, seekDir;
    long nextRotate, resumeAt;
    int consumedDown = -1;
    final SeekBarFocus seek = new SeekBarFocus();

    int pageCount() {
        int n = 0;
        if (playing) n++;
        if (weather) n++;
        if (prayer) n++;
        return n;
    }

    int pageAt(int i) {
        int n = pageCount();
        if (n == 0 || i < 0 || i >= n) return -1;
        int at = 0;
        if (playing) {
            if (at == i) return PAGE_NOW_PLAYING;
            at++;
        }
        if (weather) {
            if (at == i) return PAGE_WEATHER;
            at++;
        }
        if (prayer && at == i) return PAGE_PRAYER;
        return -1;
    }

    int page() {
        clamp();
        return pageAt(index);
    }

    void clamp() {
        int n = pageCount();
        if (n == 0) {
            index = 0;
            dropInner();
            return;
        }
        if (index < 0) index = 0;
        if (index >= n) index = n - 1;
    }

    /** Playback started or stopped. {@code now} is elapsed millis for resume/rotate clocks. */
    void setPlaying(boolean on, long now) {
        if (playing == on) return;
        if (on) {
            playing = true;
            if (!(focused && manual)) {
                index = 0;
                inner = false;
            } else {
                index++;
            }
        } else {
            boolean onNp = playing && index == 0;
            playing = false;
            dropInner();
            manual = false;
            resumeAt = 0;
            if (onNp) index = 0;
            else if (index > 0) index--;
            if (focused) nextRotate = 0;
            else nextRotate = now + ROTATE_MS;
        }
        clamp();
    }

    void setWeather(boolean on) {
        weather = on;
        clamp();
    }

    void setPrayer(boolean on) {
        prayer = on;
        clamp();
    }

    void setFocused(boolean on, long now) {
        if (focused == on) return;
        focused = on;
        if (on) {
            nextRotate = 0;
            resumeAt = 0;
        } else {
            dropInner();
            resumeAt = now + RESUME_MS;
            nextRotate = 0;
        }
    }

    /** Advance auto-rotate. No-op while focused, during the 30 s resume wait, or while Now Playing is the default. */
    boolean tick(long now) {
        clamp();
        if (pageCount() == 0 || focused) return false;
        if (resumeAt > 0) {
            if (now < resumeAt) return false;
            resumeAt = 0;
            manual = false;
            if (playing) {
                index = 0;
                nextRotate = 0;
                return true;
            }
            nextRotate = now + ROTATE_MS;
            return false;
        }
        if (playing && !manual) return false;
        int n = pageCount();
        if (n < 2) return false;
        if (nextRotate == 0) {
            nextRotate = now + ROTATE_MS;
            return false;
        }
        if (now < nextRotate) return false;
        int start = index;
        do {
            index = (index + 1) % n;
            if (pageAt(index) != PAGE_NOW_PLAYING) break;
        } while (index != start);
        nextRotate = now + ROTATE_MS;
        return index != start;
    }

    int onKey(int key, boolean down) {
        if (!down) {
            if (consumedDown == key) {
                consumedDown = -1;
                return ACT_CONSUMED;
            }
            return ACT_NONE;
        }
        consumedDown = -1;
        if (pageCount() == 0) return ACT_NONE;
        switch (key) {
            case KEY_LEFT:
            case KEY_RIGHT:
                consumedDown = key;
                return inner ? innerHorizontal(key == KEY_RIGHT ? 1 : -1) : slide(key == KEY_RIGHT ? 1 : -1);
            case KEY_OK:
                consumedDown = key;
                return ok();
            case KEY_BACK:
                if (!inner) return ACT_NONE;
                consumedDown = key;
                if (seek.scrub) {
                    seek.onKey(KEY_BACK, true);
                    return ACT_CONSUMED;
                }
                dropInner();
                return ACT_EXIT;
            case KEY_UP:
            case KEY_DOWN:
                if (!inner) return ACT_LEAVE;
                consumedDown = key;
                dropInner();
                return ACT_EXIT;
            default:
                return ACT_NONE;
        }
    }

    private int slide(int dir) {
        int n = pageCount();
        int next = index + dir;
        if (next >= 0 && next < n) {
            index = next;
            manual = true;
            dropInner();
            return ACT_SLIDE;
        }
        return ACT_CONSUMED;
    }

    private int innerHorizontal(int dir) {
        if (page() != PAGE_NOW_PLAYING) {
            dropInner();
            return slide(dir);
        }
        if (control == CTRL_SEEK) {
            int act = seek.onKey(dir > 0 ? KEY_RIGHT : KEY_LEFT, true);
            if (act == SeekBarFocus.SEEK_LEFT || act == SeekBarFocus.SEEK_RIGHT) {
                seekDir = dir;
                return ACT_SEEK;
            }
        }
        int next = control + dir;
        if (next < 0 || next > CTRL_SEEK) return ACT_CONSUMED;
        control = next;
        if (control != CTRL_SEEK) seek.reset();
        return ACT_CONSUMED;
    }

    private int ok() {
        if (page() != PAGE_NOW_PLAYING) return ACT_CONSUMED;
        if (!inner) {
            inner = true;
            control = CTRL_PLAY;
            seek.reset();
            return ACT_ENTER;
        }
        if (control == CTRL_SEEK) {
            seek.onKey(KEY_OK, true);
            return ACT_CONSUMED;
        }
        if (control == CTRL_PREV) return ACT_PREV;
        if (control == CTRL_NEXT) return ACT_NEXT;
        return ACT_PLAY;
    }

    private void dropInner() {
        inner = false;
        seek.reset();
    }

    /** Position after one ±5 s scrub, clamped to {@code 0..duration} (duration 0 keeps 0). */
    static long seekTo(long position, long duration, int dir) {
        if (duration < 0) duration = 0;
        if (position < 0) position = 0;
        long t = position + (long) dir * SEEK_STEP_MS;
        if (t < 0) t = 0;
        if (t > duration) t = duration;
        return t;
    }
}
