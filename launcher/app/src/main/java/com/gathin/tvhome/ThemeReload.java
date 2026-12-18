package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;

/** ThemeProvider tells Home a theme file was written, so wallpapers reload without a force-stop. */
final class ThemeReload {

    static final String ACTION = "com.gathin.tvhome.action.THEME_CHANGED";
    static final String EXTRA_PATH = "path";

    private ThemeReload() {
    }

    static void notify(Context context, String path) {
        if (context == null) return;
        context.sendBroadcast(new Intent(ACTION).setPackage(context.getPackageName())
                .putExtra(EXTRA_PATH, path == null ? "" : path));
    }

    static boolean wallpapersOnly(String path) {
        return path != null && (path.equals(ThemeFiles.WALLPAPERS) || path.startsWith(ThemeFiles.WALLPAPERS + "/")
                || path.equals(Config.WALLPAPER_NAME));
    }
}
