package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Open-Meteo weather for Home's widget and the clock screen: no API key. Parsing is plain string
 * walks so JVM tests never hit android.jar JSON stubs.
 */
final class Weather {

    static final String TAG = "GlassWeather";
    static final long REFRESH_MS = 30 * 60_000L;
    static final long CACHE_MS = 3 * 60 * 60_000L;
    /** Backoff after a failed fetch, then {@link #REFRESH_MS}. */
    static final long[] RETRY_MS = {2_000L, 8_000L, 30_000L};
    static final String PREFS = "weather";
    static final String KEY_JSON = "json";
    static final String KEY_AQ = "aq";
    static final String KEY_AT = "at";
    static final String KEY_PLACE = "place";
    static final String DEFAULT_TIMEZONE = "Asia/Singapore";
    static final int HOURS = 5;

    static final class Hour {
        final String label;
        final int tempC;
        final int code;

        Hour(String label, int tempC, int code) {
            this.label = label;
            this.tempC = tempC;
            this.code = code;
        }
    }

    static final class Snapshot {
        final int tempC;
        final int code;
        final int highC;
        final int lowC;
        final long fetchedAt;
        final boolean day;
        final String observedAt;
        final Integer windKmh;
        final Integer humidityPct;
        final Integer visibilityKm;
        final Integer usAqi;
        final Hour[] hours;
        final Integer feelsLikeC;
        final Integer uvIndex;

        Snapshot(int tempC, int code, int highC, int lowC, long fetchedAt) {
            this(tempC, code, highC, lowC, fetchedAt, true, null, null, null, null, null, new Hour[0], null, null);
        }

        Snapshot(int tempC, int code, int highC, int lowC, long fetchedAt, boolean day, String observedAt,
                 Integer windKmh, Integer humidityPct, Integer visibilityKm, Integer usAqi, Hour[] hours) {
            this(tempC, code, highC, lowC, fetchedAt, day, observedAt, windKmh, humidityPct, visibilityKm,
                    usAqi, hours, null, null);
        }

        Snapshot(int tempC, int code, int highC, int lowC, long fetchedAt, boolean day, String observedAt,
                 Integer windKmh, Integer humidityPct, Integer visibilityKm, Integer usAqi, Hour[] hours,
                 Integer feelsLikeC, Integer uvIndex) {
            this.tempC = tempC;
            this.code = code;
            this.highC = highC;
            this.lowC = lowC;
            this.fetchedAt = fetchedAt;
            this.day = day;
            this.observedAt = observedAt;
            this.windKmh = windKmh;
            this.humidityPct = humidityPct;
            this.visibilityKm = visibilityKm;
            this.usAqi = usAqi;
            this.hours = hours == null ? new Hour[0] : hours;
            this.feelsLikeC = feelsLikeC;
            this.uvIndex = uvIndex;
        }

        Snapshot withAqi(Integer aqi) {
            return new Snapshot(tempC, code, highC, lowC, fetchedAt, day, observedAt,
                    windKmh, humidityPct, visibilityKm, aqi, hours, feelsLikeC, uvIndex);
        }
    }

    private Weather() {
    }

    static String url(double latitude, double longitude, String timezone) {
        String tz = timezone == null || timezone.isEmpty() ? DEFAULT_TIMEZONE : timezone;
        return String.format(Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                        + "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,relative_humidity_2m,is_day,uv_index"
                        + "&hourly=temperature_2m,weather_code,visibility&forecast_hours=6"
                        + "&daily=temperature_2m_max,temperature_2m_min,uv_index_max&timezone=%s",
                latitude, longitude, tz);
    }

    static String aqUrl(double latitude, double longitude) {
        return String.format(Locale.ROOT,
                "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.2f&longitude=%.2f&current=us_aqi",
                latitude, longitude);
    }

