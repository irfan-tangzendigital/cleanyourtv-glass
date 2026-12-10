package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.net.Uri;
import android.util.Log;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Continue Watching for the alfie profile. Prefers Android TV Watch Next rows (Netflix/YouTube
 * publish them). If the TV denies EPG access or the table is empty, uses apps Home actually
 * opened ({@link LastOpened}). If that is empty too, uses installed launchable apps so the row
 * is never missing. Never invents posters.
 */
final class WatchNext {

    static final int WATCH_NEXT = 1, RECENT = 2, INSTALLED = 3, EMPTY = 0;
    static final String TAG = "GlassCW";

    static final String PERMISSION_EPG = "com.android.providers.tv.permission.READ_EPG_DATA";
    static final String PERMISSION_WATCHED = "com.android.providers.tv.permission.ACCESS_WATCHED_PROGRAMS";
    static final String PERMISSION_LISTINGS = "android.permission.READ_TV_LISTINGS";

    /** Last GlassCW line, for tests. */
    static String lastLog = "";

    static final class Item {
        final String title;
        final String episode;
        final String posterUri;
        final String intentUri;
        final String pkg;
        final long positionMs;
        final long durationMs;
        final boolean recentApp;

        Item(String title, String episode, String posterUri, String intentUri, String pkg,
             long positionMs, long durationMs, boolean recentApp) {
            this.title = title == null ? "" : title;
            this.episode = episode == null ? "" : episode;
            this.posterUri = posterUri;
            this.intentUri = intentUri;
            this.pkg = pkg;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
            this.recentApp = recentApp;
        }

        float progress() {
            return durationMs > 0 ? Math.max(0f, Math.min(1f, positionMs / (float) durationMs)) : -1f;
        }
    }

    private WatchNext() {
    }

    /** Which row to show. JVM tests need no ContentResolver. */
    static int path(int programCount, int recentCount, int installedCount) {
        if (programCount > 0) return WATCH_NEXT;
        if (recentCount > 0) return RECENT;
        if (installedCount > 0) return INSTALLED;
        return EMPTY;
    }

    /** @deprecated tests that still pass the old canRead flag. */
    @Deprecated
    static int path(boolean canRead, int programCount, int recentCount) {
        if (canRead && programCount > 0) return WATCH_NEXT;
        if (recentCount > 0) return RECENT;
        return EMPTY;
    }

    static boolean canRead(Context ctx) {
        if (ctx == null) return false;
        return granted(ctx, PERMISSION_EPG)
                || granted(ctx, PERMISSION_WATCHED)
                || granted(ctx, PERMISSION_LISTINGS);
    }

    static boolean granted(Context ctx, String permission) {
        try {
            return ctx.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static List<Item> load(Context ctx, int max) {
        Query q = queryPrograms(ctx, max);
        List<Item> recent = recentItems(ctx, max);
        List<Item> installed = installedItems(ctx, max);
        int p = path(q.items.size(), recent.size(), installed.size());
        List<Item> out;
        String source;
        if (p == WATCH_NEXT) {
            out = q.items;
            source = "WATCH_NEXT";
        } else if (p == RECENT) {
            out = recent;
            source = "RECENT";
        } else if (p == INSTALLED) {
            out = installed;
            source = "INSTALLED";
        } else {
            out = new ArrayList<>();
            source = "EMPTY";
        }
        lastLog = "source=" + source + " n=" + out.size() + " watchNext=" + q.status;
        try {
            Log.i(TAG, lastLog);
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    static final class Query {
        final List<Item> items = new ArrayList<>();
        String status = "count=0";
    }

    static Query queryPrograms(Context ctx, int max) {
        Query q = new Query();
        if (ctx == null || max <= 0) {
            q.status = "count=0";
            return q;
        }
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(
                    TvContract.WatchNextPrograms.CONTENT_URI,
                    new String[]{
                            TvContract.WatchNextPrograms.COLUMN_TITLE,
                            TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE,
                            TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,
                            TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
                            TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME,
                            TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
                            TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS,
                    },
                    null, null, null);
            if (c == null) {
                q.status = "null";
                return q;
            }
            while (c.moveToNext() && q.items.size() < max) {
                String title = str(c, 0);
                if (title.isEmpty()) continue;
                q.items.add(new Item(title, str(c, 1), str(c, 2), str(c, 3), str(c, 4),
                        c.getLong(5), c.getLong(6), false));
            }
            q.status = "count=" + q.items.size();
        } catch (SecurityException e) {
            q.status = "SecurityException";
        } catch (RuntimeException e) {
            q.status = e.getClass().getSimpleName();
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (RuntimeException ignored) {
                }
            }
        }
        return q;
    }

    static List<Item> recentItems(Context ctx, int max) {
        List<Item> out = new ArrayList<>();
        for (String pkg : LastOpened.recent(ctx, max)) {
            out.add(appItem(ctx, pkg, true));
        }
        return out;
    }

    static List<Item> installedItems(Context ctx, int max) {
        List<Item> out = new ArrayList<>();
        if (ctx == null || max <= 0) return out;
        for (String pkg : launchablePackages(ctx)) {
            if (pkg.equals(ctx.getPackageName())) continue;
            out.add(appItem(ctx, pkg, true));
            if (out.size() >= max) break;
        }
        return out;
    }

    static List<String> launchablePackages(Context ctx) {
        List<String> out = new ArrayList<>();
        if (ctx == null) return out;
        Set<String> seen = new LinkedHashSet<>();
        PackageManager pm = ctx.getPackageManager();
        String self = ctx.getPackageName();
        try {
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                List<ResolveInfo> found = pm.queryIntentActivities(
                        new Intent(Intent.ACTION_MAIN).addCategory(cat), 0);
                for (ResolveInfo ri : found) {
                    if (ri.activityInfo == null || !ri.activityInfo.exported) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg == null || pkg.equals(self) || !seen.add(pkg)) continue;
                    out.add(pkg);
                }
            }
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    private static Item appItem(Context ctx, String pkg, boolean recentApp) {
        String label = pkg;
        try {
            CharSequence name = ctx.getPackageManager().getApplicationLabel(
                    ctx.getPackageManager().getApplicationInfo(pkg, 0));
            if (name != null && name.length() > 0) label = name.toString();
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
        }
        return new Item(label, "", null, null, pkg, 0, 0, recentApp);
    }

    static Intent openIntent(Context ctx, Item item) {
        if (item == null) return null;
        if (item.intentUri != null && !item.intentUri.isEmpty()) {
            try {
                Intent i = Intent.parseUri(item.intentUri, Intent.URI_INTENT_SCHEME);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (ctx.getPackageManager().resolveActivity(i, 0) != null) return i;
            } catch (Exception ignored) {
            }
        }
        if (item.pkg == null || item.pkg.isEmpty()) return null;
        Intent leanback = ctx.getPackageManager().getLeanbackLaunchIntentForPackage(item.pkg);
        if (leanback != null) {
            leanback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return leanback;
        }
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(item.pkg);
        if (launch != null) launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return launch;
    }

    static Uri poster(Item item) {
        if (item == null || item.posterUri == null || item.posterUri.isEmpty()) return null;
        try {
            return Uri.parse(item.posterUri);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String str(Cursor c, int i) {
        try {
            if (c.isNull(i)) return "";
            String s = c.getString(i);
            return s == null ? "" : s;
        } catch (RuntimeException e) {
            return "";
        }
    }
}
