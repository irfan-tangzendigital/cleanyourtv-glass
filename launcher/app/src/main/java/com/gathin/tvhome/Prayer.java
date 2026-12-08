package com.gathin.tvhome;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * MUIS prayer times for Singapore. Official rows come from the data.gov.sg datastore
 * (Singapore Open Data Licence, no key). A whole month is one request (sort=Date, limit 32,
 * offset from the dataset start). Missing days (the published table currently ends Dec 2026)
 * use a local MUIS-style calculation (Fajr 20°, Isha 18°, Shafi'i Asr, 1.3521°N 103.8198°E,
 * UTC+8, plus small safety minutes). Parsing is a string walk so JVM tests never hit android.jar.
 */
final class Prayer {

    static final String RESOURCE_ID = "d_a6a206cba471fe04b62dd886ef5eaf22";
    static final String ENDPOINT = "https://data.gov.sg/api/action/datastore_search";
    static final String[] NAMES = {"Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak"};
    static final String FILE = "prayer-muis.txt";
    static final long REFRESH_MS = 24 * 60 * 60_000L;
    static final long MINUTE_MS = 60_000L;
    static final TimeZone SGT = TimeZone.getTimeZone("Asia/Singapore");

    /** Singapore (MUIS). */
    static final double LAT = 1.3521, LNG = 103.8198, TZ = 8.0;
    static final double FAJR_DEG = 20.0, ISHA_DEG = 18.0, SUN_ALT = -0.833;
    /** Safety minutes after the astronomical time, matching published MUIS rows to within 1–2 min. */
    static final int[] OFFSET_MIN = {1, 1, 2, 1, 1, 2};

    static final class Day {
        final String date;
        final int[] minutes;
        final boolean estimate;

        Day(String date, int[] minutes, boolean estimate) {
            this.date = date;
            this.minutes = minutes;
            this.estimate = estimate;
        }
    }

    static final class Next {
        final int index;
        final String name;
        final int minutesUntil;
        final boolean tomorrow;

        Next(int index, String name, int minutesUntil, boolean tomorrow) {
            this.index = index;
            this.name = name;
            this.minutesUntil = minutesUntil;
            this.tomorrow = tomorrow;
        }
    }

    static final class Cache {
        final String start;
        final long fetchedAt;
        final List<Day> days;

        Cache(String start, long fetchedAt, List<Day> days) {
            this.start = start;
            this.fetchedAt = fetchedAt;
            this.days = days == null ? new ArrayList<Day>() : days;
        }
    }

    private Prayer() {
    }

    static String monthUrl(String datasetStart, int year, int month) {
        String first = String.format(Locale.ROOT, "%04d-%02d-01", year, month);
        int offset = Math.max(0, daysBetween(datasetStart, first));
        return ENDPOINT + "?resource_id=" + RESOURCE_ID + "&sort=Date&limit=32&offset=" + offset;
    }

    static String startUrl() {
        return ENDPOINT + "?resource_id=" + RESOURCE_ID + "&sort=Date&limit=1";
    }

    static int daysBetween(String from, String to) {
        int[] a = ymd(from), b = ymd(to);
        if (a == null || b == null) return 0;
        return julianDay(b[0], b[1], b[2]) - julianDay(a[0], a[1], a[2]);
    }

    /** CKAN datastore JSON: every object with a Date and the six MUIS times. */
    static List<Day> parse(String json) {
        List<Day> out = new ArrayList<>();
        if (json == null) return out;
        int at = 0;
        while (true) {
            int dateAt = json.indexOf("\"Date\"", at);
            if (dateAt < 0) break;
            int end = json.indexOf('}', dateAt);
            if (end < 0) end = Math.min(json.length(), dateAt + 400);
            String slice = json.substring(dateAt, end);
            Day day = parseRecord(slice);
            if (day != null) out.add(day);
            at = dateAt + 6;
        }
        return out;
    }

    static Day parseRecord(String json) {
        String date = quoted(json, "Date");
        if (date == null || date.length() < 10) return null;
        int[] min = new int[6];
        for (int i = 0; i < 6; i++) {
            String t = quoted(json, NAMES[i]);
            int m = parseHm(t, i >= 2);
            if (m < 0) return null;
            min[i] = m;
        }
        return new Day(date.substring(0, 10), min, false);
    }