    /** Current temp, WMO code and today's high/low, or null when the body is not a forecast. */
    static Snapshot parse(String json, long fetchedAt) {
        if (json == null) return null;
        int currentAt = json.indexOf("\"current\"");
        int hourlyAt = json.indexOf("\"hourly\"");
        int dailyAt = json.indexOf("\"daily\"");
        if (currentAt < 0) return null;
        int currentEnd = json.length();
        if (hourlyAt > currentAt) currentEnd = Math.min(currentEnd, hourlyAt);
        if (dailyAt > currentAt) currentEnd = Math.min(currentEnd, dailyAt);
        String current = json.substring(currentAt, currentEnd);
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
        Integer wind = roundOrNull(numberAfter(current, "wind_speed_10m"));
        Integer humidity = roundOrNull(numberAfter(current, "relative_humidity_2m"));
        Integer feels = roundOrNull(numberAfter(current, "apparent_temperature"));
        Integer uv = roundOrNull(numberAfter(current, "uv_index"));
        if (uv == null && dailyAt >= 0) {
            uv = roundOrNull(numberAfter(json.substring(dailyAt), "uv_index_max"));
        }
        Double isDay = numberAfter(current, "is_day");
        boolean day = isDay == null || isDay >= 0.5;
        String observedAt = hm(stringAfter(current, "time"));
        Hour[] hours = new Hour[0];
        Integer visibilityKm = null;
        if (hourlyAt >= 0) {
            int hourlyEnd = dailyAt > hourlyAt ? dailyAt : json.length();
            String hourly = json.substring(hourlyAt, hourlyEnd);
            hours = sliceHours(hourly, stringAfter(current, "time"), HOURS);
            visibilityKm = visibilityKm(hourly);
        }
        return new Snapshot((int) Math.round(temp), (int) Math.round(code), high, low, fetchedAt,
                day, observedAt, wind, humidity, visibilityKm, null, hours, feels, uv);
    }

    static Integer parseAqi(String json) {
        if (json == null) return null;
        int currentAt = json.indexOf("\"current\"");
        if (currentAt < 0) return null;
        return roundOrNull(numberAfter(json.substring(currentAt), "us_aqi"));
    }

    static boolean fresh(Snapshot snap, long now) {
        return snap != null && now - snap.fetchedAt >= 0 && now - snap.fetchedAt <= CACHE_MS;
    }

    /**
     * Last successful Open-Meteo parse, even if older than {@link #CACHE_MS}.
     * Cold boot and a failed fetch show this instead of a blank pill.
     */
    static Snapshot lastKnown(Context ctx) {
        if (ctx == null) return null;
        try {
            SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            Snapshot snap = parse(p.getString(KEY_JSON, null), p.getLong(KEY_AT, 0));
            if (snap == null) return null;
            return snap.withAqi(parseAqi(p.getString(KEY_AQ, null)));
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String lastPlace(Context ctx, String fallback) {
        if (ctx == null) return fallback == null ? "" : fallback;
        try {
            String place = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_PLACE, null);
            if (place != null && !place.isEmpty()) return place;
        } catch (RuntimeException ignored) {
        }
        return fallback == null ? "" : fallback;
    }

    static void save(Context ctx, String json, String aq, long at, String place) {
        if (ctx == null || json == null) return;
        try {
            SharedPreferences.Editor edit = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_JSON, json)
                    .putLong(KEY_AT, at);
            if (aq != null) edit.putString(KEY_AQ, aq);
            if (place != null) edit.putString(KEY_PLACE, place);
            edit.apply();
        } catch (RuntimeException ignored) {
        }
    }

    static boolean stale(Snapshot snap, long now) {
        return snap == null || !fresh(snap, now);
    }

    static long retryDelayMs(int failCount) {
        if (failCount <= 0) return REFRESH_MS;
        int i = Math.min(failCount - 1, RETRY_MS.length - 1);
        return RETRY_MS[i];
    }

