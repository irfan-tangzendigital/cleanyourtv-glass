package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.wifi.WifiManager;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Layout PNGs of the scan list and Glass control card at 640×360 and 960×540,
 * including a long unit name. Written to /opt/cursor/artifacts when that folder exists.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AirconLayoutScreenshotTest {

    private ActivityController<AirconActivity> controller;
    private AirconActivity activity;

    @Before
    public void wifiOffAndPrefs() {
        Context app = RuntimeEnvironment.getApplication();
        WifiManager wifi = (WifiManager) app.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifi != null) shadowOf(wifi).setWifiState(WifiManager.WIFI_STATE_DISABLED);
        app.getSharedPreferences(GreeStore.PREFS, Context.MODE_PRIVATE).edit().clear().commit();
    }

    @After
    public void tearDown() {
        if (controller != null) {
            try {
                controller.pause().stop().destroy();
            } catch (RuntimeException ignored) {
            }
        }
    }

    @Test
    public void layoutScreenshotsAt640And960() throws Exception {
        controller = Robolectric.buildActivity(AirconActivity.class);
        activity = controller.setup().get();
        shadowOf(Looper.getMainLooper()).idle();

        List<GreeClient.Device> units = new ArrayList<>();
        units.add(unit("9424b8b2575b", "192.168.4.160", "9424b8b2575b", 1));
        GreeClient.Device longName = unit("aabbccddeeff", "192.168.4.21",
                "Living room aircon by the stairs", 2);
        units.add(longName);
        activity.mergeScan(units);
        GreeStore.remember(activity, unit("112233445566", "192.168.4.30", "Garage", 1));
        activity.mergeScan(units);

        capture(640, 360, "aircon-list-640x360.png");
        capture(960, 540, "aircon-list-960x540.png");

        activity.showControl(longName, status(true, 25));
        capture(640, 360, "aircon-control-long-640x360.png");
        capture(960, 540, "aircon-control-long-960x540.png");

        activity.showControl(units.get(0), status(true, 25));
        capture(640, 360, "aircon-control-640x360.png");
        capture(960, 540, "aircon-control-960x540.png");
    }

    private static GreeClient.Device unit(String mac, String ip, String name, int enc) {
        GreeClient.Device d = new GreeClient.Device();
        d.mac = mac;
        d.cid = mac;
        d.ip = ip;
        d.name = name;
        d.enc = enc;
        return d;
    }

    private static GreeClient.Status status(boolean on, int temp) {
        GreeClient.Status s = new GreeClient.Status();
        s.power = on;
        s.setTemp = temp;
        return s;
    }

    private View page() {
        View content = activity.findViewById(android.R.id.content);
        if (content instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) content;
            if (g.getChildCount() > 0) return g.getChildAt(0);
        }
        return content;
    }

    private void capture(int w, int h, String name) throws Exception {
        View root = page();
        root.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        View plus = activity.findViewById(R.id.acPlus);
        if (activity.findViewById(R.id.controlPage).getVisibility() == View.VISIBLE
                && plus != null && plus.isFocusable()) {
            plus.requestFocus();
        } else {
            LinearLayout list = activity.findViewById(R.id.scanList);
            if (list != null && list.getChildCount() > 0) list.getChildAt(0).requestFocus();
        }
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        root.draw(canvas);
        File dir = new File("/opt/cursor/artifacts");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            dir = new File("build/reports/aircon");
            dir.mkdirs();
        }
        File out = new File(dir, name);
        FileOutputStream os = new FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
        os.close();
        assertTrue(out.length() > 0);
        boolean varied = false;
        int first = bmp.getPixel(0, 0);
        for (int y = 0; y < h && !varied; y += 6) {
            for (int x = 0; x < w; x += 6) {
                if (bmp.getPixel(x, y) != first) {
                    varied = true;
                    break;
                }
            }
        }
        assertTrue("blank screenshot " + name, varied);
    }
}
