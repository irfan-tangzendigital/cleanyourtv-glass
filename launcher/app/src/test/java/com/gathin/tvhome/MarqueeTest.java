package com.gathin.tvhome;

import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class MarqueeTest {

    @Test
    public void shortTextDoesNotOverflow() {
        assertFalse(Marquee.overflows(80f, 240));
        assertFalse(Marquee.overflows(240f, 240));
        assertTrue(Marquee.overflows(241.5f, 240));
    }

    @Test
    public void runPausesAtEachEndThenPingPongs() {
        Marquee.Run run = new Marquee.Run();
        float max = 100f;
        assertEquals(0f, run.tick(Marquee.PAUSE_MS - 1, max), 0.01f);
        assertEquals(0f, run.pos, 0.01f);
        run.pauseLeft = 0;
        float moved = run.tick(400, max);
        assertTrue("should have left the start, was " + moved, moved > 0f);
        assertEquals(1, run.dir);
        // Jump to the far end.
        run.pos = max - 0.1f;
        run.pauseLeft = 0;
        run.tick(40, max);
        assertEquals(max, run.pos, 0.01f);
        assertEquals(-1, run.dir);
        assertEquals(Marquee.PAUSE_MS, run.pauseLeft);
        run.tick(Marquee.PAUSE_MS, max);
        float back = run.tick(400, max);
        assertTrue(back < max);
        assertEquals(-1, run.dir);
        run.tick(0, 0);
        assertEquals(0f, run.pos, 0.01f);
        assertEquals(1, run.dir);
    }

    @Test
    public void driverStaysStillOnShortTextAndRunsOnLongText() {
        TextView tv = box("Hi");
        Handler handler = new Handler(Looper.getMainLooper());
        Marquee.Driver driver = new Marquee.Driver(tv, handler);
        driver.setEnabled(true);
        driver.onText();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse("short title must not marquee", driver.running());
        assertEquals(0, tv.getScrollX());

        tv.setText("Let Her Go (feat. Ed Sheeran) - Acoustic Version from the Royal Albert Hall");
        tv.measure(View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(40, View.MeasureSpec.EXACTLY));
        tv.layout(0, 0, 240, 40);
        float textW = tv.getPaint().measureText(tv.getText().toString());
        driver.onText();
        assertTrue("long title must marquee without focus (text " + textW + "px in " + tv.getWidth() + "px)",
                driver.running());

        driver.setEnabled(false);
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(driver.running());
        assertEquals(0, tv.getScrollX());
    }

    private static TextView box(String text) {
        TextView tv = new TextView(RuntimeEnvironment.getApplication());
        tv.setLayoutParams(new ViewGroup.LayoutParams(240, 40));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22);
        tv.setSingleLine(true);
        tv.setText(text);
        tv.measure(View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(40, View.MeasureSpec.EXACTLY));
        tv.layout(0, 0, 240, 40);
        return tv;
    }
}
