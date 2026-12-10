package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Per-TV look: default is current Glass; alfie is opt-in and survives install -r via prefs. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class GlassProfileTest {

    private Activity activity;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(activity, GlassProfile.DEFAULT);
    }

    @Test
    public void defaultIsNotAlfie() {
        assertEquals(GlassProfile.DEFAULT, GlassProfile.get(activity));
        assertFalse(GlassProfile.isAlfie(activity));
        assertEquals(R.layout.dream_clock, GlassProfile.clockLayout(activity));
        assertTrue(GlassProfile.prayerEnabled(true, false));
        assertFalse(GlassProfile.prayerEnabled(true, true));
        assertFalse(GlassProfile.prayerEnabled(false, false));
    }

    @Test
    public void normalizeOnlyAlfie() {
        assertEquals(GlassProfile.ALFIE, GlassProfile.normalize("Alfie"));
        assertEquals(GlassProfile.ALFIE, GlassProfile.normalize(" alfie "));
        assertEquals(GlassProfile.DEFAULT, GlassProfile.normalize("default"));
        assertEquals(GlassProfile.DEFAULT, GlassProfile.normalize("cats"));
        assertEquals(GlassProfile.DEFAULT, GlassProfile.normalize(null));
    }

    @Test
    public void applyIntentPersistsAlfie() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, "alfie");
        assertTrue(GlassProfile.applyIntent(activity, i));
        assertTrue(GlassProfile.isAlfie(activity));
        assertEquals(R.layout.dream_clock_alfie, GlassProfile.clockLayout(activity));
        assertFalse(GlassProfile.applyIntent(activity, i));
        Intent reset = new Intent().putExtra(GlassProfile.EXTRA, "default");
        assertTrue(GlassProfile.applyIntent(activity, reset));
        assertFalse(GlassProfile.isAlfie(activity));
    }
}
