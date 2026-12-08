package com.gathin.tvhome;

import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * The tvOS focus lift as springs instead of fixed-length tweens: a focused view grows (and rises) towards its target
 * and settles without swinging past it, and a move away mid-flight carries on from where it is, at the speed it has,
 * so quick D-pad runs across tiles never jump or stall. Apple's numbers: damping 1.0, response 0.35 s on the way up,
 * a quicker 0.25 s on the way down. focus_overshoot keeps its hint of spring (damping 0.8).
 *
 * One set of springs per view, kept in a view tag; nothing runs once they settle. Reduced motion never starts them:
 * the view jumps to the end value (a running spring whose {@link SpringForce} was replaced with no final position
 * crashed Home on Android 11).
 */
final class FocusSpring {

    /** stiffness = (2π / response)²: response 0.35 s up, 0.25 s down. */
    private static final float UP_STIFFNESS = 322f, DOWN_STIFFNESS = 632f;
    private static final float OVERSHOOT_DAMPING = 0.8f;

    private FocusSpring() {
    }

    private static final class SpringsSet {
        final SpringAnimation scaleX, scaleY, translationY, translationZ;
        /** A hardware layer was put on for this lift and comes off when the scale settles. */
        boolean layered;

        SpringsSet(View v) {
            scaleX = make(v, DynamicAnimation.SCALE_X, DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE);
            scaleX.addEndListener((a, canceled, value, velocity) -> {
                if (layered && !canceled) {
                    layered = false;
                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                }
            });
            scaleY = make(v, DynamicAnimation.SCALE_Y, DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE);
            translationY = make(v, DynamicAnimation.TRANSLATION_Y, DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS);
            translationZ = make(v, DynamicAnimation.TRANSLATION_Z, DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS);
        }

        private static SpringAnimation make(View v, DynamicAnimation.ViewProperty p, float minChange) {
            SpringAnimation s = new SpringAnimation(v, p);
            // Default SpringForce has no rest: starting it crashes Android 11 on the first frame.
            s.setSpring(new SpringForce(p.getValue(v)).setStiffness(DOWN_STIFFNESS)
                    .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY));
            s.setMinimumVisibleChange(minChange);
            return s;
        }

        SpringAnimation[] all() {
            return new SpringAnimation[] {scaleX, scaleY, translationY, translationZ};
        }
    }

    private static SpringsSet springs(View v) {
        Object tag = v.getTag(R.id.focus_spring);
        if (tag instanceof SpringsSet) return (SpringsSet) tag;
        SpringsSet s = new SpringsSet(v);
        v.setTag(R.id.focus_spring, s);
        return s;
    }

    /**
     * Grows {@code v} to {@code scale}, lifted {@code raise} px with {@code z} px of shadow, or back to rest. With
     * {@code layer} the view draws from a hardware layer while it moves, as ViewPropertyAnimator.withLayer did.
     */
    static void lift(View v, boolean focused, float scale, float raise, float z, boolean overshoot, boolean reduced,
                     boolean layer) {
        v.animate().cancel();
        SpringsSet s = springs(v);
        float[] targets = {focused ? scale : 1f, focused ? scale : 1f, focused ? -raise : 0f, focused ? z : 0f};
        if (reduced) {
            snap(v, s, targets);
            return;
        }
        if (layer && !s.layered && v.getLayerType() == View.LAYER_TYPE_NONE) {
            s.layered = true;
            v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        }
        float stiffness = focused ? UP_STIFFNESS : DOWN_STIFFNESS;
        float damping = focused && overshoot ? OVERSHOOT_DAMPING : SpringForce.DAMPING_RATIO_NO_BOUNCY;
        SpringAnimation[] all = s.all();
        for (int i = 0; i < all.length; i++) {
            SpringAnimation a = all[i];
            SpringForce force = a.getSpring();
            if (force == null) {
                a.setSpring(new SpringForce(targets[i]).setStiffness(stiffness).setDampingRatio(damping));
            } else {
                force.setStiffness(stiffness).setDampingRatio(damping);
            }
            Springs.toFinal(a, targets[i], false, () -> snap(v, s, targets));
        }
    }

    private static void snap(View v, SpringsSet s, float[] targets) {
        for (SpringAnimation a : s.all()) Springs.stop(a);
        if (s.layered) {
            s.layered = false;
            v.setLayerType(View.LAYER_TYPE_NONE, null);
        }
        v.setScaleX(targets[0]);
        v.setScaleY(targets[1]);
        v.setTranslationY(targets[2]);
        v.setTranslationZ(targets[3]);
    }

    /** Grow only: pills and panel tiles, which keep their place. */
    static void lift(View v, boolean focused, float scale, boolean reduced) {
        lift(v, focused, scale, 0f, 0f, false, reduced, false);
    }

    /** Stops any lift on {@code v}, for code that is about to set its scale and place itself (a rebind). */
    static void cancel(View v) {
        Object tag = v.getTag(R.id.focus_spring);
        if (!(tag instanceof SpringsSet)) return;
        SpringsSet s = (SpringsSet) tag;
        for (SpringAnimation a : s.all()) Springs.stop(a);
        if (s.layered) {
            s.layered = false;
            v.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }

    /** A quick press-in and spring back, the instant feedback for a button that has no focus change of its own. */
    static void tap(View v, boolean reduced) {
        if (reduced) return;
        SpringsSet s = springs(v);
        for (SpringAnimation a : new SpringAnimation[] {s.scaleX, s.scaleY}) {
            SpringForce force = a.getSpring();
            // Mid-lift, back to where the lift is heading; otherwise to the scale it rests at now.
            float rest;
            if (a.isRunning() && force != null && Springs.finite(force.getFinalPosition())) {
                rest = force.getFinalPosition();
            } else {
                rest = a == s.scaleX ? v.getScaleX() : v.getScaleY();
            }
            Springs.stop(a);
            if (force == null) {
                a.setSpring(new SpringForce(rest).setStiffness(SpringForce.STIFFNESS_MEDIUM).setDampingRatio(0.6f));
            } else {
                force.setStiffness(SpringForce.STIFFNESS_MEDIUM).setDampingRatio(0.6f);
            }
            a.setStartValue(rest * 0.86f);
            float end = rest;
            Springs.toFinal(a, end, false, () -> {
                if (a == s.scaleX) v.setScaleX(end);
                else v.setScaleY(end);
            });
        }
    }
}
