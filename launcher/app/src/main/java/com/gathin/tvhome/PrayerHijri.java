package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.icu.util.IslamicCalendar;
import android.os.Build;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Hijri date via {@link IslamicCalendar} Umm al-Qura, Singapore Malay month names
 * (e.g. "28 Jamadilakhir 1448H"). Missing ICU yields an empty string.
 */
final class PrayerHijri {

    static final String[] MONTHS = {
            "Muharram", "Safar", "Rabiulawal", "Rabiulakhir",
            "Jamadilawal", "Jamadilakhir", "Rejab", "Syaaban",
            "Ramadan", "Syawal", "Zulkaedah", "Zulhijjah"
    };

    private PrayerHijri() {
    }

    static String format(String yyyyMmDd) {
        int[] ymd = parts(yyyyMmDd);
        return ymd == null ? "" : format(ymd[0], ymd[1], ymd[2]);
    }

    static String format(int year, int month, int day) {
        try {
            Calendar g = Calendar.getInstance(Prayer.SGT);
            g.clear();
            g.set(year, month - 1, day, 12, 0, 0);
            return format(g.getTime());
        } catch (RuntimeException e) {
            return "";
        }
    }

    @SuppressLint("NewApi")
    static String format(Date date) {
        if (date == null || Build.VERSION.SDK_INT < 24) return "";
        try {
            IslamicCalendar isl = new IslamicCalendar();
            isl.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
            isl.setTime(date);
            int d = isl.get(IslamicCalendar.DAY_OF_MONTH);
            int m = isl.get(IslamicCalendar.MONTH);
            int y = isl.get(IslamicCalendar.YEAR);
            if (m < 0 || m >= MONTHS.length) return "";
            return String.format(Locale.ROOT, "%d %s %dH", d, MONTHS[m], y);
        } catch (Throwable e) {
            return "";
        }
    }

    private static int[] parts(String date) {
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
}
