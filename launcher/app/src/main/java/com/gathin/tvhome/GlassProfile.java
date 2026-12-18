package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Per-TV look. Default is the current Glass home. {@code alfie} is Alfie's bedroom
 * PRISM+ (same HUD as fan, city video). {@code fan} is Fan's bedroom PRISM+ (Jarvis
 * HUD). {@code living} is the living-room PRISM+ and master-bedroom Xiaomi (same HUD,
 * cats video). Stored in app prefs so {@code adb install -r} keeps it. Set with:
 * {@code adb shell am start -n com.gathin.tvhome/.MainActivity --es glass_profile alfie}
 * Switch back with {@code --es glass_profile default}.
 */
final class GlassProfile {

    static final String PREFS = "glass_profile";
    static final String KEY = "name";
    static final String EXTRA = "glass_profile";
    static final String ACTION = "com.gathin.tvhome.SET_PROFILE";
    static final String ALFIE = "alfie";
    static final String FAN = "fan";
    static final String LIVING = "living";
    static final String DEFAULT = "";

    /** One installed package per slot; missing slots are skipped. Last slot is Play Store as Apps. */
    static final String[][] DOCK_SLOTS = {
            {"com.netflix.ninja"},
            {"com.google.android.youtube.tv"},
            {"com.disney.disneyplus", "in.startv.hotstar.dplus", "in.startv.hotstar.tv",
                    "in.startv.hotstar", "com.disney.starplus", "com.disneyplus.mea",
                    "com.disneyplus.ph"},
            {"com.wbd.stream", "com.wbd.beam", "com.hbo.hbonow", "com.hbo.hbomax",
                    "com.hbo.go", "com.warnerbros.hbomax", "com.wbd.hbomax"},
            {"com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"},
            {"com.bilibili.bilithv", "tv.danmaku.bili", "com.bilibili.ott",
                    "com.bilibili.app.in", "com.bstar.intl", "com.bilibili.tv",
                    "com.bilibili.app.tv", "tv.danmaku.bilibilihd"},
            {"com.android.vending"},
    };

    private GlassProfile() {
    }

    /** Writes the extra if present. True when the stored name changed. */
    static boolean applyIntent(Context ctx, Intent intent) {
        if (ctx == null || intent == null) return false;
        String raw = intent.getStringExtra(EXTRA);
        if (raw == null) raw = intent.getStringExtra("profile");
        if (raw == null) return false;
        String next = normalize(raw);
        if (next.equals(get(ctx))) return false;
        set(ctx, next);
        return true;
    }

    static void set(Context ctx, String name) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, normalize(name)).commit();
    }

    static String get(Context ctx) {
        if (ctx == null) return DEFAULT;
        try {
            return normalize(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY, DEFAULT));
        } catch (RuntimeException e) {
            return DEFAULT;
        }
    }

    static boolean isAlfie(Context ctx) {
        return ALFIE.equals(get(ctx));
    }

    static boolean isFan(Context ctx) {
        return FAN.equals(get(ctx));
    }

    static boolean isLiving(Context ctx) {
        return LIVING.equals(get(ctx));
    }

    /** Fan, living or Alfie: cyan HUD, 6-icon rail, video bed. */
    static boolean fanHud(Context ctx) {
        return isFan(ctx) || isLiving(ctx) || isAlfie(ctx);
    }

    /** Alfie, Fan or living: labelled dock + Continue Watching, no default grid/MUIS. */
    static boolean hudHome(Context ctx) {
        return isAlfie(ctx) || fanHud(ctx);
    }

    static boolean prayerEnabled(boolean configOn, boolean hidePrayer) {
        return configOn && !hidePrayer;
    }

    static String normalize(String name) {
        if (name == null) return DEFAULT;
        String n = name.trim().toLowerCase(Locale.ROOT);
        if (ALFIE.equals(n)) return ALFIE;
        if (FAN.equals(n)) return FAN;
        if (LIVING.equals(n)) return LIVING;
        return DEFAULT;
    }

    static int clockLayout(Context ctx) {
        if (isLiving(ctx)) return R.layout.dream_clock_living;
        return hudHome(ctx) ? R.layout.dream_clock_alfie : R.layout.dream_clock;
    }

    /** First installed package in each slot. Empty when none of the apps are on the TV. */
    static List<String> dockPackages(Context ctx) {
        List<String> out = new ArrayList<>();
        if (ctx == null) return out;
        PackageManager pm = ctx.getPackageManager();
        for (String[] slot : DOCK_SLOTS) {
            for (String pkg : slot) {
                if (installed(pm, pkg)) {
                    out.add(pkg);
                    break;
                }
            }
        }
        return out;
    }

    static boolean installed(PackageManager pm, String pkg) {
        if (pm == null || pkg == null || pkg.isEmpty()) return false;
        try {
            pm.getApplicationInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return false;
        }
    }
}
