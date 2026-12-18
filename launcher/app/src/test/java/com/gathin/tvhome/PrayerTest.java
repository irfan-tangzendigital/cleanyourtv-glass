package com.gathin.tvhome;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** data.gov.sg MUIS parse, next-prayer countdown, local fallback, disk cache. */
public class PrayerTest {

    private static final String RECORD = "{"
            + "\"Date\":\"2026-12-08\",\"Day\":\"Tues\","
            + "\"Subuh\":\"05:33\",\"Syuruk\":\"06:56\",\"Zohor\":\"12:58\","
            + "\"Asar\":\"16:22\",\"Maghrib\":\"18:59\",\"Isyak\":\"20:14\"}";
    private static final String CKAN = "{\"help\":\"https://data.gov.sg/api/3/action/help_show?name=datastore_search\","
            + "\"success\":true,\"result\":{\"resource_id\":\"d_a6a206cba471fe04b62dd886ef5eaf22\","
            + "\"records\":[" + RECORD + ","
            + "{\"Date\":\"2026-12-09\",\"Day\":\"Wed\",\"Subuh\":\"05:34\",\"Syuruk\":\"06:56\","
            + "\"Zohor\":\"12:59\",\"Asar\":\"16:22\",\"Maghrib\":\"18:59\",\"Isyak\":\"20:14\"}]}}";
    private static final int[] MUIS_2026_12_08 = {5 * 60 + 33, 6 * 60 + 56, 12 * 60 + 58,
            16 * 60 + 22, 18 * 60 + 59, 20 * 60 + 14};

    @Test
    public void monthUrlUsesSortLimitAndOffsetFromDatasetStart() {
        assertEquals("https://data.gov.sg/api/action/datastore_search?resource_id="
                        + Prayer.RESOURCE_ID + "&sort=Date&limit=32&offset=1065",
                Prayer.monthUrl("2024-01-01", 2026, 12));
        assertEquals(1065, Prayer.daysBetween("2024-01-01", "2026-12-01"));
        assertTrue(Prayer.startUrl().contains("limit=1"));
        assertTrue(Prayer.startUrl().contains("sort=Date"));
    }

    @Test
    public void parseReadsCkanRecordsIncludingFanSample() {
        List<Prayer.Day> days = Prayer.parse(CKAN);
        assertEquals(2, days.size());
        Prayer.Day d = days.get(0);
        assertEquals("2026-12-08", d.date);
        assertFalse(d.estimate);
        assertEquals(MUIS_2026_12_08[0], d.minutes[0]);
        assertEquals(MUIS_2026_12_08[2], d.minutes[2]);
        assertEquals(MUIS_2026_12_08[5], d.minutes[5]);
        assertEquals("2026-12-09", days.get(1).date);
    }

    @Test
    public void parseHmTreatsAfternoonTwelveHourRowsAsPm() {
        assertEquals(13 * 60 + 7, Prayer.parseHm("01:07", true));
        assertEquals(5 * 60 + 33, Prayer.parseHm("05:33", false));
        assertEquals(12 * 60 + 58, Prayer.parseHm("12:58", true));
        assertEquals(-1, Prayer.parseHm(null, true));
        assertTrue(Prayer.parse(null).isEmpty());
        assertTrue(Prayer.parse("{}").isEmpty());
        assertTrue(Prayer.parse("not json").isEmpty());
    }

    @Test
    public void nextPrayerAndCountdownIncludingAfterIsyak() {
        Prayer.Day today = Prayer.parseRecord(RECORD);
        Prayer.Day tomorrow = Prayer.parse(CKAN).get(1);
        Prayer.Next asar = Prayer.next(today, tomorrow, 15 * 60 + 10);
        assertNotNull(asar);
        assertEquals(3, asar.index);
        assertEquals("Asar", asar.name);
        assertEquals(72, asar.minutesUntil);
        assertFalse(asar.tomorrow);
        assertEquals("Asar in 1h 12m", Prayer.countdown(asar));

        Prayer.Next subuh = Prayer.next(today, tomorrow, 20 * 60 + 15);
        assertNotNull(subuh);
        assertEquals(0, subuh.index);
        assertEquals("Subuh", subuh.name);
        assertTrue(subuh.tomorrow);
        assertEquals(24 * 60 - (20 * 60 + 15) + tomorrow.minutes[0], subuh.minutesUntil);
        assertEquals("Subuh in 9h 19m", Prayer.countdown(subuh));

        Prayer.Next soon = Prayer.next(today, tomorrow, 16 * 60 + 10);
        assertEquals("Asar in 12m", Prayer.countdown(soon));
    }

    @Test
    public void fallbackWithinThreeMinutesOfMuis2026Dec8() {
        int[] got = Prayer.compute(2026, 12, 8);
        for (int i = 0; i < 6; i++) {
            int delta = Math.abs(got[i] - MUIS_2026_12_08[i]);
            assertTrue(Prayer.NAMES[i] + " delta " + delta + " min (got "
                            + Prayer.formatTime(got[i], true) + ", MUIS "
                            + Prayer.formatTime(MUIS_2026_12_08[i], true) + ")",
                    delta <= 3);
        }
        Prayer.Day est = Prayer.estimate("2027-01-01");
        assertTrue(est.estimate);
        assertEquals("2027-01-01", est.date);
        assertEquals(6, est.minutes.length);
        Prayer.Day hit = Prayer.dayFor(Prayer.parse(CKAN), "2026-12-08");
        assertFalse(hit.estimate);
        Prayer.Day miss = Prayer.dayFor(new ArrayList<Prayer.Day>(), "2027-01-15");
        assertTrue(miss.estimate);
    }

    @Test
    public void cacheRoundTripKeepsOfficialAndEstimateRows() throws Exception {
        File file = File.createTempFile("prayer-muis", ".txt");
        file.deleteOnExit();
        List<Prayer.Day> days = new ArrayList<>();
        days.add(Prayer.parseRecord(RECORD));
        days.add(Prayer.estimate("2027-01-01"));
        long at = 1_700_000_000_000L;
        Prayer.save(file, new Prayer.Cache("2024-01-01", at, days));
        Prayer.Cache loaded = Prayer.load(file);
        assertNotNull(loaded);
        assertEquals("2024-01-01", loaded.start);
        assertEquals(at, loaded.fetchedAt);
        assertEquals(2, loaded.days.size());
        assertEquals("2026-12-08", loaded.days.get(0).date);
        assertFalse(loaded.days.get(0).estimate);
        assertEquals(MUIS_2026_12_08[3], loaded.days.get(0).minutes[3]);
        assertTrue(loaded.days.get(1).estimate);
        assertEquals("2027-01-01", loaded.days.get(1).date);
        assertTrue(Prayer.fresh(loaded, at + 60_000L));
        assertFalse(Prayer.fresh(loaded, at + Prayer.REFRESH_MS + 1));
        assertEquals("5:33am", Prayer.formatTime(MUIS_2026_12_08[0], false));
        assertEquals("05:33", Prayer.formatTime(MUIS_2026_12_08[0], true));
    }
}
