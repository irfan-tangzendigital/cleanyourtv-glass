package com.gathin.tvhome;

import android.content.ActivityNotFoundException;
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
import java.util.Locale;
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
    /** {@link TvContract.WatchNextPrograms} type column. */
    static final int TYPE_CONTINUE = 0, TYPE_NEXT = 1, TYPE_NEW = 2, TYPE_WATCHLIST = 3,
            TYPE_UNKNOWN = -1;
    static final String SRC_WATCH_NEXT = "watch_next";
    static final String SRC_PREVIEW = "preview";
    static final String SRC_RECENT = "recent";
    static final String SRC_INSTALLED = "installed";
    static final Uri PREVIEW_URI = Uri.parse("content://android.media.tv/preview_program");

    static final String PERMISSION_EPG = "com.android.providers.tv.permission.READ_EPG_DATA";
    static final String PERMISSION_WATCHED = "com.android.providers.tv.permission.ACCESS_WATCHED_PROGRAMS";
    static final String PERMISSION_LISTINGS = "android.permission.READ_TV_LISTINGS";

    /** Last GlassCW line, for tests. */
    static String lastLog = "";
    /** Per-candidate GlassCW lines from the last living scan (tests + logcat). */
    static String lastCandidates = "";

    static final class Item {
        final String title;
        final String episode;
        final String posterUri;
        final String thumbnailUri;
        final String intentUri;
        final String pkg;
        final long positionMs;
        final long durationMs;
        final boolean recentApp;
        final int watchNextType;
        final String source;

        Item(String title, String episode, String posterUri, String intentUri, String pkg,
             long positionMs, long durationMs, boolean recentApp) {
            this(title, episode, posterUri, null, intentUri, pkg, positionMs, durationMs, recentApp);
        }

        Item(String title, String episode, String posterUri, String thumbnailUri, String intentUri,
             String pkg, long positionMs, long durationMs, boolean recentApp) {
            this(title, episode, posterUri, thumbnailUri, intentUri, pkg, positionMs, durationMs,
                    recentApp, TYPE_UNKNOWN, recentApp ? SRC_RECENT : SRC_WATCH_NEXT);
        }

        Item(String title, String episode, String posterUri, String thumbnailUri, String intentUri,
             String pkg, long positionMs, long durationMs, boolean recentApp, int watchNextType,
             String source) {
            this.title = title == null ? "" : title;
            this.episode = episode == null ? "" : episode;
            this.posterUri = posterUri;
            this.thumbnailUri = thumbnailUri;
            this.intentUri = intentUri;
            this.pkg = pkg;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
            this.recentApp = recentApp;
            this.watchNextType = watchNextType;
            this.source = source == null || source.isEmpty()
                    ? (recentApp ? SRC_RECENT : SRC_WATCH_NEXT) : source;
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

    /**
     * Real Watch Next / play-next rows only: a title plus poster or thumbnail,
     * never a LastOpened / installed app-launch tile. Alfie/fan still use this.
     */
    static boolean isContinueMedia(Item item) {
        if (item == null || item.recentApp) return false;
        if (item.title == null || item.title.trim().isEmpty()) return false;
        return usable(item.posterUri) || usable(item.thumbnailUri);
    }

    /**
     * Living Continue Watching: {@code WatchNextPrograms} only, type CONTINUE or NEXT,
     * a known video app, and CONTINUE must have {@code 0 < position < duration}.
     * Preview programs, recents, NEW/WATCHLIST and non-video packages are out.
     */
    static boolean isLivingContinue(Item item) {
        return livingDropReason(item) == null;
    }

    /** {@code null} when the row should be kept. */
    static String livingDropReason(Item item) {
        if (item == null) return "null";
        if (item.recentApp || SRC_RECENT.equals(item.source)) return "recent";
        if (SRC_INSTALLED.equals(item.source)) return "installed";
        if (SRC_PREVIEW.equals(item.source)) return "preview";
        if (!SRC_WATCH_NEXT.equals(item.source)) return "not-watch-next";
        if (item.title == null || item.title.trim().isEmpty()) return "no-title";
        if (item.pkg == null || item.pkg.trim().isEmpty()) return "no-pkg";
        if (!isVideoApp(item.pkg)) return "not-video";
        if (item.watchNextType == TYPE_NEW) return "type-new";
        if (item.watchNextType == TYPE_WATCHLIST) return "type-watchlist";
        if (item.watchNextType == TYPE_UNKNOWN) return "type-unknown";
        if (item.watchNextType != TYPE_CONTINUE && item.watchNextType != TYPE_NEXT) {
            return "type-" + item.watchNextType;
        }
        if (item.watchNextType == TYPE_CONTINUE) {
            if (item.durationMs <= 0) return "continue-no-duration";
            if (item.positionMs <= 0) return "continue-no-position";
            if (item.positionMs >= item.durationMs) return "continue-complete";
        }
        return null;
    }

    static boolean isVideoApp(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        String p = pkg.toLowerCase(Locale.ROOT);
        if (p.contains("linkedin") || p.contains("roblox")) return false;
        if (p.contains("youtubemusic") || p.contains("youtube.tvmusic")
                || p.contains("youtube.music")) {
            return false;
        }
        if (p.equals("com.android.vending")) return false;
        for (String[] slot : GlassProfile.DOCK_SLOTS) {
            if (slot == null) continue;
            for (String known : slot) {
                if (known != null && p.equals(known.toLowerCase(Locale.ROOT))
                        && !known.contains("vending")) {
                    return true;
                }
            }
        }
        return p.contains("netflix")
                || p.contains("youtube.tv") || p.contains("youtube.tvunplugged")
                || p.contains("apps.youtube.kids")
                || p.contains("disneyplus") || p.contains("disney.disney")
                || p.contains("hotstar") || p.contains("starplus")
                || p.contains("hbomax") || p.contains("hbo.hbo") || p.contains("wbd.stream")
                || p.contains("wbd.beam") || p.contains("wbd.hbo") || p.contains("warnerbros.hbo")
                || p.contains("amazonvideo") || p.contains("avod")
                || p.contains("bilibili") || p.contains("danmaku")
                || p.contains("plex") || p.contains("jellyfin") || p.contains("emby")
                || p.contains("crunchyroll") || p.contains("paramount")
                || p.contains("twitch") || p.contains("viu.") || p.contains("vuclip.viu")
                || p.contains("mewatch") || p.contains("appletv") || p.contains("android.tvapp")
                || p.contains("tubi") || p.contains("stremio") || p.contains("vimeo")
                || p.contains("kodi") || p.contains("niconico") || p.contains("dailymotion")
                || p.contains("vlc") || p.contains("googletv") || p.contains("tiktok");
    }

    static String typeName(int type) {
        if (type == TYPE_CONTINUE) return "CONTINUE";
        if (type == TYPE_NEXT) return "NEXT";
        if (type == TYPE_NEW) return "NEW";
        if (type == TYPE_WATCHLIST) return "WATCHLIST";
        return "unknown";
    }

    static List<Item> mediaItems(List<Item> items) {
        List<Item> out = new ArrayList<>();
        if (items == null) return out;
        for (Item i : items) {
            if (isContinueMedia(i)) out.add(i);
        }
        return out;
    }

    static List<Item> livingItems(List<Item> items) {
        return livingItems(items, Integer.MAX_VALUE);
    }

    static List<Item> livingItems(List<Item> items, int max) {
        List<Item> out = new ArrayList<>();
        if (items == null) return out;
        int cap = max <= 0 ? Integer.MAX_VALUE : max;
        for (Item i : items) {
            String reason = livingDropReason(i);
            boolean keep = reason == null && out.size() < cap;
            if (reason == null && out.size() >= cap) reason = "over-max";
            logCandidate(i, keep, keep ? (i.watchNextType == TYPE_NEXT ? "next" : "continue")
                    : reason);
            if (keep) out.add(i);
        }
        return out;
    }

    static void logCandidate(Item item, boolean keep, String reason) {
        if (item == null) return;
        String line = "cand title=" + item.title
                + " pkg=" + (item.pkg == null ? "" : item.pkg)
                + " src=" + item.source
                + " type=" + typeName(item.watchNextType)
                + " pos=" + item.positionMs
                + " dur=" + item.durationMs
                + " keep=" + (keep ? 1 : 0)
                + " reason=" + reason;
        lastCandidates = lastCandidates.isEmpty() ? line : lastCandidates + "\n" + line;
        try {
            Log.i(TAG, line);
        } catch (RuntimeException ignored) {
        }
    }

    /**
     * Living: Watch Next CONTINUE/NEXT from a video app only. Never preview, recents
     * or installed. Empty when none qualify — the row hides.
     */
    static List<Item> loadMedia(Context ctx, int max) {
        lastCandidates = "";
        Query q = queryPrograms(ctx, Math.max(max, 40));
        List<Item> out = livingItems(q.items, max);
        logDroppedNeighbors(ctx, max);
        lastLog = "source=" + (out.isEmpty() ? "EMPTY" : "WATCH_NEXT")
                + " n=" + out.size() + " watchNext=" + q.status
                + " uri=" + TvContract.WatchNextPrograms.CONTENT_URI
                + " mediaOnly=1 livingStrict=1";
        try {
            Log.i(TAG, lastLog);
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    /** Preview programs and LastOpened: log only, never shown on living. */
    static void logDroppedNeighbors(Context ctx, int max) {
        for (Item i : queryPreview(ctx, max)) {
            logCandidate(i, false, "preview");
        }
        for (Item i : recentItems(ctx, max)) {
            logCandidate(i, false, "recent");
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
            c = queryWatchNext(ctx, true);
            if (c == null) c = queryWatchNext(ctx, false);
            if (c == null) {
                q.status = "null";
                return q;
            }
            int colPoster = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI);
            int colThumb = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI);
            int colIntent = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_INTENT_URI);
            int colPkg = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME);
            int colPos = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS);
            int colDur = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS);
            int colTitle = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_TITLE);
            int colEp = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE);
            int colType = c.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE);
            while (c.moveToNext() && q.items.size() < max) {
                String title = str(c, colTitle);
                if (title.isEmpty()) continue;
                int type = typeCol(c, colType);
                q.items.add(new Item(title, str(c, colEp), str(c, colPoster), str(c, colThumb),
                        str(c, colIntent), str(c, colPkg), lng(c, colPos), lng(c, colDur), false,
                        type, SRC_WATCH_NEXT));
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
            out.add(appItem(ctx, pkg, true, SRC_INSTALLED));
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
        return appItem(ctx, pkg, recentApp, recentApp ? SRC_RECENT : SRC_INSTALLED);
    }

    private static Item appItem(Context ctx, String pkg, boolean recentApp, String source) {
        String label = pkg;
        try {
            CharSequence name = ctx.getPackageManager().getApplicationLabel(
                    ctx.getPackageManager().getApplicationInfo(pkg, 0));
            if (name != null && name.length() > 0) label = name.toString();
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
        }
        return new Item(label, "", null, null, null, pkg, 0, 0, recentApp, TYPE_UNKNOWN, source);
    }

    /**
     * First intent to try: the Watch Next deep link, scoped to the owning package so an
     * {@code https://} URI does not open the app chooser (Disney+ vs browser).
     */
    static Intent openIntent(Context ctx, Item item) {
        if (item == null) return null;
        Intent deep = parseDeepLink(item.intentUri);
        if (deep != null) {
            scopeToOwner(ctx, deep, item.pkg);
            return deep;
        }
        return packageLaunchIntent(ctx, item.pkg);
    }

    /** Parse an {@code intent:} URI or a bare {@code https://} Watch Next link. */
    static Intent parseDeepLink(String uri) {
        if (uri == null || uri.isEmpty()) return null;
        try {
            Intent i = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                return i;
            }
        } catch (Exception ignored) {
        }
        try {
            if (uri.startsWith("http://") || uri.startsWith("https://")) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                return i;
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    /**
     * Pin a deep link to the Watch Next row's package. {@code https://} links have no
     * package, which is what surfaces the Android chooser.
     */
    static void scopeToOwner(Context ctx, Intent i, String pkg) {
        if (i == null || pkg == null || pkg.isEmpty()) return;
        String existing = i.getPackage();
        boolean installed = ctx != null
                && GlassProfile.installed(ctx.getPackageManager(), pkg);
        if (installed || existing == null || existing.isEmpty()) {
            i.setPackage(pkg);
        }
    }

    static Intent packageLaunchIntent(Context ctx, String pkg) {
        if (ctx == null || pkg == null || pkg.isEmpty()) return null;
        PackageManager pm = ctx.getPackageManager();
        Intent leanback = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (leanback != null) {
            leanback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return leanback;
        }
        Intent launch = pm.getLaunchIntentForPackage(pkg);
        if (launch != null) launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return launch;
    }

    /**
     * Scoped deep link, then the same URI unscoped, then the package's leanback/launch
     * intent. Swallows {@link ActivityNotFoundException} / {@link SecurityException}.
     */
    static boolean tryOpen(Context ctx, Item item) {
        if (ctx == null || item == null) return false;
        Intent deep = parseDeepLink(item.intentUri);
        if (deep != null) {
            Intent scoped = new Intent(deep);
            scopeToOwner(ctx, scoped, item.pkg);
            if (startQuiet(ctx, scoped)) return true;
            if (scoped.getPackage() != null) {
                Intent unscoped = new Intent(deep);
                unscoped.setPackage(null);
                if (startQuiet(ctx, unscoped)) return true;
            }
        }
        return startQuiet(ctx, packageLaunchIntent(ctx, item.pkg));
    }

    private static boolean startQuiet(Context ctx, Intent i) {
        if (ctx == null || i == null) return false;
        try {
            ctx.startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static Cursor queryWatchNext(Context ctx, boolean withThumb) {
        Cursor c = queryWatchNext(ctx, withThumb, true);
        if (c == null) c = queryWatchNext(ctx, withThumb, false);
        return c;
    }

    static Cursor queryWatchNext(Context ctx, boolean withThumb, boolean withType) {
        if (ctx == null) return null;
        try {
            ArrayList<String> cols = new ArrayList<>();
            cols.add(TvContract.WatchNextPrograms.COLUMN_TITLE);
            cols.add(TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE);
            cols.add(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI);
            if (withThumb) cols.add(TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI);
            cols.add(TvContract.WatchNextPrograms.COLUMN_INTENT_URI);
            cols.add(TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME);
            cols.add(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS);
            cols.add(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS);
            if (withType) cols.add(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE);
            return ctx.getContentResolver().query(
                    TvContract.WatchNextPrograms.CONTENT_URI,
                    cols.toArray(new String[0]),
                    null, null, null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Preview-channel programs: living never shows these; scanned only for GlassCW logs. */
    static List<Item> queryPreview(Context ctx, int max) {
        List<Item> out = new ArrayList<>();
        if (ctx == null || max <= 0) return out;
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(PREVIEW_URI,
                    new String[]{
                            TvContract.PreviewPrograms.COLUMN_TITLE,
                            TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI,
                            TvContract.PreviewPrograms.COLUMN_THUMBNAIL_URI,
                            TvContract.PreviewPrograms.COLUMN_INTENT_URI,
                            TvContract.PreviewPrograms.COLUMN_PACKAGE_NAME
                    },
                    null, null, null);
            if (c == null) return out;
            int colTitle = c.getColumnIndex(TvContract.PreviewPrograms.COLUMN_TITLE);
            int colPoster = c.getColumnIndex(TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI);
            int colThumb = c.getColumnIndex(TvContract.PreviewPrograms.COLUMN_THUMBNAIL_URI);
            int colIntent = c.getColumnIndex(TvContract.PreviewPrograms.COLUMN_INTENT_URI);
            int colPkg = c.getColumnIndex(TvContract.PreviewPrograms.COLUMN_PACKAGE_NAME);
            while (c.moveToNext() && out.size() < max) {
                String title = str(c, colTitle);
                if (title.isEmpty()) continue;
                out.add(new Item(title, "", str(c, colPoster), str(c, colThumb),
                        str(c, colIntent), str(c, colPkg), 0, 0, false,
                        TYPE_UNKNOWN, SRC_PREVIEW));
            }
        } catch (RuntimeException ignored) {
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (RuntimeException ignored) {
                }
            }
        }
        return out;
    }

    /** Prefer {@code poster_art_uri}, else {@code thumbnail_uri}. */
    static String pickArt(String poster, String thumbnail) {
        if (usable(poster)) return poster.trim();
        if (usable(thumbnail)) return thumbnail.trim();
        return null;
    }

    static List<String> artCandidates(Item item) {
        List<String> out = new ArrayList<>();
        if (item == null) return out;
        if (usable(item.posterUri) && !out.contains(item.posterUri.trim())) {
            out.add(item.posterUri.trim());
        }
        if (usable(item.thumbnailUri) && !out.contains(item.thumbnailUri.trim())) {
            out.add(item.thumbnailUri.trim());
        }
        return out;
    }

    static boolean usable(String s) {
        return s != null && !s.trim().isEmpty();
    }

    static Uri poster(Item item) {
        if (item == null) return null;
        String s = pickArt(item.posterUri, item.thumbnailUri);
        if (s == null) return null;
        try {
            return Uri.parse(s);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String str(Cursor c, int i) {
        try {
            if (i < 0 || c.isNull(i)) return "";
            String s = c.getString(i);
            return s == null ? "" : s;
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static long lng(Cursor c, int i) {
        try {
            if (i < 0 || c.isNull(i)) return 0L;
            return c.getLong(i);
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static int typeCol(Cursor c, int i) {
        try {
            if (i < 0 || c.isNull(i)) return TYPE_UNKNOWN;
            return (int) c.getLong(i);
        } catch (RuntimeException e) {
            return TYPE_UNKNOWN;
        }
    }
}