    static void logFail(String why, Exception e) {
        try {
            if (e == null) Log.w(TAG, why);
            else Log.w(TAG, why, e);
        } catch (RuntimeException ignored) {
        }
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

    /** sun, moon, cloud, rain, snow, storm or fog — for the widget/clock icon. */
    static String icon(int code) {
        return icon(code, true);
    }

    static String icon(int code, boolean day) {
        if (code == 45 || code == 48) return "fog";
        if (code >= 95) return "storm";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "snow";
        if (code >= 51) return "rain";
        if (code >= 2) return "cloud";
        return day ? "sun" : "moon";
    }

    static int iconRes(int code, boolean day) {
        switch (icon(code, day)) {
            case "moon": return R.drawable.ic_wx_moon;
            case "cloud": return R.drawable.ic_wx_cloud;
            case "rain": return R.drawable.ic_wx_rain;
            case "snow": return R.drawable.ic_wx_snow;
            case "storm": return R.drawable.ic_wx_storm;
            case "fog": return R.drawable.ic_wx_fog;
            default: return R.drawable.ic_wx_sun;
        }
    }

    static String line(Snapshot snap) {
        if (snap == null) return "";
        return snap.tempC + "°  " + label(snap.code) + "  " + snap.highC + "°/" + snap.lowC + "°";
    }

    static String conditionLine(Snapshot snap) {
        if (snap == null) return "";
        String cond = label(snap.code);
        if (snap.observedAt == null || snap.observedAt.isEmpty()) return cond;
        return cond + " · " + snap.observedAt;
    }

    /** Compact UV / AQI line for Alfie home and clock. Empty when both readings are missing. */
    static String uvAqiLine(Snapshot snap) {
        if (snap == null) return "";
        String uv = snap.uvIndex == null ? "" : "UV " + snap.uvIndex;
        String aqi = snap.usAqi == null ? "" : "AQI " + snap.usAqi;
        if (uv.isEmpty()) return aqi;
        if (aqi.isEmpty()) return uv;
        return uv + " · " + aqi;
    }

    static int iconColor(String kind) {
        if ("sun".equals(kind) || "moon".equals(kind)) return 0xFFFFC14A;
        if ("rain".equals(kind)) return 0xFF6EC1FF;
        if ("snow".equals(kind)) return 0xFFE8F4FF;
        if ("storm".equals(kind)) return 0xFFB388FF;
        if ("fog".equals(kind)) return 0xFFB0B8C0;
        return 0xFFC5CDD6;
    }

    /** True for every kind that has a vector drawable (ic_wx_*). */
    static boolean hasGlyph(String kind) {
        return "sun".equals(kind) || "moon".equals(kind) || "cloud".equals(kind) || "rain".equals(kind)
                || "snow".equals(kind) || "storm".equals(kind) || "fog".equals(kind);
    }

    static Hour[] sliceHours(String hourly, String currentTime, int count) {
        String[] times = stringsArray(hourly, "time");
        double[] temps = numbersArray(hourly, "temperature_2m");
        double[] codes = numbersArray(hourly, "weather_code");
        if (times.length == 0 || temps.length == 0 || codes.length == 0) return new Hour[0];
        int start = 0;
        if (currentTime != null) {
            for (int i = 0; i < times.length; i++) {
                if (times[i].compareTo(currentTime) <= 0) start = i + 1;
            }
        }
        List<Hour> out = new ArrayList<>();
        int n = Math.min(times.length, Math.min(temps.length, codes.length));
        for (int i = start; i < n && out.size() < count; i++) {
            String label = hm(times[i]);
            if (label.length() >= 2) label = label.substring(0, 2);
            out.add(new Hour(label, (int) Math.round(temps[i]), (int) Math.round(codes[i])));
        }
        return out.toArray(new Hour[0]);
    }

    private static Integer visibilityKm(String hourly) {
        double[] vis = numbersArray(hourly, "visibility");
        if (vis.length == 0) return null;
        double metres = vis[0];
        return (int) Math.round(metres >= 100 ? metres / 1000.0 : metres);
    }

    static String hm(String iso) {
        if (iso == null) return "";
        int t = iso.indexOf('T');
        if (t < 0 || t + 6 > iso.length()) return "";
        return iso.substring(t + 1, t + 6);
    }

    private static Integer roundOrNull(Double value) {
        return value == null ? null : (int) Math.round(value);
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

    private static String stringAfter(String json, String key) {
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

    static double[] numbersArray(String json, String key) {
        String body = arrayBody(json, key);
        if (body == null) return new double[0];
        List<Double> values = new ArrayList<>();
        int i = 0;
        while (i < body.length()) {
            char c = body.charAt(i);
            if (c == '-' || c == '.' || (c >= '0' && c <= '9')) {
                int end = i + 1;
                while (end < body.length()) {
                    char d = body.charAt(end);
                    if ((d >= '0' && d <= '9') || d == '.' || d == '-') end++;
                    else break;
                }
                try {
                    values.add(Double.parseDouble(body.substring(i, end)));
                } catch (NumberFormatException ignored) {
                }
                i = end;
            } else {
                i++;
            }
        }
        double[] out = new double[values.size()];
        for (int n = 0; n < values.size(); n++) out[n] = values.get(n);
        return out;
    }

    static String[] stringsArray(String json, String key) {
        String body = arrayBody(json, key);
        if (body == null) return new String[0];
        List<String> values = new ArrayList<>();
        int i = 0;
        while (i < body.length()) {
            int q = body.indexOf('"', i);
            if (q < 0) break;
            int end = body.indexOf('"', q + 1);
            if (end < 0) break;
            values.add(body.substring(q + 1, end));
            i = end + 1;
        }
        return values.toArray(new String[0]);
    }

    private static String arrayBody(String json, String key) {
        int at = json.indexOf("\"" + key + "\"");
        if (at < 0) return null;
        int bracket = json.indexOf('[', at + key.length() + 2);
        if (bracket < 0) return null;
        int end = json.indexOf(']', bracket + 1);
        if (end < 0) return null;
        return json.substring(bracket + 1, end);
    }
}
