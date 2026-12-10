package com.gathin.tvhome;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.util.Locale;

/**
 * White brand glyphs for the alfie dock and All apps. Path data from Simple Icons (CC0);
 * see {@code launcher/SIMPLE-ICONS-CC0.txt}. Mapped streaming apps with no Simple Icons
 * slug get a thin white wordmark. Unknown packages get a generic outline, never
 * a coloured (or tinted) launcher icon.
 */
final class AlfieIcons {

    /** Intrinsic tile glyph height; matches the Round 23 Netflix N (32dp). */
    static final int GLYPH_DP = 32;

    private AlfieIcons() {
    }

    static Drawable glyph(Context ctx, String pkg) {
        if (ctx == null) return null;
        String mark = wordmark(pkg);
        if (mark != null) return textMark(ctx, mark);
        int res = resFor(pkg);
        try {
            Drawable d = ctx.getDrawable(res);
            return d == null ? null : d.mutate();
        } catch (RuntimeException e) {
            return null;
        }
    }

    static int resFor(String pkg) {
        if (AlfieHome.APPS_KEY.equals(pkg)) return R.drawable.ic_alfie_apps;
        if (wordmark(pkg) != null) return 0;
        String slug = slugFor(pkg);
        int res = slug == null ? 0 : resForSlug(slug);
        return res == 0 ? R.drawable.ic_alfie_generic : res;
    }

    static boolean known(String pkg) {
        if (AlfieHome.APPS_KEY.equals(pkg)) return true;
        String slug = slugFor(pkg);
        return slug != null && resForSlug(slug) != 0;
    }

    /**
     * Plain white wordmark for mapped streaming apps Simple Icons does not ship
     * (Disney+, Prime Video, and the same treatment for Hulu / Peacock).
     */
    static String wordmark(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        String p = pkg.toLowerCase(Locale.US);
        if (p.contains("disney")) return "Disney+";
        if (p.contains("hulu")) return "hulu";
        if (p.contains("peacock")) return "Peacock";
        if (p.contains("primevideo") || p.contains("prime.video")
                || (p.contains("amazon") && (p.contains("video") || p.contains("avod")
                || p.contains("livingroom") || p.contains("aiv")))) {
            return "prime video";
        }
        return null;
    }

