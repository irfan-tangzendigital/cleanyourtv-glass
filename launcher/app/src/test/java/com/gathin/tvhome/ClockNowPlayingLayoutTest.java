package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Clock now-playing is a compact block under the weather and prayer cards, centred,
 * not full-screen, at both 960×540 and 1920×1080.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
public class ClockNowPlayingLayoutTest {

    private static final String WEATHER = "{"
            + "\"current\":{\"time\":\"2026-12-08T13:00\",\"interval\":900,"
            + "\"temperature_2m\":29.2,\"weather_code\":2,"
            + "\"wind_speed_10m\":12.4,\"relative_humidity_2m\":74,\"is_day\":1},"
            + "\"hourly\":{\"time\":[\"2026-12-08T13:00\"],\"temperature_2m\":[29.2],"
            + "\"weather_code\":[2],\"visibility\":[10000]},"
            + "\"daily\":{\"time\":[\"2026-12-08\"],"
            + "\"temperature_2m_max\":[31.2],\"temperature_2m_min\":[24.1]}}";
    private static final String AQ = "{\"current\":{\"time\":\"2026-12-08T13:00\",\"us_aqi\":42}}";
    private static final String PRAYER = "{\"Date\":\"2026-12-08\",\"Subuh\":\"05:33\","
            + "\"Syuruk\":\"06:56\",\"Zohor\":\"12:58\",\"Asar\":\"16:22\","
            + "\"Maghrib\":\"18:59\",\"Isyak\":\"20:14\"}";

    @Test
    public void centredUnderCardsAt960x540() {
        assertCentredUnderCards(960, 540, null);
    }

    @Test
    public void centredUnderCardsAt1920x1080() {
        Bitmap cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        cover.eraseColor(0xFFCC3366);
        assertCentredUnderCards(1920, 1080, cover);
    }

    @Test
    public void hidesWhenIdleAndHasNoControls() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View root = LayoutInflater.from(activity).inflate(R.layout.dream_clock, null, false);
        ClockScene scene = new ClockScene(root);
        bindCards(root);
        scene.bindNowPlaying("The Subway", "Chappell Roan", null, 100_000, 252_000);
        layout(root, scene, 960, 540);
        assertTrue(scene.showingNowPlaying());
        assertEquals(View.GONE, root.findViewById(R.id.npControls).getVisibility());
        assertTrue(scene.nowPlayingArtIsFallback());

        scene.bindNowPlaying("", "Chappell Roan", null, 0, 0);
        assertFalse(scene.showingNowPlaying());
        assertEquals(View.GONE, root.findViewById(R.id.dreamNowPlayingSlot).getVisibility());
        scene.stop();
    }

    private static void assertCentredUnderCards(int w, int h, Bitmap art) {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View root = LayoutInflater.from(activity).inflate(R.layout.dream_clock, null, false);
        ClockScene scene = new ClockScene(root);
        bindCards(root);
        scene.bindNowPlaying("The Subway", "Chappell Roan", art, 100_000, 252_000);
        layout(root, scene, w, h);

        View slot = root.findViewById(R.id.dreamNowPlayingSlot);
        View cards = root.findViewById(R.id.dreamCards);
        View clock = root.findViewById(R.id.dreamClock);
        View artView = root.findViewById(R.id.npArt);
        assertTrue(scene.showingNowPlaying());
        assertEquals(View.GONE, root.findViewById(R.id.npControls).getVisibility());

        int artSize = root.getResources().getDimensionPixelSize(R.dimen.clock_np_art_size);
        assertEquals(artSize, Math.max(artView.getWidth(), artView.getMeasuredWidth()));
        assertEquals(artSize, Math.max(artView.getHeight(), artView.getMeasuredHeight()));
        if (art == null) {
            assertTrue(scene.nowPlayingArtIsFallback());
        } else {
            assertFalse(scene.nowPlayingArtIsFallback());
        }

        Rect slotR = boundsInRoot(root, slot);
        Rect cardsR = boundsInRoot(root, cards);
        Rect clockR = boundsInRoot(root, clock);
        assertTrue("slot " + slotR + " must sit below cards " + cardsR, slotR.top >= cardsR.bottom);
        assertTrue("slot " + slotR + " must sit below the clock " + clockR, slotR.top >= clockR.bottom);
        assertFalse(Rect.intersects(slotR, cardsR));
        assertFalse(Rect.intersects(slotR, clockR));

        int slotMid = (slotR.left + slotR.right) / 2;
        int cardsMid = (cardsR.left + cardsR.right) / 2;
        int rootMid = w / 2;
        assertTrue("horizontally centred: slot mid " + slotMid + " root mid " + rootMid,
                Math.abs(slotMid - rootMid) <= 12);
        assertTrue("centred with the cards: slot mid " + slotMid + " cards mid " + cardsMid,
                Math.abs(slotMid - cardsMid) <= 12);
        assertTrue("not full-screen width: slot " + slot.getWidth() + " of " + w,
                slot.getWidth() < w - 40);
        assertTrue("roughly the cards' width: slot " + slot.getWidth() + " cards " + cards.getWidth(),
                Math.abs(slot.getWidth() - cards.getWidth()) <= 12);

        assertEquals("The Subway", ((TextView) root.findViewById(R.id.npTitle)).getText().toString());
        View elapsed = root.findViewById(R.id.npElapsed);
        View remaining = root.findViewById(R.id.npRemaining);
        assertEquals("1:40", ((TextView) elapsed).getText().toString());
        assertEquals("4:12", ((TextView) remaining).getText().toString());
        assertTrue("elapsed must have size", elapsed.getWidth() > 0 && elapsed.getHeight() > 0);
        assertTrue("duration must have size", remaining.getWidth() > 0 && remaining.getHeight() > 0);
        assertEquals(View.VISIBLE, remaining.getVisibility());
        scene.stop();
    }

    private static void bindCards(View root) {
        View weather = root.findViewById(R.id.dreamWeather);
        View prayer = root.findViewById(R.id.dreamPrayer);
        Weather.Snapshot snap = Weather.parse(WEATHER, System.currentTimeMillis()).withAqi(Weather.parseAqi(AQ));
        WeatherCard.bind(weather, snap, "Singapore", false);
        Prayer.Day day = Prayer.parseRecord(PRAYER);
        Prayer.Next next = Prayer.next(day, day, 15 * 60 + 10);
        PrayerCard.bind(prayer, day, next, false, true);
        weather.setVisibility(View.VISIBLE);
        prayer.setVisibility(View.VISIBLE);
        View cards = root.findViewById(R.id.dreamCards);
        if (cards != null) cards.setVisibility(View.VISIBLE);
    }

    private static void layout(View root, ClockScene scene, int w, int h) {
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        if (scene != null) scene.layoutNowPlaying();
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }

    private static Rect boundsInRoot(View root, View child) {
        Rect r = new Rect(0, 0, child.getWidth(), child.getHeight());
        ((ViewGroup) root).offsetDescendantRectToMyCoords(child, r);
        return r;
    }
}
