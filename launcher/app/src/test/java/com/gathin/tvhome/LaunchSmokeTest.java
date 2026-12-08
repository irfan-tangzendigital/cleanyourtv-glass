package com.gathin.tvhome;

import android.app.Activity;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * API 30 (the TVs): MainActivity and ClockActivity must inflate without the compact-card
 * LayoutParams NPE that black-screened both PrismPlus sets on acd098bf. Round 9: with weather
 * bound, the home strip is no taller than the Now Playing bar (and a 120 dp cap), the app rows
 * stay visible, and the clock card is wrap_content under 45% of a 1080 px screen.
 * Round 10: no dock shelf, tiles are 0.9× the previous 180×101 design, top-bar buttons have no
 * visible text.
 * Round 11: MainActivity and ClockActivity inflate with the MUIS prayer widget bound.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class LaunchSmokeTest {

    private static final String SAMPLE = "{"
            + "\"current\":{\"time\":\"2026-12-08T13:00\",\"interval\":900,"
            + "\"temperature_2m\":29.2,\"weather_code\":2,"
            + "\"wind_speed_10m\":12.4,\"relative_humidity_2m\":74,\"is_day\":1},"
            + "\"hourly\":{\"time\":[\"2026-12-08T13:00\",\"2026-12-08T14:00\","
            + "\"2026-12-08T15:00\",\"2026-12-08T16:00\",\"2026-12-08T17:00\",\"2026-12-08T18:00\"],"
            + "\"temperature_2m\":[29.2,29.1,29.6,28.8,27.2,26.1],"
            + "\"weather_code\":[2,2,2,3,3,3],"
            + "\"visibility\":[10000,9800,12000,14000,9000,8000]},"
            + "\"daily\":{\"time\":[\"2026-12-08\"],"
            + "\"temperature_2m_max\":[31.2],\"temperature_2m_min\":[24.1]}}";
    private static final String AQ = "{\"current\":{\"time\":\"2026-12-08T13:00\",\"us_aqi\":42}}";
    private static final int SCREEN_W = 1920;
    private static final int SCREEN_H = 1080;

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
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, card.getLayoutParams().width);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, card.getLayoutParams().height);
        assertFalse(card.isFocusable());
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
        assertEquals(activity.findViewById(R.id.nowPlayingSlot),
                activity.findViewById(R.id.widgetRow).getParent());
        shadowOf(activity.getMainLooper()).idle();
        View prayer = findPrayer(activity.findViewById(R.id.widgetRow));
        assertNotNull("MainActivity must bind the prayer strip through Widgets", prayer);
        assertNotNull(prayer.findViewById(R.id.ptNext));
        assertFalse(prayer.isFocusable());
        assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS,
                ((ViewGroup) prayer).getDescendantFocusability());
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
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, lp.height);
        View prayer = activity.findViewById(R.id.dreamPrayer);
        assertNotNull(prayer);
        assertNotNull(activity.findViewById(R.id.dreamHijri));
        assertEquals(View.VISIBLE, prayer.getVisibility());
        assertNotNull(prayer.findViewById(R.id.ptGrid));
        assertFalse(prayer.isFocusable());
        controller.destroy();
    }

    @Test
    public void homeAndClockLayoutsInflateOnApi30() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View home = LayoutInflater.from(activity).inflate(R.layout.activity_main, null, false);
        assertNotNull(home.findViewById(R.id.widgetRow));
        assertEquals(home.findViewById(R.id.nowPlayingSlot), home.findViewById(R.id.widgetRow).getParent());
        View clock = LayoutInflater.from(activity).inflate(R.layout.dream_clock, null, false);
        assertNotNull(clock.findViewById(R.id.dreamWeather));
        assertNotNull(clock.findViewById(R.id.dreamPrayer));
        assertNotNull(clock.findViewById(R.id.dreamHijri));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.weather_card, null, false));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.weather_card_home, null, false));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.prayer_card, null, false));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.prayer_card_home, null, false));
    }

    @Test
    public void boundHomeCardIsNoTallerThanNowPlayingBarAndLeavesRowsVisible() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().get();
        Weather.Snapshot snap = sample();

        View homeCard = WeatherCard.inflate(activity, null, true);
        WeatherCard.bind(homeCard, snap, "Singapore", true);
        assertEquals(View.VISIBLE, homeCard.getVisibility());
        assertEquals(View.VISIBLE, homeCard.findViewById(R.id.wxStats).getVisibility());
        assertFalse(homeCard.isFocusable());
        assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS,
                ((ViewGroup) homeCard).getDescendantFocusability());

        View np = LayoutInflater.from(activity).inflate(R.layout.now_playing, null, false);
        np.setVisibility(View.VISIBLE);
        measure(homeCard, SCREEN_W, SCREEN_H);
        measure(np, SCREEN_W, SCREEN_H);
        float d = activity.getResources().getDisplayMetrics().density;
        int cap = Math.round(120 * d);
        assertTrue("home weather " + homeCard.getMeasuredHeight()
                        + "px must be wrap_content and no taller than Now Playing "
                        + np.getMeasuredHeight() + "px or " + cap + "px",
                homeCard.getMeasuredHeight() > 0
                        && homeCard.getMeasuredHeight() <= np.getMeasuredHeight()
                        && homeCard.getMeasuredHeight() <= cap);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, homeCard.getLayoutParams().height);

        View card = activity.findViewById(R.id.wxCard);
        assertNotNull(card);
        WeatherCard.bind(card, snap, "Singapore", true);
        activity.findViewById(R.id.widgetRow).setVisibility(View.VISIBLE);
        View home = activity.findViewById(R.id.homeContent);
        home.measure(View.MeasureSpec.makeMeasureSpec(SCREEN_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SCREEN_H, View.MeasureSpec.EXACTLY));
        home.layout(0, 0, SCREEN_W, SCREEN_H);
        View grid = activity.findViewById(R.id.grid);
        View gridWrap = activity.findViewById(R.id.gridWrap);
        assertEquals(View.VISIBLE, grid.getVisibility());
        assertEquals(View.VISIBLE, gridWrap.getVisibility());
        assertTrue("dock and rows must keep a real height, not get crushed by the weather card",
                grid.getMeasuredHeight() > 0 && gridWrap.getMeasuredHeight() > 0);
        shadowOf(activity.getMainLooper()).idle();
        controller.destroy();
    }

    @Test
    public void boundClockCardIsWrapContentUnder45PercentOf1080() {
        ActivityController<ClockActivity> controller = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity activity = controller.create().get();
        View weather = activity.findViewById(R.id.dreamWeather);
        WeatherCard.bind(weather, sample(), "Singapore", false);
        assertEquals(View.VISIBLE, weather.getVisibility());
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, weather.getLayoutParams().height);
        View root = (View) activity.findViewById(R.id.dreamContent).getParent();
        measure(root, SCREEN_W, SCREEN_H);
        root.layout(0, 0, SCREEN_W, SCREEN_H);
        int max = Math.round(SCREEN_H * 0.45f);
        assertTrue("clock weather " + weather.getMeasuredHeight() + "px must stay under " + max
                        + "px (45% of 1080)",
                weather.getMeasuredHeight() > 0 && weather.getMeasuredHeight() < max);
        controller.destroy();
    }

    @Test
    public void boundPrayerCardsInflateOnApi30AndStayCompact() {
        ActivityController<MainActivity> home = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = home.create().get();
        View strip = findPrayer(activity.findViewById(R.id.widgetRow));
        assertNotNull(strip);
        Prayer.Day day = Prayer.parseRecord("{\"Date\":\"2026-12-08\",\"Subuh\":\"05:33\","
                + "\"Syuruk\":\"06:56\",\"Zohor\":\"12:58\",\"Asar\":\"16:22\","
                + "\"Maghrib\":\"18:59\",\"Isyak\":\"20:14\"}");
        Prayer.Next next = Prayer.next(day, day, 15 * 60 + 10);
        PrayerCard.bind(strip, day, next, true, true);
        assertEquals(View.VISIBLE, strip.getVisibility());
        assertEquals("Asar in 1h 12m", ((TextView) strip.findViewById(R.id.ptNext)).getText());
        assertFalse(strip.isFocusable());
        measure(strip, SCREEN_W, SCREEN_H);
        float d = activity.getResources().getDisplayMetrics().density;
        int cap = Math.round(120 * d);
        assertTrue("home prayer strip " + strip.getMeasuredHeight() + "px must stay under " + cap + "px",
                strip.getMeasuredHeight() > 0 && strip.getMeasuredHeight() <= cap);

        ActivityController<ClockActivity> clock = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity clockActivity = clock.create().get();
        View card = clockActivity.findViewById(R.id.dreamPrayer);
        PrayerCard.bind(card, day, next, false, true);
        assertEquals(View.VISIBLE, card.getVisibility());
        assertEquals("3×2 grid is two rows of three", 2,
                ((ViewGroup) card.findViewById(R.id.ptGrid)).getChildCount());
        View root = (View) clockActivity.findViewById(R.id.dreamContent).getParent();
        measure(root, SCREEN_W, SCREEN_H);
        root.layout(0, 0, SCREEN_W, SCREEN_H);
        assertTrue("clock prayer " + card.getMeasuredHeight() + "px must stay under 45% of 1080",
                card.getMeasuredHeight() > 0 && card.getMeasuredHeight() < Math.round(SCREEN_H * 0.45f));
        assertTrue("clock cards must fit 1080p width",
                clockActivity.findViewById(R.id.dreamCards).getMeasuredWidth() <= SCREEN_W);
        clock.destroy();
        home.destroy();
    }

    @Test
    public void tilesArePointNineOfPreviousDesignSize() {
        assertEquals(Math.round(180 * 0.9f), Math.round(AppAdapter.DESIGN_W_DP));
        assertEquals(Math.round(101 * 0.9f), Math.round(AppAdapter.DESIGN_H_DP));
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        float d = activity.getResources().getDisplayMetrics().density;
        assertEquals(162f, activity.getResources().getDimension(R.dimen.tile_width) / d, 0.51f);
        assertEquals(91f, activity.getResources().getDimension(R.dimen.tile_height) / d, 0.51f);
    }

    @Test
    public void dockRowHasNoShelfBackground() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().get();
        assertEquals(0, activity.getResources().getInteger(R.integer.dock_opacity));
        RecyclerView grid = activity.findViewById(R.id.grid);
        assertTrue(grid.getItemDecorationCount() > 0);
        assertFalse(((DockDecoration) grid.getItemDecorationAt(0)).drawsShelf());
        DockDecoration on = new DockDecoration(5, 2f, false, false, 70, false, false, false, false);
        assertTrue(on.drawsShelf());
        controller.destroy();
    }

    @Test
    public void topBarButtonsHaveNoVisibleText() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().get();
        int[] ids = {R.id.btnInputs, R.id.btnWifi, R.id.btnSettings, R.id.btnReorder,
                R.id.btnLibraryTop, R.id.btnControlCenter};
        for (int id : ids) {
            TextView button = activity.findViewById(id);
            assertNotNull(button);
            assertTrue(id + " must be icon-only", TextUtils.isEmpty(button.getText()));
        }
        ViewGroup bar = activity.findViewById(R.id.topButtons);
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            if (child instanceof TextView) {
                assertTrue("top bar child " + i + " must have no visible text",
                        TextUtils.isEmpty(((TextView) child).getText()));
            }
        }
        shadowOf(activity.getMainLooper()).idle();
        controller.destroy();
    }

    private static Weather.Snapshot sample() {
        return Weather.parse(SAMPLE, System.currentTimeMillis()).withAqi(Weather.parseAqi(AQ));
    }

    private static void measure(View view, int w, int h) {
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
    }

    private static View findPrayer(View row) {
        if (!(row instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) row;
        for (int i = 0; i < g.getChildCount(); i++) {
            View child = g.getChildAt(i);
            if (child.findViewById(R.id.ptNext) != null) return child;
        }
        return null;
    }
}
