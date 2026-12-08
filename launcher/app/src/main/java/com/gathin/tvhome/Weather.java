package com.gathin.tvhome;

import java.util.Locale;

/**
 * Open-Meteo weather for Home's widget and the clock screen: no API key. Parsing is plain string
 * walks so JVM tests never hit android.jar JSON stubs.
 */
final class Weather {

    static final long REFRESH_MS = 30 * 60_000L;
    static final long CACHE_MS = 3 * 60 * 60_000L;
    static final String PREFS = "weather";
    static final String KEY_JSON = "json";
    static final String KEY_AT = "at";
    static final String DEFAULT_TIMEZONE = "Asia/Singapore";

    static final class Snapshot {
        final int tempC;
        final int code;
        final int highC;
        final int lowC;
        final long fetchedAt;

        Snapshot(int tempC, int code, int highC, int lowC, long fetchedAt) {
            this.tempC = tempC;
            this.code = code;
            this.highC = highC;
            this.lowC = lowC;
            this.fetchedAt = fetchedAt;
        }
    }

    private Weather() {
    }

    static String url(double latitude, double longitude, String timezone) {
        String tz = timezone == null || timezone.isEmpty() ? DEFAULT_TIMEZONE : timezone;
        return String.format(Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                        + "&current=temperature_2m,weather_code"
                        + "&daily=temperature_2m_max,temperature_2m_min&timezone=%s",
                latitude, longitude, tz);
    }

    /** Current temp, WMO code and today's high/low, or null when the body is not a forecast. */
    static Snapshot parse(String json, long fetchedAt) {
        if (json == null) return null;
        int currentAt = json.indexOf("\"current\"");
        int dailyAt = json.indexOf("\"daily\"");
        if (currentAt < 0) return null;
        String current = json.substring(currentAt, dailyAt > currentAt ? dailyAt : json.length());
        Double temp = numberAfter(current, "temperature_2m");
        Double code = numberAfter(current, "weather_code");
        if (temp == null || code == null) return null;
        int high = temp.intValue(), low = temp.intValue();
        if (dailyAt >= 0) {
            String daily = json.substring(dailyAt);
            Double max = numberAfter(daily, "temperature_2m_max");
            Double min = numberAfter(daily, "temperature_2m_min");
            if (max != null) high = (int) Math.round(max);
            if (min != null) low = (int) Math.round(min);
        }
        return new Snapshot((int) Math.round(temp), (int) Math.round(code), high, low, fetchedAt);
    }

    static boolean fresh(Snapshot snap, long now) {
        return snap != null && now - snap.fetchedAt >= 0 && now - snap.fetchedAt <= CACHE_MS;
    }

    /** WMO weather_code → short English label. */
    static String label(int code) {
        switch (code) {
            case 0: return "Clear";
            case 1: return "Mostly clear";
            case 2: return "Partly cloudy";
            case 3: return "Cloudy";
            case 45: case 48: return "Fog";
            case 51: case 53: case 55: return "Drizzle";
            case 56: case 57: return "Freezing drizzle";
            case 61: return "Light rain";
            case 63: return "Rain";
            case 65: return "Heavy rain";
            case 66: case 67: return "Freezing rain";
            case 71: return "Light snow";
            case 73: return "Snow";
            case 75: return "Heavy snow";
            case 77: return "Snow grains";
            case 80: case 81: case 82: return "Showers";
            case 85: case 86: return "Snow showers";
            default: return code >= 95 ? "Thunderstorm" : "Cloudy";
        }
    }

    /** sun, cloud, rain, snow, storm or fog — for the widget/clock icon. */
    static String icon(int code) {
        if (code == 45 || code == 48) return "fog";
        if (code >= 95) return "storm";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "snow";
        if (code >= 51) return "rain";
        if (code >= 2) return "cloud";
        return "sun";
    }

    static String line(Snapshot snap) {
        if (snap == null) return "";
        return snap.tempC + "°  " + label(snap.code) + "  " + snap.highC + "°/" + snap.lowC + "°";
    }

    static int iconColor(String kind) {
        if ("sun".equals(kind)) return 0xFFFFC14A;
        if ("rain".equals(kind)) return 0xFF6EC1FF;
        if ("snow".equals(kind)) return 0xFFE8F4FF;
        if ("storm".equals(kind)) return 0xFFB388FF;
        if ("fog".equals(kind)) return 0xFFB0B8C0;
        return 0xFFC5CDD6;
    }

    /** True for every kind {@link WeatherIcon} draws as a glyph, not a plain oval. */
    static boolean hasGlyph(String kind) {
        return "sun".equals(kind) || "cloud".equals(kind) || "rain".equals(kind)
                || "snow".equals(kind) || "storm".equals(kind) || "fog".equals(kind);
    }

    private static Double numberAfter(String json, String key) {
        int at = json.indexOf("\"" + key + "\"");
        if (at < 0) return null;
        int colon = json.indexOf(':', at + key.length() + 2);
        if (colon < 0) return null;
        int i = colon + 1;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '-' || c == '.' || (c >= '0' && c <= '9')) break;
            i++;
        }
        int end = i;
        if (end < json.length() && json.charAt(end) == '-') end++;
        while (end < json.length()) {
            char c = json.charAt(end);
            if ((c >= '0' && c <= '9') || c == '.') end++;
            else break;
        }
        if (end == i) return null;
        try {
            return Double.parseDouble(json.substring(i, end));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
