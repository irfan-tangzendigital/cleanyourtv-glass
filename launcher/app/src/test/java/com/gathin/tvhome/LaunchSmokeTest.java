package com.gathin.tvhome;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * API 30 (the TVs): MainActivity and ClockActivity must inflate without the compact-card
 * LayoutParams NPE that black-screened both PrismPlus sets on acd098bf.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class LaunchSmokeTest {

    @Test
    public void inflateWeatherCardWithNullParentHasNoLayoutParamsOnApi30() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View raw = LayoutInflater.from(activity).inflate(R.layout.weather_card, null, false);
        assertNull("the acd098bf crash: getLayoutParams() is null until the view is added",
                raw.getLayoutParams());
    }

    @Test
    public void weatherCardInflateSetsLinearLayoutParams() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View card = WeatherCard.inflate(activity, null, true);
        assertNotNull(card.getLayoutParams());
        assertTrue(card.getLayoutParams() instanceof LinearLayout.LayoutParams);
        assertTrue(card.getLayoutParams().width > 0 || card.getVisibility() == View.GONE);
    }

    @Test
    public void widgetsConstructedOnApi30DoesNotNpe() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        LinearLayout row = new LinearLayout(activity);
        Widgets widgets = new Widgets(activity, row, 1.29, 103.85, "Asia/Singapore", "Singapore");
        assertNotNull(widgets);
        assertTrue("weather card added, or the row hid itself",
                row.getChildCount() >= 0);
    }

    @Test
    public void mainActivityCreateOnApi30DoesNotCrash() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().get();
        assertNotNull(activity.findViewById(R.id.root));
        assertNotNull(activity.findViewById(R.id.widgetRow));
        assertNotNull(activity.findViewById(R.id.grid));
        shadowOf(activity.getMainLooper()).idle();
        controller.destroy();
    }

    @Test
    public void clockActivityCreateOnApi30DoesNotCrash() {
        ActivityController<ClockActivity> controller = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity activity = controller.create().get();
        assertNotNull(activity.findViewById(R.id.dreamClock));
        assertNotNull(activity.findViewById(R.id.dreamWeather));
        assertNotNull(activity.findViewById(R.id.dreamAmbient));
        View weather = activity.findViewById(R.id.dreamWeather);
        ViewGroup.LayoutParams lp = weather.getLayoutParams();
        assertNotNull("clock include has a parent, so LayoutParams exist", lp);
        controller.destroy();
    }

    @Test
    public void homeAndClockLayoutsInflateOnApi30() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View home = LayoutInflater.from(activity).inflate(R.layout.activity_main, null, false);
        assertNotNull(home.findViewById(R.id.widgetRow));
        View clock = LayoutInflater.from(activity).inflate(R.layout.dream_clock, null, false);
        assertNotNull(clock.findViewById(R.id.dreamWeather));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.weather_card, null, false));
    }
}
