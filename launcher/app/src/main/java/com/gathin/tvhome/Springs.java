package com.gathin.tvhome;

import android.util.AndroidRuntimeException;
import android.util.Log;

import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * Starts a {@link SpringAnimation} only with a finite final position, and never while reduced_motion
 * is on (that path sets the view to the end value). Replacing a running spring with
 * {@code new SpringForce()} (no position) is the Android 11 crash: the next Choreographer frame
 * hits {@link SpringForce} before {@link SpringAnimation#animateToFinalPosition} can apply a pending
 * target.
 */
final class Springs {

    static final String TAG = "Springs";

    interface Reporter {
        void failed(Throwable t);
    }

    /** Tests replace this; {@link Log} is not usable from the JVM unit tests. */
    static Reporter reporter = t -> Log.w(TAG, "spring failed; jumping to the end value", t);

    private Springs() {
    }

    /**
     * True when {@code value} is a usable spring rest. An unset {@link SpringForce} reports
     * Infinity ({@code (float) Double.MAX_VALUE}) from {@link SpringForce#getFinalPosition()}.
     */
    static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value) && Math.abs(value) < Float.MAX_VALUE;
    }

    static void stop(SpringAnimation anim) {
        if (anim == null || !anim.isRunning()) return;
        try {
            anim.cancel();
        } catch (AndroidRuntimeException e) {
            reporter.failed(e);
        }
    }

    /**
     * Reduced motion: cancel and snap. Otherwise set the spring's final position, then
     * {@link SpringAnimation#animateToFinalPosition}. On {@link IllegalStateException} or
     * {@link AndroidRuntimeException}, snap so Home stays up.
     */
    static void toFinal(SpringAnimation anim, float to, boolean reduced, Runnable snap) {
        if (anim == null || reduced) {
            stop(anim);
            snap.run();
            return;
        }
        try {
            SpringForce force = anim.getSpring();
            if (force == null) {
                anim.setSpring(new SpringForce(to));
            } else {
                force.setFinalPosition(to);
            }
            anim.animateToFinalPosition(to);
        } catch (IllegalStateException | AndroidRuntimeException e) {
            reporter.failed(e);
            stop(anim);
            snap.run();
        }
    }

    /**
     * {@link SpringAnimation#start()} after the caller has set a {@link SpringForce} with a final
     * position. Refuses to start an unset spring (that would die on the next frame).
     */
    static void start(SpringAnimation anim, Runnable snap) {
        if (anim == null) {
            snap.run();
            return;
        }
        SpringForce force = anim.getSpring();
        if (force == null || !finite(force.getFinalPosition())) {
            reporter.failed(new IllegalStateException(
                    "Error: Final position of the spring must be set before the animation starts"));
            stop(anim);
            snap.run();
            return;
        }
        try {
            anim.start();
        } catch (IllegalStateException | AndroidRuntimeException e) {
            reporter.failed(e);
            stop(anim);
            snap.run();
        }
    }
}