    static Drawable textMark(Context ctx, String text) {
        if (ctx == null || text == null || text.isEmpty()) return null;
        float dp = ctx.getResources().getDisplayMetrics().density;
        int h = Math.round(GLYPH_DP * dp);
        int w = Math.round(120 * dp);
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFFFFFFFF);
        paint.setTypeface(AlfieHome.font(ctx, R.font.alfie_thin));
        paint.setTextAlign(Paint.Align.CENTER);
        float size = 18f * dp;
        paint.setTextSize(size);
        float max = w - 4f * dp;
        while (paint.measureText(text) > max && size > 11f * dp) {
            size -= dp;
            paint.setTextSize(size);
        }
        Paint.FontMetrics fm = paint.getFontMetrics();
        float y = h / 2f - (fm.ascent + fm.descent) / 2f;
        c.drawText(text, w / 2f, y, paint);
        BitmapDrawable d = new BitmapDrawable(ctx.getResources(), bmp);
        d.setBounds(0, 0, w, h);
        d.setTargetDensity(ctx.getResources().getDisplayMetrics());
        return d;
    }

    static String label(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return "";
        if (AlfieHome.APPS_KEY.equals(pkg)) return "Apps";
        int slot = AlfieHome.slotIndex(pkg);
        if (slot >= 0 && slot < AlfieHome.SLOT_LABELS.length && AlfieHome.isSlotPkg(pkg, slot)) {
            return AlfieHome.SLOT_LABELS[slot];
        }
        if (ctx != null) {
            try {
                CharSequence name = ctx.getPackageManager().getApplicationLabel(
                        ctx.getPackageManager().getApplicationInfo(pkg, 0));
                if (name != null && name.length() > 0) return name.toString();
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            }
        }
        String named = namedLabel(pkg);
        if (named != null) return named;
        int dot = pkg.lastIndexOf('.');
        String tail = dot >= 0 && dot < pkg.length() - 1 ? pkg.substring(dot + 1) : pkg;
        if (tail.isEmpty() || genericTail(tail)) return pkg;
        return Character.toUpperCase(tail.charAt(0)) + tail.substring(1);
    }

    private static String namedLabel(String pkg) {
        String p = pkg.toLowerCase(Locale.US);
        if (p.contains("plex")) return "Plex";
        if (p.contains("spotify")) return "Spotify";
        if (p.contains("zeus")) return "Zeus";
        if (p.contains("firefox")) return "Firefox";
        return null;
    }

    private static boolean genericTail(String tail) {
        String t = tail.toLowerCase(Locale.US);
        return t.equals("android") || t.equals("tv") || t.equals("app") || t.equals("ott")
                || t.equals("client") || t.equals("mobile") || t.equals("release");
    }

    static String slugFor(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        String p = pkg.toLowerCase(Locale.US);
        String exact = exactSlug(p);
        if (exact != null) return exact;
        if (p.contains("netflix")) return "netflix";
        if (p.contains("youtubemusic") || p.contains("youtube.tvmusic") || p.contains("youtube.music")) {
            return "youtubemusic";
        }
        if (p.contains("youtubekids") || p.contains("youtube.kids") || p.contains("apps.youtube.kids")) {
            return "youtubekids";
        }
        if (p.contains("youtube.tvunplugged") || p.contains("youtubetv")) return "youtubetv";
        if (p.contains("youtube")) return "youtube";
        if (p.contains("wbd.stream") || p.contains("wbd.beam") || p.equals("com.wbd.stream")
                || p.equals("com.wbd.beam")) {
            return "max";
        }
        if (p.contains("hbomax") || p.contains("hbo.hbonow") || p.contains("hbo.hbo")) return "hbomax";
        if (p.contains("hbo")) return "hbo";
        if (p.contains("bilibili") || p.contains("danmaku")) return "bilibili";
        if (p.contains("spotify")) return "spotify";
        if (p.contains("vending") || p.contains("play.store")) return "googleplay";
        if (p.contains("plex")) return "plex";
        if (p.contains("twitch")) return "twitch";
        if (p.contains("videolan") || p.contains(".vlc")) return "vlcmediaplayer";
        if (p.contains("firefox")) return "firefoxbrowser";
        if (p.contains("chrome")) return "googlechrome";
        if (p.contains("apple") && p.contains("tv")) return "appletv";
        if (p.contains("paramount") || p.contains("cbs.ott")) return "paramountplus";
        if (p.contains("crunchyroll")) return "crunchyroll";
        if (p.contains("xbmc") || p.contains("kodi")) return "kodi";
        if (p.contains("jellyfin")) return "jellyfin";
        if (p.contains("emby")) return "emby";
        if (p.contains("stremio")) return "stremio";
        if (p.contains("discord")) return "discord";
        if (p.contains("telegram")) return "telegram";
        if (p.contains("whatsapp")) return "whatsapp";
        if (p.contains("instagram")) return "instagram";
        if (p.contains("tiktok") || p.contains("musically")) return "tiktok";
        if (p.contains("facebook") || p.contains("fb.tv")) return "facebook";
        if (p.contains("twitter") || p.endsWith(".x") || p.contains("com.twitter")) return "x";
        if (p.contains("reddit")) return "reddit";
        if (p.contains("steam")) return "steam";
        if (p.contains("playstation") || p.contains("sce.tv")) return "playstation";
        if (p.contains("epicgames") || p.contains("fortnite")) return "epicgames";
        if (p.contains("tubi")) return "tubi";
        if (p.contains("roku")) return "roku";
        if (p.contains("soundcloud")) return "soundcloud";
        if (p.contains("tidal")) return "tidal";
        if (p.contains("pandora")) return "pandora";
        if (p.contains("audible")) return "audible";
        if (p.contains("apple") && p.contains("music")) return "applemusic";
        if (p.contains("google.android.apps.photos") || p.contains("googlephotos")) return "googlephotos";
        if (p.contains("android.tv") || p.contains("googletv") || p.contains("google.tv")) return "googletv";
        if (p.contains("brave")) return "brave";
        if (p.contains("opera")) return "opera";
        if (p.contains("signal")) return "signal";
        if (p.contains("wechat") || p.contains("tencent.mm")) return "wechat";
        if (p.contains("line.android") || p.endsWith(".line")) return "line";
        if (p.contains("niconico") || p.contains("nicovideo")) return "niconico";
        if (p.contains("dailymotion")) return "dailymotion";
        if (p.contains("vimeo")) return "vimeo";
        if (p.contains("zoom")) return "zoom";
        if (p.contains("slack")) return "slack";
        if (p.contains("github")) return "github";
        if (p.contains("dropbox")) return "dropbox";
        if (p.contains("google.android.gm") || p.contains("gmail")) return "gmail";
        if (p.contains("wikipedia")) return "wikipedia";
        if (p.contains("kakao")) return "kakao";
        if (p.contains("ubisoft")) return "ubisoft";
        if (p.contains("ea.") || p.contains("electronicarts")) return "ea";
        if (p.contains("cnn")) return "cnn";
        return null;
    }

    private static String exactSlug(String p) {
        switch (p) {
            case "com.netflix.ninja":
            case "com.netflix.mediaclient":
                return "netflix";
            case "com.google.android.youtube.tv":
                return "youtube";
            case "com.google.android.youtube.tvunplugged":
                return "youtubetv";
            case "com.google.android.youtube.tvmusic":
                return "youtubemusic";
            case "com.google.android.apps.youtube.kids":
                return "youtubekids";
            case "com.wbd.stream":
            case "com.wbd.beam":
                return "max";
            case "com.hbo.hbomax":
            case "com.hbo.hbonow":
                return "hbomax";
            case "com.bilibili.bilithv":
            case "tv.danmaku.bili":
            case "com.bilibili.ott":
                return "bilibili";
            case "com.spotify.tv.android":
            case "com.spotify.music":
                return "spotify";
            case "com.android.vending":
                return "googleplay";
            default:
                return null;
        }
    }

    private static int resForSlug(String slug) {
        if (slug == null) return 0;
        switch (slug) {
            case "android": return R.drawable.ic_si_android;
            case "applemusic": return R.drawable.ic_si_applemusic;
            case "appletv": return R.drawable.ic_si_appletv;
            case "audible": return R.drawable.ic_si_audible;
            case "bilibili": return R.drawable.ic_si_bilibili;
            case "brave": return R.drawable.ic_si_brave;
            case "cnn": return R.drawable.ic_si_cnn;
            case "crunchyroll": return R.drawable.ic_si_crunchyroll;
            case "dailymotion": return R.drawable.ic_si_dailymotion;
            case "discord": return R.drawable.ic_si_discord;
            case "dropbox": return R.drawable.ic_si_dropbox;
            case "ea": return R.drawable.ic_si_ea;
            case "emby": return R.drawable.ic_si_emby;
            case "epicgames": return R.drawable.ic_si_epicgames;
            case "facebook": return R.drawable.ic_si_facebook;
            case "firefoxbrowser": return R.drawable.ic_si_firefoxbrowser;
            case "github": return R.drawable.ic_si_github;
            case "gmail": return R.drawable.ic_si_gmail;
            case "googlechrome": return R.drawable.ic_si_googlechrome;
            case "googlephotos": return R.drawable.ic_si_googlephotos;
            case "googleplay": return R.drawable.ic_si_googleplay;
            case "googletv": return R.drawable.ic_si_googletv;
            case "hbo": return R.drawable.ic_si_hbo;
            case "hbomax": return R.drawable.ic_si_hbomax;
            case "instagram": return R.drawable.ic_si_instagram;
            case "jellyfin": return R.drawable.ic_si_jellyfin;
            case "kakao": return R.drawable.ic_si_kakao;
            case "kodi": return R.drawable.ic_si_kodi;
            case "line": return R.drawable.ic_si_line;
            case "max": return R.drawable.ic_si_max;
            case "netflix": return R.drawable.ic_si_netflix;
            case "niconico": return R.drawable.ic_si_niconico;
            case "opera": return R.drawable.ic_si_opera;
            case "pandora": return R.drawable.ic_si_pandora;
            case "paramountplus": return R.drawable.ic_si_paramountplus;
            case "playstation": return R.drawable.ic_si_playstation;
            case "plex": return R.drawable.ic_si_plex;
            case "reddit": return R.drawable.ic_si_reddit;
            case "roku": return R.drawable.ic_si_roku;
            case "signal": return R.drawable.ic_si_signal;
            case "slack": return R.drawable.ic_si_slack;
            case "soundcloud": return R.drawable.ic_si_soundcloud;
            case "spotify": return R.drawable.ic_si_spotify;
            case "steam": return R.drawable.ic_si_steam;
            case "stremio": return R.drawable.ic_si_stremio;
            case "telegram": return R.drawable.ic_si_telegram;
            case "tidal": return R.drawable.ic_si_tidal;
            case "tiktok": return R.drawable.ic_si_tiktok;
            case "tubi": return R.drawable.ic_si_tubi;
            case "twitch": return R.drawable.ic_si_twitch;
            case "ubisoft": return R.drawable.ic_si_ubisoft;
            case "vimeo": return R.drawable.ic_si_vimeo;
            case "vlcmediaplayer": return R.drawable.ic_si_vlcmediaplayer;
            case "wechat": return R.drawable.ic_si_wechat;
            case "whatsapp": return R.drawable.ic_si_whatsapp;
            case "wikipedia": return R.drawable.ic_si_wikipedia;
            case "x": return R.drawable.ic_si_x;
            case "youtube": return R.drawable.ic_si_youtube;
            case "youtubekids": return R.drawable.ic_si_youtubekids;
            case "youtubemusic": return R.drawable.ic_si_youtubemusic;
            case "youtubetv": return R.drawable.ic_si_youtubetv;
            case "zoom": return R.drawable.ic_si_zoom;
            default: return 0;
        }
    }
}
