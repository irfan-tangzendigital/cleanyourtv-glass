package com.gathin.tvhome;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** Rename persists by mac; the Glass control card is ~60% wide with 56 dp −/+. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class AirconUiTest {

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
            controller = null;
            activity = null;
        }
    }

    @Test
    public void renamePersistsInTitleAndList() {
        start();
        GreeClient.Device d = unit("9424b8b2575b", "192.168.4.160", "9424b8b2575b", 1);
        activity.mergeScan(Collections.singletonList(d));
        LinearLayout list = activity.findViewById(R.id.scanList);
        TextView rowName = list.getChildAt(0).findViewById(R.id.acRowName);
        TextView rowMeta = list.getChildAt(0).findViewById(R.id.acRowMeta);
        assertEquals("9424b8b2575b", rowName.getText().toString());
        assertTrue(rowMeta.getText().toString().contains("9424b8b2575b"));
        assertTrue(rowMeta.getText().toString().contains("192.168.4.160"));
        assertTrue(rowMeta.getText().toString().contains("v1"));

        GreeClient.Status s = status(true, 25);
        activity.showControl(d, s);
        TextView title = activity.findViewById(R.id.acName);
        TextView meta = activity.findViewById(R.id.acMeta);
        assertEquals("9424b8b2575b", title.getText().toString());
        assertTrue(meta.getText().toString().contains("9424b8b2575b"));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(activity.findViewById(R.id.acPlus).isFocused());

        activity.openRename(d);
        EditText input = activity.findViewById(R.id.acRenameInput);
        assertEquals("9424b8b2575b", input.getText().toString());
        input.setText("Living room");
        activity.findViewById(R.id.acRenameSave).performClick();
        assertEquals("Living room", title.getText().toString());
        assertEquals("Living room", GreeStore.displayName(d));
        assertEquals("Living room", RuntimeEnvironment.getApplication()
                .getSharedPreferences(GreeStore.PREFS, Context.MODE_PRIVATE)
                .getString("9424b8b2575b.alias", ""));

        controller.pause().stop().destroy();
        controller = null;
        start();
        GreeClient.Device again = unit("9424b8b2575b", "192.168.4.160", "9424b8b2575b", 1);
        activity.mergeScan(Collections.singletonList(again));
        LinearLayout list2 = activity.findViewById(R.id.scanList);
        assertEquals("Living room",
                ((TextView) list2.getChildAt(0).findViewById(R.id.acRowName)).getText().toString());
        activity.showControl(again, s);
        assertEquals("Living room", ((TextView) activity.findViewById(R.id.acName)).getText().toString());
        assertTrue(((TextView) activity.findViewById(R.id.acMeta)).getText().toString()
                .contains("9424b8b2575b"));

        activity.openRename(again);
        input = activity.findViewById(R.id.acRenameInput);
        input.setText("   ");
        activity.findViewById(R.id.acRenameSave).performClick();
        assertEquals("9424b8b2575b", ((TextView) activity.findViewById(R.id.acName)).getText().toString());
    }

    @Test
    public void listRowMenuAndLongPressOpenRename() {
        start();
        GreeClient.Device d = unit("aabbccddeeff", "192.168.4.21", "Bedroom", 2);
        activity.mergeScan(Collections.singletonList(d));
        View row = ((LinearLayout) activity.findViewById(R.id.scanList)).getChildAt(0);
        assertTrue(row.performLongClick());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.renamePage).getVisibility());
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(View.GONE, activity.findViewById(R.id.renamePage).getVisibility());
        row.requestFocus();
        assertTrue(activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU)));
        EditText input = activity.findViewById(R.id.acRenameInput);
        assertEquals(View.VISIBLE, activity.findViewById(R.id.renamePage).getVisibility());
        assertEquals("Bedroom", input.getText().toString());
    }

    @Test
    public void stepperDisabledAtSixteenAndThirtyAndCardIsSixtyPercent() {
        start();
        GreeClient.Device d = unit("9424b8b2575b", "192.168.4.160", "Living", 1);
        activity.mergeScan(Collections.singletonList(d));
        GreeClient.Status s = status(true, 16);
        activity.showControl(d, s);
        View minus = activity.findViewById(R.id.acMinus);
        View plus = activity.findViewById(R.id.acPlus);
        assertFalse(minus.isEnabled());
        assertFalse(minus.isFocusable());
        assertTrue(plus.isEnabled());
        assertTrue(plus.isFocused());

        s.setTemp = 30;
        activity.showControl(d, s);
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(minus.isEnabled());
        assertFalse(plus.isEnabled());
        assertTrue(minus.isFocused());

        s.setTemp = 25;
        activity.showControl(d, s);
        layout(activity, 960, 540);
        float density = activity.getResources().getDisplayMetrics().density;
        assertEquals(56, Math.round(minus.getMeasuredWidth() / density));
        assertEquals(56, Math.round(plus.getMeasuredWidth() / density));
        View card = activity.findViewById(R.id.acCard);
        int screen = activity.findViewById(R.id.controlPage).getMeasuredWidth();
        int cardW = card.getMeasuredWidth();
        assertTrue("card " + cardW + " of " + screen, cardW > screen * 0.5f && cardW < screen * 0.7f);
        assertEquals("25°C", ((TextView) activity.findViewById(R.id.acTemp)).getText().toString());
        assertEquals("On", ((TextView) activity.findViewById(R.id.acPowerLabel)).getText().toString());
    }

    @Test
    public void displayNamePrefersAliasThenNameThenMac() {
        GreeClient.Device d = unit("mac1", "1.1.1.1", "Unit", 1);
        assertEquals("Unit", GreeStore.displayName(d));
        d.alias = "  Hall  ";
        assertEquals("Hall", GreeStore.displayName(d));
        d.alias = " ";
        d.name = "";
        assertEquals("mac1", GreeStore.displayName(d));
        Context app = RuntimeEnvironment.getApplication();
        GreeStore.saveAlias(app, d.mac, "Lounge");
        GreeStore.applySaved(app, d);
        assertEquals("Lounge", GreeStore.displayName(d));
        GreeStore.saveAlias(app, d.mac, "");
        d.alias = "stale";
        GreeStore.applySaved(app, d);
        d.name = "Unit";
        assertEquals("Unit", GreeStore.displayName(d));
    }

    private void start() {
        controller = Robolectric.buildActivity(AirconActivity.class);
        activity = controller.setup().get();
        shadowOf(Looper.getMainLooper()).idle();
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

    private static void layout(AirconActivity a, int w, int h) {
        View root = a.findViewById(android.R.id.content);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }
}