    /**
     * HH:mm. Afternoon names on older MUIS rows are 12-hour without am/pm (Zohor 01:07 = 13:07).
     * {@code afternoon} adds 12 hours when the hour is 0–11.
     */
    static int parseHm(String text, boolean afternoon) {
        if (text == null) return -1;
        String s = text.trim();
        int colon = s.indexOf(':');
        if (colon < 1) return -1;
        try {
            int h = Integer.parseInt(s.substring(0, colon).trim());
            int m = Integer.parseInt(s.substring(colon + 1).trim().replaceAll("[^0-9].*", ""));
            if (afternoon && h < 12) h += 12;
            if (h == 24) h = 0;
            if (h < 0 || h > 23 || m < 0 || m > 59) return -1;
            return h * 60 + m;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static String formatTime(int minutes, boolean h24) {
        int m = ((minutes % (24 * 60)) + 24 * 60) % (24 * 60);
        int h = m / 60, min = m % 60;
        if (h24) return String.format(Locale.ROOT, "%02d:%02d", h, min);
        String ap = h >= 12 ? "pm" : "am";
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        return String.format(Locale.ROOT, "%d:%02d%s", h12, min, ap);
    }

    static Day find(List<Day> days, String date) {
        if (days == null || date == null) return null;
        for (Day d : days) {
            if (date.equals(d.date)) return d;
        }
        return null;
    }

    static Day dayFor(List<Day> days, String date) {
        Day hit = find(days, date);
        return hit != null ? hit : estimate(date);
    }

    /** Next prayer after {@code nowMin} (minutes from local midnight). After Isyak, tomorrow's Subuh. */
    static Next next(Day today, Day tomorrow, int nowMin) {
        if (today == null || today.minutes == null || today.minutes.length < 6) return null;
        for (int i = 0; i < 6; i++) {
            if (today.minutes[i] > nowMin) {
                return new Next(i, NAMES[i], today.minutes[i] - nowMin, false);
            }
        }
        Day subuh = tomorrow != null ? tomorrow : today;
        int until = 24 * 60 - nowMin + subuh.minutes[0];
        return new Next(0, NAMES[0], until, true);
    }

    static String countdown(Next n) {
        if (n == null) return "";
        int h = n.minutesUntil / 60, m = n.minutesUntil % 60;
        if (h > 0) return n.name + " in " + h + "h " + m + "m";
        return n.name + " in " + m + "m";
    }

    static String todayDate(long nowMs) {
        Calendar c = Calendar.getInstance(SGT);
        c.setTimeInMillis(nowMs);
        return String.format(Locale.ROOT, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static String plusDays(String date, int days) {
        int[] ymd = ymd(date);
        if (ymd == null) return date;
        int jd = julianDay(ymd[0], ymd[1], ymd[2]) + days;
        return dateFromJulian(jd);
    }

    static int nowMinutes(long nowMs) {
        Calendar c = Calendar.getInstance(SGT);
        c.setTimeInMillis(nowMs);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    static boolean fresh(Cache cache, long nowMs) {
        return cache != null && cache.fetchedAt > 0 && nowMs - cache.fetchedAt >= 0
                && nowMs - cache.fetchedAt < REFRESH_MS;
    }

    static Day estimate(String date) {
        int[] ymd = ymd(date);
        if (ymd == null) ymd = new int[] {2026, 12, 8};
        return new Day(date, compute(ymd[0], ymd[1], ymd[2]), true);
    }

    /** Astronomical times plus {@link #OFFSET_MIN}. Fajr 20°, Isha 18°, Shafi'i Asr (shadow = 1). */
    static int[] compute(int year, int month, int day) {
        double jd = julianDay(year, month, day) - 0.5; // 0h UT
        double D = jd - 2451545.0;
        double g = rad(357.529 + 0.98560028 * D);
        double q = 280.459 + 0.98564736 * D;
        double L = rad(q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g));
        double e = rad(23.439 - 0.00000036 * D);
        double ra = deg(Math.atan2(Math.cos(e) * Math.sin(L), Math.cos(L))) / 15.0;
        double decl = Math.asin(Math.sin(e) * Math.sin(L));
        double eqt = q / 15.0 - ra;
        while (eqt > 12) eqt -= 24;
        while (eqt < -12) eqt += 24;
        double lat = rad(LAT);
        double noon = 12 + TZ - LNG / 15.0 - eqt;
        double asrAlt = deg(Math.atan(1.0 / (1.0 + Math.tan(Math.abs(lat - decl)))));
        double sr = hourAngle(lat, decl, SUN_ALT);
        double fajr = hourAngle(lat, decl, -FAJR_DEG);
        double isha = hourAngle(lat, decl, -ISHA_DEG);
        double asr = hourAngle(lat, decl, asrAlt);
        double[] hours = {
                noon - fajr, noon - sr, noon, noon + asr, noon + sr, noon + isha
        };
        int[] out = new int[6];
        for (int i = 0; i < 6; i++) {
            out[i] = wrapMinutes((int) Math.round(hours[i] * 60.0) + OFFSET_MIN[i]);
        }
        return out;
    }

    static Cache load(File file) {
        if (file == null || !file.isFile()) return null;
        try (BufferedReader in = new BufferedReader(new FileReader(file))) {
            String start = null;
            long fetched = 0;
            List<Day> days = new ArrayList<>();
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("start=")) start = line.substring(6).trim();
                else if (line.startsWith("fetched=")) {
                    try {
                        fetched = Long.parseLong(line.substring(8).trim());
                    } catch (NumberFormatException ignored) {
                    }
                } else {
                    Day d = parseLine(line);
                    if (d != null) days.add(d);
                }
            }
            if (days.isEmpty() && start == null) return null;
            return new Cache(start, fetched, days);
        } catch (Exception e) {
            return null;
        }
    }

    static void save(File file, Cache cache) throws java.io.IOException {
        if (file == null || cache == null) return;
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        try (BufferedWriter out = new BufferedWriter(new FileWriter(file))) {
            out.write("# muis v1\n");
            if (cache.start != null) out.write("start=" + cache.start + "\n");
            out.write("fetched=" + cache.fetchedAt + "\n");
            for (Day d : cache.days) {
                out.write(d.date);
                for (int i = 0; i < 6; i++) {
                    out.write(',');
                    out.write(Integer.toString(d.minutes[i]));
                }
                out.write(d.estimate ? ",est\n" : "\n");
            }
        }
    }

    private static Day parseLine(String line) {
        String[] p = line.split(",");
        if (p.length < 7) return null;
        int[] min = new int[6];
        try {
            for (int i = 0; i < 6; i++) min[i] = Integer.parseInt(p[i + 1].trim());
        } catch (NumberFormatException e) {
            return null;
        }
        boolean est = p.length > 7 && "est".equals(p[7].trim());
        return new Day(p[0].trim(), min, est);
    }

    private static String quoted(String json, String key) {
        int at = json.indexOf("\"" + key + "\"");
        if (at < 0) return null;
        int colon = json.indexOf(':', at + key.length() + 2);
        if (colon < 0) return null;
        int q = json.indexOf('"', colon + 1);
        if (q < 0) return null;
        int end = json.indexOf('"', q + 1);
        if (end < 0) return null;
        return json.substring(q + 1, end);
    }

    private static int[] ymd(String date) {
        if (date == null || date.length() < 10) return null;
        try {
            return new int[] {
                    Integer.parseInt(date.substring(0, 4)),
                    Integer.parseInt(date.substring(5, 7)),
                    Integer.parseInt(date.substring(8, 10))
            };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Gregorian → Julian day number (noon). */
    static int julianDay(int y, int m, int d) {
        int a = (14 - m) / 12;
        int yy = y + 4800 - a;
        int mm = m + 12 * a - 3;
        return d + (153 * mm + 2) / 5 + 365 * yy + yy / 4 - yy / 100 + yy / 400 - 32045;
    }

    private static String dateFromJulian(int jdn) {
        int a = jdn + 32044;
        int b = (4 * a + 3) / 146097;
        int c = a - (146097 * b) / 4;
        int d = (4 * c + 3) / 1461;
        int e = c - (1461 * d) / 4;
        int m = (5 * e + 2) / 153;
        int day = e - (153 * m + 2) / 5 + 1;
        int month = m + 3 - 12 * (m / 10);
        int year = 100 * b + d - 4800 + m / 10;
        return String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, day);
    }

    private static double hourAngle(double lat, double decl, double altDeg) {
        double alt = rad(altDeg);
        double cosH = (Math.sin(alt) - Math.sin(lat) * Math.sin(decl)) / (Math.cos(lat) * Math.cos(decl));
        if (cosH < -1) cosH = -1;
        if (cosH > 1) cosH = 1;
        return deg(Math.acos(cosH)) / 15.0;
    }

    private static int wrapMinutes(int m) {
        int day = 24 * 60;
        m %= day;
        if (m < 0) m += day;
        return m;
    }

    private static double rad(double deg) {
        return deg * Math.PI / 180.0;
    }

    private static double deg(double rad) {
        return rad * 180.0 / Math.PI;
    }
}
