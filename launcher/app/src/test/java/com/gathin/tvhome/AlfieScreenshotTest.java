package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextClock;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Renders alfie home, alfie clock, and default home so the PR can show other TVs unchanged.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AlfieScreenshotTest {

    private static final int W = 1920;
    private static final int H = 1080;

    @Before
    public void defaultProfile() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
    }

    @After
    public void resetProfile() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
    }

    @Test
    public void alfieHome() throws Exception {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "14:45");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        capture(root, "alfie-home.png");
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieColumn).getVisibility());
        assertNotNull(a.findViewById(R.id.btnInputs));
        assertNotNull(a.findViewById(R.id.btnControlCenter));
        c.destroy();
    }

    @Test
    public void alfieClock() throws Exception {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.ALFIE);
        ActivityController<ClockActivity> c = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity a = c.create().get();
        View root = a.findViewById(android.R.id.content);
        View content = a.findViewById(R.id.dreamContent);
        if (content != null) {
            content.animate().cancel();
            content.setAlpha(1f);
        }
        stamp(root, R.id.dreamClockHour, "14");
        stamp(root, R.id.dreamClockMinute, "45");
        stamp(root, R.id.dreamDate, "THU, 10 DEC 2026");
        capture(root, "alfie-clock.png");
        assertTrue(a.findViewById(R.id.dreamAlfie) != null);
        c.destroy();
    }

    @Test
    public void defaultHomeUnchanged() throws Exception {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "14:45");
        stamp(root, R.id.date, "Thursday, 10 December");
        capture(root, "default-home.png");
        assertEquals(View.GONE, a.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.alfieColumn).getVisibility());
        c.destroy();
    }

    private static void stamp(View root, int id, String text) {
        View v = root.findViewById(id);
        if (v instanceof TextClock) ((TextClock) v).setText(text);
        else if (v instanceof TextView) ((TextView) v).setText(text);
    }

    private static void capture(View root, String name) throws Exception {
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        root.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        root.draw(canvas);
        File dir = new File("/opt/cursor/artifacts");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            dir = new File("build/reports/alfie");
            dir.mkdirs();
        }
        File out = new File(dir, name);
        FileOutputStream os = new FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
        os.close();
        assertTrue(name + " empty", out.length() > 0);
        boolean varied = false;
        int first = bmp.getPixel(0, 0);
        for (int y = 0; y < H && !varied; y += 12) {
            for (int x = 0; x < W; x += 12) {
                if (bmp.getPixel(x, y) != first) {
                    varied = true;
                    break;
                }
            }
        }
        assertTrue("blank screenshot " + name, varied);
    }
}
