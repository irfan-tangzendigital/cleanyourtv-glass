package com.gathin.tvhome;

import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.dynamicanimation.animation.SpringFrames;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * reduced_motion=true and liquid_glass=false on SDK 30: a SpringForce with no final position dies
 * on the first Choreographer frame. These tests are the JVM stand-in for a MainActivity smoke test
 * (the module has no Robolectric).
 */
public class SpringsTest {

    private final Springs.Reporter original = Springs.reporter;

    @After
    public void restoreReporter() {
        Springs.reporter = original;
    }

    @Test
    public void unsetFinalPositionIsNotFinite() {
        // new SpringForce() leaves the rest at Double.MAX_VALUE; getFinalPosition() is then Infinity.
        assertFalse(Springs.finite(new SpringForce().getFinalPosition()));
        assertFalse(Springs.finite(Float.POSITIVE_INFINITY));
        assertTrue(Springs.finite(0f));
        assertTrue(Springs.finite(42f));
    }

    @Test
    public void unsetSpringForceThrowsOnTheFirstFrame() {
        SpringForce force = new SpringForce()
                .setStiffness(Motion.REDUCED_STIFFNESS)
                .setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY);
        try {
            SpringFrames.step(force, 0, 0);
            fail("SpringForce with no final position must throw, as on Fan's PrismPlus");
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("Final position"));
        }
    }

    @Test
    public void reduceSetsAFiniteFinalPosition() {
        FloatValueHolder holder = new FloatValueHolder(0f);
        SpringAnimation anim = new SpringAnimation(holder);
        anim.setSpring(new SpringForce());
        assertFalse(Springs.finite(anim.getSpring().getFinalPosition()));
        Motion.reduce(anim);
        assertTrue(Springs.finite(anim.getSpring().getFinalPosition()));
        SpringFrames.step(anim.getSpring(), 0, 0);
    }

    @Test
    public void reducedMotionSnapsAndDoesNotStart() {
        FloatValueHolder holder = new FloatValueHolder(0f);
        SpringAnimation anim = new SpringAnimation(holder);
        anim.setSpring(new SpringForce());
        AtomicBoolean snapped = new AtomicBoolean();
        Springs.reporter = t -> fail("reduced path must not start a spring: " + t);
        Springs.toFinal(anim, 42f, true, () -> {
            holder.setValue(42f);
            snapped.set(true);
        });
        assertTrue(snapped.get());
        assertEquals(42f, holder.getValue(), 0f);
        assertFalse(anim.isRunning());
    }

    @Test
    public void startWithoutFinalPositionSnapsInsteadOfThrowing() {
        FloatValueHolder holder = new FloatValueHolder(0f);
        SpringAnimation anim = new SpringAnimation(holder);
        anim.setSpring(new SpringForce());
        List<Throwable> seen = new ArrayList<>();
        Springs.reporter = seen::add;
        AtomicInteger snaps = new AtomicInteger();
        Springs.start(anim, snaps::incrementAndGet);
        assertEquals(1, seen.size());
        assertTrue(seen.get(0) instanceof IllegalStateException);
        assertEquals(1, snaps.get());
        assertFalse(anim.isRunning());
    }

    @Test
    public void toFinalNullAnimationSnaps() {
        AtomicInteger snaps = new AtomicInteger();
        Springs.toFinal(null, 1f, false, snaps::incrementAndGet);
        Springs.toFinal(null, 1f, true, snaps::incrementAndGet);
        assertEquals(2, snaps.get());
    }

    @Test
    public void fanHomeIsReducedMotionWithoutLiquidGlass() throws Exception {
        java.nio.file.Path xml = java.nio.file.Paths.get("src/main/res/values/config.xml");
        if (!java.nio.file.Files.isRegularFile(xml)) {
            xml = java.nio.file.Paths.get("app/src/main/res/values/config.xml");
        }
        String text = new String(java.nio.file.Files.readAllBytes(xml), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(text.contains("<bool name=\"reduced_motion\">true</bool>"));
        assertTrue(text.contains("<bool name=\"liquid_glass\">false</bool>"));
    }
}
