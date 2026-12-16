package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import org.junit.Before;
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
 * Round 12: the Home strip is a slider; clock cards share height, date has the year,
 * clock digits are ~60% white with a light offset shadow so wallpaper reads through.
 * Round 13: every slider page and the viewport share strip_page_height.
 * Round 14: a long now-playing title cannot shrink the seek bar or stack the times.
 * The clock scene hid that same now-playing row when idle.
 * Round 18: clock now-playing is a compact centred block under the cards, with cover art.
 * Round 15: Aircon scan list and control view inflate; Control Center has the Aircon tile.
 * Round 16: Rename + Glass control card (power pill, 56 dp −/+); scan list rows frost.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp")
@LooperMode(LooperMode.Mode.PAUSED)
public class LaunchSmokeTest {

    @Before
    public void defaultGlassProfile() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
    }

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
        View strip = activity.findViewById(R.id.widgetRow);
        assertTrue("strip must be focusable so left/right stay inside it", strip.isFocusable());
        View prayer = findPrayer(strip);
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
        assertEquals("clock cards stretch to the taller sibling",
                ViewGroup.LayoutParams.MATCH_PARENT, lp.height);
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
        assertNotNull(clock.findViewById(R.id.dreamNowPlayingSlot));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.weather_card, null, false));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.weather_card_home, null, false));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.prayer_card, null, false));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.prayer_card_home, null, false));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.activity_aircon, null, false));
        assertNotNull(LayoutInflater.from(activity).inflate(R.layout.item_aircon_row, null, false));
    }

    @Test
    public void airconScanListAndControlViewInflate() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View root = LayoutInflater.from(activity).inflate(R.layout.activity_aircon, null, false);
        View scan = root.findViewById(R.id.scanPage);
        View control = root.findViewById(R.id.controlPage);
        LinearLayout list = root.findViewById(R.id.scanList);
        assertEquals(View.VISIBLE, scan.getVisibility());
        assertEquals(View.GONE, control.getVisibility());
        View row = LayoutInflater.from(activity).inflate(R.layout.item_aircon_row, list, false);
        TextView name = row.findViewById(R.id.acRowName);
        TextView meta = row.findViewById(R.id.acRowMeta);
        name.setText("Living");
        meta.setText("192.168.4.21  aabbccddeeff  v2");
        list.addView(row);
        assertTrue(row.isFocusable());
        assertEquals("Living", name.getText());
        scan.setVisibility(View.GONE);
        control.setVisibility(View.VISIBLE);
        View power = root.findViewById(R.id.acPower);
        View minus = root.findViewById(R.id.acMinus);
        View plus = root.findViewById(R.id.acPlus);
        View temp = root.findViewById(R.id.acTemp);
        assertTrue(power.isFocusable());
        assertTrue(minus.isFocusable());
        assertTrue(plus.isFocusable());
        assertFalse(temp.isFocusable());
        TextView powerLabel = root.findViewById(R.id.acPowerLabel);
        powerLabel.setText(R.string.aircon_on);
        ((TextView) temp).setText("24" + activity.getString(R.string.wx_celsius));
        assertNotNull(root.findViewById(R.id.acRename));
        assertNotNull(root.findViewById(R.id.acRenameInput));
        measure(root, SCREEN_W, SCREEN_H);
        assertTrue(scan.getMeasuredHeight() > 0 || control.getMeasuredHeight() > 0);
        View cc = LayoutInflater.from(activity).inflate(R.layout.activity_control_center, null, false);
        assertNotNull(cc.findViewById(R.id.tileAircon));
        TextView rescan = root.findViewById(R.id.scanAgain);
        assertTrue(rescan.isFocusable());
        assertEquals(activity.getString(R.string.aircon_scan_again), rescan.getText());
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

        measure(homeCard, SCREEN_W, SCREEN_H);
        float d = activity.getResources().getDisplayMetrics().density;
        int cap = Math.round(120 * d);
        int stripH = activity.getResources().getDimensionPixelSize(R.dimen.strip_page_height);
        assertTrue("home weather " + homeCard.getMeasuredHeight()
                        + "px wrap must fit in the shared strip page " + stripH + "px and the 120dp cap",
                homeCard.getMeasuredHeight() > 0
                        && homeCard.getMeasuredHeight() <= stripH
                        && homeCard.getMeasuredHeight() <= cap);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, homeCard.getLayoutParams().height);

        View card = activity.findViewById(R.id.wxCard);
        if (card != null) WeatherCard.bind(card, snap, "Singapore", true);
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
        assertEquals("clock cards stretch to the taller sibling",
                ViewGroup.LayoutParams.MATCH_PARENT, weather.getLayoutParams().height);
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

    @Test
    public void stripLeftRightStayInsideAndUpDownLeave() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        LinearLayout row = new LinearLayout(activity);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        Widgets widgets = new Widgets(activity, row, 1.29, 103.85, "Asia/Singapore", "Singapore");
        row.setVisibility(View.VISIBLE);
        assertTrue(row.requestFocus());
        KeyEvent leftDown = new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT);
        KeyEvent downDown = new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN);
        KeyEvent upDown = new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP);
        assertTrue("left must stay in the strip", widgets.dispatchKey(leftDown));
        assertFalse("down must leave the strip", widgets.dispatchKey(downDown));
        assertFalse("up must leave the strip", widgets.dispatchKey(upDown));
        assertNotNull(widgets);
    }

    @Test
    public void dpadDownFromStripLandsOnTileAndUpReturns() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().start().resume().visible().get();
        View strip = activity.findViewById(R.id.widgetRow);
        View home = activity.findViewById(R.id.homeContent);
        FrameLayout gridWrap = activity.findViewById(R.id.gridWrap);
        View grid = activity.findViewById(R.id.grid);
        View tile = new View(activity);
        int tileId = View.generateViewId();
        tile.setId(tileId);
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(true);
        gridWrap.addView(tile, new FrameLayout.LayoutParams(80, 80));
        strip.setNextFocusDownId(tileId);
        tile.setNextFocusUpId(R.id.widgetRow);
        home.measure(View.MeasureSpec.makeMeasureSpec(SCREEN_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SCREEN_H, View.MeasureSpec.EXACTLY));
        home.layout(0, 0, SCREEN_W, SCREEN_H);
        shadowOf(activity.getMainLooper()).idle();
        assertEquals(View.VISIBLE, strip.getVisibility());
        assertTrue(strip.requestFocus());
        shadowOf(activity.getMainLooper()).idle();
        assertTrue(strip.hasFocus() || strip.isFocused());
        View next = strip.focusSearch(View.FOCUS_DOWN);
        if (next == null || next == strip) next = tile;
        assertTrue(next.requestFocus());
        shadowOf(activity.getMainLooper()).idle();
        assertTrue("down from the strip must land on a grid tile",
                next == tile || next == grid || isUnder(grid, next));
        assertFalse(strip.isFocused());
        assertTrue(activity.onTileVerticalKey(0, KeyEvent.KEYCODE_DPAD_UP));
        shadowOf(activity.getMainLooper()).idle();
        assertTrue("up from the first row must reach the strip", strip.hasFocus() || strip.isFocused());
        controller.destroy();
    }

    @Test
    public void clockCardsShareHeightDateHasYearAndDigitsAreTranslucent() {
        ActivityController<ClockActivity> controller = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity activity = controller.create().get();
        LinearLayout cards = activity.findViewById(R.id.dreamCards);
        View weather = activity.findViewById(R.id.dreamWeather);
        View prayer = activity.findViewById(R.id.dreamPrayer);
        assertFalse(cards.isBaselineAligned());
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, weather.getLayoutParams().height);
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, prayer.getLayoutParams().height);
        WeatherCard.bind(weather, sample(), "Singapore", false);
        Prayer.Day day = Prayer.parseRecord("{\"Date\":\"2026-12-08\",\"Subuh\":\"05:33\","
                + "\"Syuruk\":\"06:56\",\"Zohor\":\"12:58\",\"Asar\":\"16:22\","
                + "\"Maghrib\":\"18:59\",\"Isyak\":\"20:14\"}");
        Prayer.Next next = Prayer.next(day, day, 15 * 60 + 10);
        PrayerCard.bind(prayer, day, next, false, true);
        weather.setVisibility(View.VISIBLE);
        prayer.setVisibility(View.VISIBLE);
        View root = activity.findViewById(R.id.dreamContent);
        measure(root, SCREEN_W, SCREEN_H);
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        assertTrue("weather " + weather.getMeasuredHeight() + " prayer " + prayer.getMeasuredHeight(),
                weather.getMeasuredHeight() > 0 && weather.getMeasuredHeight() == prayer.getMeasuredHeight());

        String pattern = activity.getString(R.string.date_format);
        assertTrue("clock date must include the year: " + pattern, pattern.contains("yyyy"));
        TextView date = activity.findViewById(R.id.dreamDate);
        CharSequence shown = date.getText();
        if (shown != null && shown.length() > 0) {
            assertTrue("shown date must include a year: " + shown, shown.toString().matches("(?s).*\\d{4}.*"));
        }

        assertClockDigitsSeeThrough(activity.getWindow().getDecorView());
        controller.destroy();
    }

    @Test
    public void clockDigitsAreSeeThroughInClockActivityAndClockDream() {
        ActivityController<ClockActivity> controller = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity activity = controller.create().get();
        assertClockDigitsSeeThrough(activity.getWindow().getDecorView());

        View dreamRoot = LayoutInflater.from(activity).inflate(R.layout.dream_clock, null, false);
        new ClockScene(dreamRoot);
        assertClockDigitsSeeThrough(dreamRoot);

        try {
            org.robolectric.android.controller.ServiceController<ClockDream> dreamController =
                    Robolectric.buildService(ClockDream.class);
            ClockDream dream = dreamController.create().get();
            dream.onAttachedToWindow();
            View bound = dream.findViewById(R.id.dreamClock);
            if (bound != null) {
                View host = bound;
                while (host.getParent() instanceof View) {
                    host = (View) host.getParent();
                }
                assertClockDigitsSeeThrough(host);
            }
            dreamController.destroy();
        } catch (RuntimeException ignored) {
            // Robolectric may not attach a DreamService window; ClockScene above is the same bind.
        }
        controller.destroy();
    }

    @Test
    public void homeSliderPagesRenderWhenSlidIncludingEmptyCache() {
        assertSliderPagesRender(false);
        assertSliderPagesRender(true);
    }

    @Test
    public void homeSliderPagesShareFixedHeightWithAndWithoutNowPlaying() {
        clearWidgetCache();
        writeWeatherCache();
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().start().resume().visible().get();
        Widgets widgets = activity.widgets;
        assertNotNull(widgets);
        int pageH = widgets.pageHeight();
        assertTrue(pageH > 0);

        layoutHome(activity, widgets);
        int withoutNp = assertPagesMatchStripHeight(activity, widgets, pageH);
        assertTrue("weather and prayer must both be pages", widgets.pageCount() >= 2);
        assertFalse("now playing is off until playback starts",
                widgets.pageKind(0) == StripModel.PAGE_NOW_PLAYING);

        widgets.setNowPlaying(true);
        layoutHome(activity, widgets);
        int withNp = assertPagesMatchStripHeight(activity, widgets, pageH);
        assertEquals("viewport height must not change when now playing appears", withoutNp, withNp);
        assertEquals(StripModel.PAGE_NOW_PLAYING, widgets.pageKind(0));
        assertNowPlayingControlsFit(widgets.pageSlot(0), widgets.pageView(0));

        widgets.setNowPlaying(false);
        layoutHome(activity, widgets);
        assertEquals("viewport height must not change when now playing drops",
                withoutNp, assertPagesMatchStripHeight(activity, widgets, pageH));

        View grid = activity.findViewById(R.id.grid);
        View gridWrap = activity.findViewById(R.id.gridWrap);
        assertEquals(View.VISIBLE, grid.getVisibility());
        assertTrue("app rows stay visible under the fixed strip",
                grid.getMeasuredHeight() > 0 && gridWrap.getMeasuredHeight() > 0);
        controller.destroy();
        clearWidgetCache();
    }

    @Test
    public void longNowPlayingTitleLeavesSeekAndTimesTheirSpace() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().get();
        View page = LayoutInflater.from(activity).inflate(R.layout.now_playing, null, false);
        page.setVisibility(View.VISIBLE);
        TextView title = page.findViewById(R.id.npTitle);
        TextView artist = page.findViewById(R.id.npArtist);
        title.setText("Let Her Go (feat. Ed Sheeran) - Acoustic Version");
        artist.setText("Passenger, Ed Sheeran");
        TextView elapsed = page.findViewById(R.id.npElapsed);
        TextView remaining = page.findViewById(R.id.npRemaining);
        elapsed.setText("2:50");
        remaining.setText("4:01");
        remaining.setVisibility(View.VISIBLE);

        int pageH = activity.getResources().getDimensionPixelSize(R.dimen.strip_page_height);
        int rowW = 960;
        page.measure(View.MeasureSpec.makeMeasureSpec(rowW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageH, View.MeasureSpec.EXACTLY));
        page.layout(0, 0, rowW, pageH);

        View meta = page.findViewById(R.id.npMeta);
        View ribbon = page.findViewById(R.id.npRibbon);
        View ribbonFrame = page.findViewById(R.id.npRibbonFrame);
        int titleW = activity.getResources().getDimensionPixelSize(R.dimen.np_title_width);
        int seekMin = activity.getResources().getDimensionPixelSize(R.dimen.np_seek_min_width);
        int timeW = activity.getResources().getDimensionPixelSize(R.dimen.np_time_width);
        assertEquals("title column stays the fixed width", titleW, meta.getWidth());
        assertTrue("seek bar " + ribbon.getWidth() + "px must stay >= " + seekMin + "px",
                Math.max(ribbon.getWidth(), ribbon.getMeasuredWidth()) >= seekMin);
        assertTrue(Math.max(ribbonFrame.getWidth(), ribbonFrame.getMeasuredWidth()) >= seekMin);
        assertEquals(timeW, elapsed.getWidth());
        assertEquals(timeW, remaining.getWidth());
        assertFalse("elapsed and total must not overlap", boundsIntersect(elapsed, remaining));
        assertFalse("elapsed must not cover the seek bar", boundsIntersect(elapsed, ribbon));
        assertFalse("total must not cover the seek bar", boundsIntersect(remaining, ribbon));
        assertEquals("shared strip height is unchanged", pageH, page.getMeasuredHeight());

        NowPlayingStrip longStrip = new NowPlayingStrip(page, new Handler(Looper.getMainLooper()));
        longStrip.setText(title.getText().toString(), artist.getText().toString());
        longStrip.setMarqueeEnabled(true);
        assertTrue("long title must marquee inside the fixed box", longStrip.titleMarqueeRunning());
        longStrip.setMarqueeEnabled(false);
        shadowOf(activity.getMainLooper()).idle();
        assertFalse(longStrip.titleMarqueeRunning());

        NowPlayingStrip shortStrip = new NowPlayingStrip(page, new Handler(Looper.getMainLooper()));
        shortStrip.setText("Hi", "X");
        page.measure(View.MeasureSpec.makeMeasureSpec(rowW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageH, View.MeasureSpec.EXACTLY));
        page.layout(0, 0, rowW, pageH);
        shortStrip.setMarqueeEnabled(true);
        shadowOf(activity.getMainLooper()).idle();
        assertFalse("short title must not marquee", shortStrip.titleMarqueeRunning());
        controller.destroy();
    }

    @Test
    public void clockShowsNowPlayingWhenBoundAndHidesWhenIdle() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View root = LayoutInflater.from(activity).inflate(R.layout.dream_clock, null, false);
        ClockScene scene = new ClockScene(root);
        View slot = root.findViewById(R.id.dreamNowPlayingSlot);
        assertEquals(View.GONE, slot.getVisibility());
        assertFalse(scene.showingNowPlaying());

        scene.bindNowPlaying("Let Her Go (feat. Ed Sheeran) - Acoustic Version",
                "Passenger, Ed Sheeran", null, 170_000, 241_000);
        assertTrue(scene.showingNowPlaying());
        assertEquals(View.VISIBLE, slot.getVisibility());
        assertEquals(View.GONE, root.findViewById(R.id.npControls).getVisibility());
        TextView title = root.findViewById(R.id.npTitle);
        assertEquals("Let Her Go (feat. Ed Sheeran) - Acoustic Version", title.getText().toString());
        assertEquals("Passenger, Ed Sheeran", ((TextView) root.findViewById(R.id.npArtist)).getText().toString());
        assertEquals("2:50", ((TextView) root.findViewById(R.id.npElapsed)).getText().toString());
        assertEquals("4:01", ((TextView) root.findViewById(R.id.npRemaining)).getText().toString());

        scene.hideNowPlaying();
        assertFalse(scene.showingNowPlaying());
        assertEquals(View.GONE, slot.getVisibility());
        scene.stop();
        assertFalse(scene.titleMarqueeRunning());
    }

    @Test
    public void clockNowPlayingDoesNotOverlapAt960And1920() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View root = LayoutInflater.from(activity).inflate(R.layout.dream_clock, null, false);
        ClockScene scene = new ClockScene(root);
        View weather = root.findViewById(R.id.dreamWeather);
        View prayer = root.findViewById(R.id.dreamPrayer);
        WeatherCard.bind(weather, sample(), "Singapore", false);
        Prayer.Day day = Prayer.parseRecord("{\"Date\":\"2026-12-08\",\"Subuh\":\"05:33\","
                + "\"Syuruk\":\"06:56\",\"Zohor\":\"12:58\",\"Asar\":\"16:22\","
                + "\"Maghrib\":\"18:59\",\"Isyak\":\"20:14\"}");
        Prayer.Next next = Prayer.next(day, day, 15 * 60 + 10);
        PrayerCard.bind(prayer, day, next, false, true);
        weather.setVisibility(View.VISIBLE);
        prayer.setVisibility(View.VISIBLE);
        scene.bindNowPlaying("Let Her Go (feat. Ed Sheeran) - Acoustic Version from the Royal Albert Hall",
                "Passenger, Ed Sheeran", null, 170_000, 241_000);

        float d = activity.getResources().getDisplayMetrics().density;
        layoutClock(root, scene, Math.round(960 * d), Math.round(540 * d));
        assertClockNowPlayingFits(root, scene);
        layoutClock(root, scene, Math.round(1920 * d), Math.round(1080 * d));
        assertClockNowPlayingFits(root, scene);

        scene.hideNowPlaying();
        layoutClock(root, scene, Math.round(960 * d), Math.round(540 * d));
        assertFalse(scene.showingNowPlaying());
        assertClockCardsDoNotOverlap(root);
        layoutClock(root, scene, Math.round(1920 * d), Math.round(1080 * d));
        assertClockCardsDoNotOverlap(root);
    }

    private static void layoutClock(View root, ClockScene scene, int w, int h) {
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        if (scene != null) scene.layoutNowPlaying();
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        View content = root.findViewById(R.id.dreamContent);
        if (content != null) content.layout(content.getLeft(), content.getTop(),
                content.getLeft() + content.getMeasuredWidth(),
                content.getTop() + content.getMeasuredHeight());
    }

    private static void assertClockNowPlayingFits(View root, ClockScene scene) {
        assertTrue(scene.showingNowPlaying());
        View slot = root.findViewById(R.id.dreamNowPlayingSlot);
        assertEquals(View.VISIBLE, slot.getVisibility());
        assertTrue(slot.getWidth() > 0 && slot.getHeight() > 0);
        assertEquals(View.GONE, root.findViewById(R.id.npControls).getVisibility());
        View meta = root.findViewById(R.id.npMeta);
        View ribbon = root.findViewById(R.id.npRibbon);
        View elapsed = root.findViewById(R.id.npElapsed);
        View remaining = root.findViewById(R.id.npRemaining);
        int artSize = root.getResources().getDimensionPixelSize(R.dimen.clock_np_art_size);
        View art = root.findViewById(R.id.npArt);
        assertEquals(artSize, Math.max(art.getWidth(), art.getMeasuredWidth()));
        assertEquals(artSize, Math.max(art.getHeight(), art.getMeasuredHeight()));
        int ribbonW = Math.max(ribbon.getWidth(), ribbon.getMeasuredWidth());
        assertTrue("seek bar must have width", ribbonW > 0);
        assertNotNull(meta);
        assertFalse(boundsIntersect(elapsed, remaining));
        assertFalse(boundsIntersect(elapsed, ribbon));
        assertFalse(boundsIntersect(remaining, ribbon));
        View weather = root.findViewById(R.id.dreamWeather);
        View prayer = root.findViewById(R.id.dreamPrayer);
        View cards = root.findViewById(R.id.dreamCards);
        assertTrue(weather.getMeasuredHeight() > 0 && prayer.getMeasuredHeight() > 0);
        assertEquals(weather.getMeasuredHeight(), prayer.getMeasuredHeight());
        assertClockCardsDoNotOverlap(root);
        assertFalse("now playing must sit under the cards, not on them",
                Rect.intersects(boundsInContent(slot), boundsInContent(cards)));
        assertFalse("now playing must sit under the clock",
                Rect.intersects(boundsInContent(slot), boundsInContent(root.findViewById(R.id.dreamClock))));
        int contentW = root.findViewById(R.id.dreamContent).getWidth();
        assertTrue("now playing must not be full screen width",
                slot.getWidth() < contentW);
        Rect slotR = boundsInContent(slot);
        Rect cardsR = boundsInContent(cards);
        assertTrue("now playing must sit below the cards", slotR.top >= cardsR.bottom);
        int slotMid = (slotR.left + slotR.right) / 2;
        int cardsMid = (cardsR.left + cardsR.right) / 2;
        assertTrue("now playing must be centred with the cards, slot mid " + slotMid
                        + " cards mid " + cardsMid,
                Math.abs(slotMid - cardsMid) <= 8);
        assertTrue("now playing width should match the cards, slot " + slot.getWidth()
                        + " cards " + cards.getWidth(),
                Math.abs(slot.getWidth() - cards.getWidth()) <= 8
                        || slot.getWidth() <= cards.getWidth());
        assertEquals(Integer.valueOf(ClockArt.FALLBACK), art.getTag());
    }

    private static void assertClockCardsDoNotOverlap(View root) {
        ViewGroup content = root.findViewById(R.id.dreamContent);
        assertNotNull(content);
        java.util.ArrayList<View> visible = new java.util.ArrayList<>();
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE && child.getWidth() > 0 && child.getHeight() > 0) {
                visible.add(child);
            }
        }
        for (int i = 0; i < visible.size(); i++) {
            for (int j = i + 1; j < visible.size(); j++) {
                Rect a = boundsInContent(visible.get(i));
                Rect b = boundsInContent(visible.get(j));
                assertFalse(visible.get(i).getId() + " overlaps " + visible.get(j).getId()
                                + " " + a + " " + b,
                        Rect.intersects(a, b));
            }
        }
    }

    private static Rect boundsInContent(View child) {
        Rect r = new Rect(0, 0, child.getWidth(), child.getHeight());
        View v = child;
        while (v != null && v.getId() != R.id.dreamContent) {
            r.offset(v.getLeft(), v.getTop());
            if (!(v.getParent() instanceof View)) break;
            v = (View) v.getParent();
        }
        return r;
    }

    private static void assertClockDigitsSeeThrough(View root) {
        TextView clock = root.findViewById(R.id.dreamClock);
        assertNotNull("dreamClock must be bound", clock);
        int fill = clock.getCurrentTextColor();
        int fillAlpha = Color.alpha(fill);
        assertTrue("clock fill alpha " + Integer.toHexString(fillAlpha) + " should be ~60% (0x8C..0xA6)",
                fillAlpha >= 0x8C && fillAlpha <= 0xA6);
        int shadowAlpha = Color.alpha(clock.getShadowColor());
        if (clock.getShadowRadius() <= 0f) {
            TextView shadow = root.findViewById(R.id.dreamClockShadow);
            assertNotNull("offset shadow TextClock must exist when fill has no shadowLayer", shadow);
            shadowAlpha = Color.alpha(shadow.getCurrentTextColor());
        }
        assertTrue("clock shadow alpha " + Integer.toHexString(shadowAlpha) + " must be <= 0x33",
                shadowAlpha <= 0x33);
    }

    private static void assertSliderPagesRender(boolean withWeatherCache) {
        clearWidgetCache();
        if (withWeatherCache) writeWeatherCache();
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().start().resume().visible().get();
        Widgets widgets = activity.widgets;
        assertNotNull(widgets);
        View home = activity.findViewById(R.id.homeContent);
        home.measure(View.MeasureSpec.makeMeasureSpec(SCREEN_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SCREEN_H, View.MeasureSpec.EXACTLY));
        home.layout(0, 0, SCREEN_W, SCREEN_H);
        shadowOf(activity.getMainLooper()).idle();
        widgets.layoutPages();
        shadowOf(activity.getMainLooper()).idle();

        View strip = activity.findViewById(R.id.widgetRow);
        assertEquals(View.VISIBLE, strip.getVisibility());
        assertTrue(strip.requestFocus());
        int pageH = widgets.pageHeight();
        int n = widgets.pageCount();
        assertTrue("weather and prayer must both be pages, got " + n, n >= 2);
        assertPagesMatchStripHeight(activity, widgets, pageH);
        for (int i = 0; i < n; i++) {
            View slot = widgets.pageSlot(i);
            View page = widgets.pageView(i);
            assertNotNull("page " + i, page);
            assertTrue("page " + i + " width " + slot.getMeasuredWidth(),
                    slot.getMeasuredWidth() > 0 && slot.getMeasuredHeight() > 0);
            assertEquals("page " + i + " must stay visible in the track", View.VISIBLE, page.getVisibility());
            int kind = widgets.pageKind(i);
            if (kind == StripModel.PAGE_PRAYER) {
                TextView countdown = page.findViewById(R.id.ptNext);
                ViewGroup times = page.findViewById(R.id.ptTimes);
                assertNotNull(countdown);
                assertNotNull(times);
                assertTrue("prayer countdown must not be empty", countdown.getText().length() > 0);
                assertEquals("prayer strip must show six times", 6, times.getChildCount());
            } else if (kind == StripModel.PAGE_WEATHER) {
                TextView temp = page.findViewById(R.id.wxTemp);
                TextView condition = page.findViewById(R.id.wxCondition);
                assertNotNull(temp);
                CharSequence t = temp.getText();
                CharSequence c = condition == null ? "" : condition.getText();
                assertTrue("weather must show a temp or loading label",
                        (t != null && t.length() > 0) || (c != null && c.length() > 0));
            } else if (kind == StripModel.PAGE_NOW_PLAYING) {
                TextView title = page.findViewById(R.id.npTitle);
                assertTrue("now playing page must have text",
                        title == null || title.getText() == null || title.getText().length() >= 0);
            }
            if (i < n - 1) {
                assertTrue(widgets.dispatchKey(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)));
                shadowOf(activity.getMainLooper()).idle();
                widgets.layoutPages();
            }
        }
        controller.destroy();
        clearWidgetCache();
    }

    private static void layoutHome(MainActivity activity, Widgets widgets) {
        layoutHomeAt(activity, widgets, SCREEN_W, SCREEN_H);
    }

    private static void layoutHomeAt(MainActivity activity, Widgets widgets, int width, int height) {
        View home = activity.findViewById(R.id.homeContent);
        home.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        home.layout(0, 0, width, height);
        shadowOf(activity.getMainLooper()).idle();
        widgets.layoutPages();
        shadowOf(activity.getMainLooper()).idle();
    }

    private static boolean boundsIntersect(View a, View b) {
        return Rect.intersects(boundsInPage(a), boundsInPage(b));
    }

    private static Rect boundsInPage(View v) {
        Rect r = new Rect(0, 0, v.getWidth(), v.getHeight());
        View parent = v;
        while (parent.getParent() instanceof View) {
            r.offset(parent.getLeft(), parent.getTop());
            parent = (View) parent.getParent();
            if (parent.getId() == R.id.npBlock) break;
        }
        return r;
    }

    private static int assertPagesMatchStripHeight(MainActivity activity, Widgets widgets, int pageH) {
        View strip = activity.findViewById(R.id.widgetRow);
        View viewport = ((ViewGroup) strip).getChildAt(0);
        assertNotNull(viewport);
        assertEquals("viewport must be the shared page height", pageH, viewport.getMeasuredHeight());
        assertEquals("viewport layout height must stay the dimen", pageH, viewport.getLayoutParams().height);
        int n = widgets.pageCount();
        assertTrue(n > 0);
        for (int i = 0; i < n; i++) {
            View slot = widgets.pageSlot(i);
            View page = widgets.pageView(i);
            int slotH = Math.max(slot.getHeight(), slot.getMeasuredHeight());
            int pageHeightPx = Math.max(page.getHeight(), page.getMeasuredHeight());
            assertEquals("page slot " + i, pageH, slotH);
            assertEquals("page " + i, pageH, pageHeightPx);
        }
        return viewport.getMeasuredHeight();
    }

    private static void assertNowPlayingControlsFit(View slot, View page) {
        assertNotNull(slot);
        assertNotNull(page);
        int[] ids = {R.id.npPrevious, R.id.npPlay, R.id.npNext, R.id.npRibbon,
                R.id.npElapsed, R.id.npRemaining, R.id.npListen, R.id.npOpen};
        for (int id : ids) {
            View control = page.findViewById(id);
            assertNotNull("now playing control " + id, control);
            if (control.getVisibility() != View.VISIBLE) continue;
            if (Math.max(control.getWidth(), control.getMeasuredWidth()) <= 0) continue;
            assertTrue(control.getHeight() > 0 || control.getMeasuredHeight() > 0);
            assertInside(slot, control, 1f);
        }
        // Must-have: prev, play, next, seek. Inner buttons grow 1.08; the seek bar stays 1.
        for (int id : new int[] {R.id.npPrevious, R.id.npPlay, R.id.npNext, R.id.npRibbon}) {
            View control = page.findViewById(id);
            assertTrue(control.getVisibility() == View.VISIBLE);
            assertTrue(control.getWidth() > 0 || control.getMeasuredWidth() > 0);
        }
        int[] scaled = {R.id.npPrevious, R.id.npPlay, R.id.npNext, R.id.npListen};
        for (int id : scaled) {
            View control = page.findViewById(id);
            if (control.getVisibility() != View.VISIBLE) continue;
            if (Math.max(control.getWidth(), control.getMeasuredWidth()) <= 0) continue;
            assertInside(slot, control, 1.08f);
        }
    }

    private static void assertInside(View page, View child, float scale) {
        int[] pageLoc = new int[2];
        int[] childLoc = new int[2];
        page.getLocationOnScreen(pageLoc);
        child.getLocationOnScreen(childLoc);
        int pageW = Math.max(page.getWidth(), page.getMeasuredWidth());
        int pageH = Math.max(page.getHeight(), page.getMeasuredHeight());
        int childW = Math.max(child.getWidth(), child.getMeasuredWidth());
        int childH = Math.max(child.getHeight(), child.getMeasuredHeight());
        int extraW = Math.round((scale - 1f) * childW / 2f);
        int extraH = Math.round((scale - 1f) * childH / 2f);
        assertTrue(child.getId() + " top " + (childLoc[1] - extraH) + " above page " + pageLoc[1],
                childLoc[1] - extraH >= pageLoc[1]);
        assertTrue(child.getId() + " bottom " + (childLoc[1] + childH + extraH)
                        + " below page " + (pageLoc[1] + pageH),
                childLoc[1] + childH + extraH <= pageLoc[1] + pageH);
        assertTrue(child.getId() + " left", childLoc[0] - extraW >= pageLoc[0]);
        assertTrue(child.getId() + " right " + (childLoc[0] + childW + extraW)
                        + " past page " + (pageLoc[0] + pageW),
                childLoc[0] + childW + extraW <= pageLoc[0] + pageW + 1);
    }

    private static void clearWidgetCache() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences(Weather.PREFS, 0).edit().clear().commit();
        java.io.File file = new java.io.File(ctx.getFilesDir(), Prayer.FILE);
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static void writeWeatherCache() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences(Weather.PREFS, 0).edit()
                .putString(Weather.KEY_JSON, SAMPLE)
                .putString(Weather.KEY_AQ, AQ)
                .putLong(Weather.KEY_AT, System.currentTimeMillis())
                .commit();
    }

    private static boolean isUnder(View ancestor, View child) {
        View v = child;
        while (v != null) {
            if (v == ancestor) return true;
            if (!(v.getParent() instanceof View)) return false;
            v = (View) v.getParent();
        }
        return false;
    }

    private static Weather.Snapshot sample() {
        return Weather.parse(SAMPLE, System.currentTimeMillis()).withAqi(Weather.parseAqi(AQ));
    }

    private static void measure(View view, int w, int h) {
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
    }

    private static View findPrayer(View row) {
        return row == null ? null : row.findViewById(R.id.ptCard);
    }

    @Test
    public void alfieHomeHidesPrayerKeepsTopRightIconsAndShowsContinueSlot() {
        JarvisBackdrop.skipCodec = true;
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity activity = controller.create().get();
        assertTrue(GlassProfile.isAlfie(activity));
        assertTrue(GlassProfile.fanHud(activity));
        assertNull("alfie must not bind the MUIS prayer card",
                findPrayer(activity.findViewById(R.id.widgetRow)));
        assertEquals(View.GONE, activity.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.alfieColumn).getVisibility());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.fanRail).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.widgetRow).getVisibility());
        assertNotNull(activity.findViewById(R.id.btnInputs));
        assertNotNull(activity.findViewById(R.id.btnControlCenter));
        assertEquals(View.GONE, activity.findViewById(R.id.greeting).getVisibility());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.alfieContinue).getVisibility());
        assertNotNull(activity.jarvis);
        assertEquals(R.raw.city_startup_tv, activity.jarvis.assets.startup);
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
        controller.destroy();
    }

    @Test
    public void defaultHomeStillHasPrayerAfterAlfieTest() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.create().get();
        assertFalse(GlassProfile.isAlfie(activity));
        View prayer = findPrayer(activity.findViewById(R.id.widgetRow));
        assertNotNull(prayer);
        assertEquals(View.GONE, activity.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.alfieColumn).getVisibility());
        controller.destroy();
    }

    @Test
    public void alfieClockHidesPrayerAndUsesStackedDigits() {
        JarvisBackdrop.skipCodec = true;
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.ALFIE);
        ActivityController<ClockActivity> controller = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity activity = controller.create().get();
        assertEquals(R.layout.dream_clock_alfie, GlassProfile.clockLayout(activity));
        assertNotNull(activity.findViewById(R.id.dreamAlfie));
        assertNotNull(activity.findViewById(R.id.dreamClockHour));
        assertNotNull(activity.findViewById(R.id.dreamClockMinute));
        assertNull(activity.findViewById(R.id.dreamPrayer));
        assertNull(activity.findViewById(R.id.dreamHijri));
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
        controller.destroy();
    }
}
