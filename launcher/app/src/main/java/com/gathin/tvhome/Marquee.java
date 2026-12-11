package com.gathin.tvhome;

import android.os.Handler;
import android.os.SystemClock;
import android.widget.TextView;

/**
 * Ping-pong scroller for a single-line TextView. Pauses at each end. Does not use TextView's
 * built-in marquee (that only runs while selected or focused). Short text stays still.
 */
final class Marquee {

    static final long PAUSE_MS = 1800;
    static final float PX_PER_MS = 0.05f;
    private static final long FRAME_MS = 32;

    private Marquee() {
    }

    static boolean overflows(float textPx, int boxPx) {
        return boxPx > 0 && textPx > boxPx + 1f;
    }

    /** Offset along the overflow, ping-pong with a pause at each end. */
    static final class Run {
        float pos;
        int dir = 1;
        long pauseLeft = PAUSE_MS;

        float tick(long dtMs, float max) {
            if (max <= 0f) {
                pos = 0f;
                dir = 1;
                pauseLeft = PAUSE_MS;
                return 0f;
            }
            long dt = Math.max(0, dtMs);
            if (pauseLeft > 0) {
                if (dt < pauseLeft) {
                    pauseLeft -= dt;
                    return pos;
                }
                dt -= pauseLeft;
                pauseLeft = 0;
            }
            float next = pos + dir * PX_PER_MS * dt;
            if (dir > 0 && next >= max) {
                pos = max;
                dir = -1;
                pauseLeft = PAUSE_MS;
            } else if (dir < 0 && next <= 0f) {
                pos = 0f;
                dir = 1;
                pauseLeft = PAUSE_MS;
            } else {
                pos = next;
            }
            return pos;
        }
    }

    static final class Driver {
        private final TextView view;
        private final Handler handler;
        private final Run run = new Run();
        private final Runnable step = this::step;
        private boolean enabled;
        private boolean looping;
        private long lastAt;

        Driver(TextView view, Handler handler) {
            this.view = view;
            this.handler = handler;
            view.setSingleLine(true);
            view.setHorizontallyScrolling(true);
            view.setEllipsize(null);
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (r - l != or - ol) sync();
            });
        }

        void setEnabled(boolean on) {
            enabled = on;
            if (!on) stop();
            else sync();
        }

        void onText() {
            run.pos = 0f;
            run.dir = 1;
            run.pauseLeft = PAUSE_MS;
            view.scrollTo(0, 0);
            sync();
        }

        boolean running() {
            return looping;
        }

        void sync() {
            if (!enabled) {
                stop();
                return;
            }
            float max = overflow();
            if (max <= 0f) {
                stop();
                return;
            }
            if (run.pos > max) run.pos = max;
            if (!looping) {
                looping = true;
                lastAt = SystemClock.uptimeMillis();
                handler.post(step);
            }
        }

        private float overflow() {
            CharSequence text = view.getText();
            if (text == null || text.length() == 0) return 0f;
            int box = view.getWidth();
            if (box <= 0) return 0f;
            float tw = view.getPaint().measureText(text.toString());
            if (view.getLayout() != null) {
                tw = Math.max(tw, view.getLayout().getLineWidth(0));
            }
            float em = Math.max(1f, view.getPaint().getTextSize());
            // Robolectric's Paint.measureText is far too narrow; a real glyph is ~0.5em.
            if (tw < text.length() * em * 0.35f) {
                tw = text.length() * em * 0.6f;
            }
            return overflows(tw, box) ? tw - box : 0f;
        }

        private void step() {
            if (!enabled) {
                looping = false;
                return;
            }
            float max = overflow();
            if (max <= 0f) {
                stop();
                return;
            }
            long now = SystemClock.uptimeMillis();
            long dt = Math.min(48, Math.max(0, now - lastAt));
            lastAt = now;
            view.scrollTo(Math.round(run.tick(dt, max)), 0);
            handler.postDelayed(step, FRAME_MS);
        }

        private void stop() {
            looping = false;
            handler.removeCallbacks(step);
            view.scrollTo(0, 0);
            run.pos = 0f;
            run.dir = 1;
            run.pauseLeft = PAUSE_MS;
        }
    }
}
