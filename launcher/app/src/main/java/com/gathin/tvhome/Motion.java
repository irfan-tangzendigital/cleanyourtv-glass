package com.gathin.tvhome;

import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/** Reduced motion (config.xml reduced_motion): the one spring and the one time limit every animation uses then. */
final class Motion {

    /** The longest any reduced-motion animation runs, in milliseconds. */
    static final int REDUCED_MS = 90;
    /** Critically damped (no bounce) and stiff enough that any move, even across the screen, settles in 5 frames. */
    static final float REDUCED_STIFFNESS = 15000f;
    /** The spring stops once it is within this many pixels of its target. */
    static final float REDUCED_MIN_CHANGE = 2f;

    private Motion() {
    }

    /**
     * Stiff, no-bounce spring. Always a finite final position: {@code new SpringForce()} with none
     * crashes on the next frame if the animation is already running.
     */
    static void reduce(SpringAnimation spring) {
        SpringForce old = spring.getSpring();
        float pos = old != null && Springs.finite(old.getFinalPosition()) ? old.getFinalPosition() : 0f;
        reduce(spring, pos);
    }

    static void reduce(SpringAnimation spring, float finalPosition) {
        spring.setSpring(new SpringForce(finalPosition).setStiffness(REDUCED_STIFFNESS)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY));
        spring.setMinimumVisibleChange(REDUCED_MIN_CHANGE);
    }
}
