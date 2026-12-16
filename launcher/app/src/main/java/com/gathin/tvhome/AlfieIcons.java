package com.gathin.tvhome;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * White brand glyphs for the alfie dock and All apps. Path data from Simple Icons (CC0);
 * see {@code launcher/SIMPLE-ICONS-CC0.txt}. Disney+, Prime Video, Viu and meWATCH use
 * homemade flat white vectors (Simple Icons does not ship them). HBO Max stacks Simple
 * Icons HBO over homemade "max" lettering, never the plated Max mark. Remaining unmapped
 * apps get a thin white wordmark, a category symbol or a first-letter mark — never a
 * coloured launcher icon or the old document glyph.
 */
final class AlfieIcons {

    /** Intrinsic tile glyph height; matches the Round 23 Netflix N (32dp). */
    static final int GLYPH_DP = 32;
    static final String PLAY_STORE = "Play Store";

    private AlfieIcons() {
    }

    static Drawable glyph(Context ctx, String pkg) {
        if (ctx == null) return null;
        String name = label(ctx, pkg);
        int res = resFor(pkg, name);
        if (res == 0 || res == R.drawable.ic_alfie_generic) {
            int cat = categoryRes(pkg, name);
            if (cat != 0) res = cat;
        }
        if (res != 0 && res != R.drawable.ic_alfie_generic) {
            try {
                Drawable d = ctx.getDrawable(res);
                return d == null ? null : d.mutate();
            } catch (RuntimeException e) {
                return letterMark(ctx, name);
            }
        }
        String mark = wordmark(pkg);
        if (mark != null) return textMark(ctx, mark);
        Drawable sil = AlfieSilhouette.cached(pkg);
        if (sil != null) return sil;
        if (AlfieSilhouette.inline && !AlfieSilhouette.missed(pkg)) {
            sil = AlfieSilhouette.generate(ctx, pkg);
            if (sil != null) {
                AlfieSilhouette.put(pkg, sil);
                return sil;
            }
        }
        Drawable letter = letterMark(ctx, name);
        if (letter != null) return letter;
        try {
            Drawable d = ctx.getDrawable(R.drawable.ic_alfie_generic);
            return d == null ? null : d.mutate();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Mapped vector immediately; otherwise letter now and a silhouette when the
     * background job finishes (or inline in tests).
     */
    static void bindGlyph(ImageView icon, Context ctx, String pkg) {
        if (icon == null) return;
        String name = label(ctx, pkg);
        int res = resFor(pkg, name);
        boolean mapped = res != 0 && res != R.drawable.ic_alfie_generic;
        if (!mapped && wordmark(pkg) != null) mapped = true;
        Drawable d = glyph(ctx, pkg);
        if (mapped) {
            icon.setTag(pkg);
            icon.setImageDrawable(d);
            return;
        }
        AlfieSilhouette.bind(icon, ctx, pkg, d);
    }

    static int resFor(String pkg) {
        return resFor(pkg, null);
    }

    static int resFor(String pkg, String name) {
        if (AlfieHome.APPS_KEY.equals(pkg)) return R.drawable.ic_alfie_apps;
        String slug = slugFor(pkg);
        int res = slug == null ? 0 : resForSlug(slug);
        if (res != 0) return res;
        int brand = brandRes(pkg, name);
        if (brand != 0) return brand;
        int cat = categoryRes(pkg, name);
        return cat != 0 ? cat : R.drawable.ic_alfie_generic;
    }

    static boolean known(String pkg) {
        if (AlfieHome.APPS_KEY.equals(pkg)) return true;
        String slug = slugFor(pkg);
        if (slug != null && resForSlug(slug) != 0) return true;
        return brandRes(pkg, null) != 0;
    }

    /** Dock tiles always keep the centred caption under the glyph. */
    static boolean hideDockLabel(String pkg) {
        return false;
    }

    /**
     * Plain white wordmark for brands with no bundled vector (Hulu, Peacock,
     * CryptoTV, E-POP). Disney+, Prime Video, HBO Max, Viu and meWATCH are vectors.
     */
    static String wordmark(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        String p = pkg.toLowerCase(Locale.US);
        if (p.contains("hulu")) return "hulu";
        if (p.contains("peacock")) return "Peacock";
        if (p.contains("cryptotv") || p.contains("crypto.tv")) return "CryptoTV";
        if (p.contains("epop") || p.contains("e-pop") || p.contains("e.pop")) return "E-POP";
        return null;
    }

    /** Package or launcher-label match for homemade / HBO MAX lettering glyphs. */
    static int brandRes(String pkg, String name) {
        String hay = ((pkg == null ? "" : pkg) + " " + (name == null ? "" : name))
                .toLowerCase(Locale.US);
        if (isDisney(hay)) return R.drawable.ic_alfie_disneyplus;
        if (isPrime(hay)) return R.drawable.ic_alfie_primevideo;
        if (isHboMax(hay)) return R.drawable.ic_alfie_hbomax;
        if (isViu(hay)) return R.drawable.ic_alfie_viu;
        if (isMeWatch(hay)) return R.drawable.ic_alfie_mewatch;
        return 0;
    }

    private static boolean isDisney(String hay) {
        return hay.contains("disneyplus") || hay.contains("disney+")
                || hay.contains("disney plus") || hay.contains("hotstar")
                || hay.contains("starplus") || hay.contains("star+")
                || (hay.contains("disney") && (hay.contains("plus") || hay.contains("dplus")));
    }

    private static boolean isPrime(String hay) {
        return hay.contains("primevideo") || hay.contains("prime video")
                || hay.contains("prime.video") || hay.contains("amazonvideo")
                || hay.contains("avod")
                || (hay.contains("amazon") && (hay.contains("video") || hay.contains("livingroom")
                || hay.contains("aiv") || hay.contains("prime")));
    }

    private static boolean isHboMax(String hay) {
        return hay.contains("hbomax") || hay.contains("hbo max") || hay.contains("wbd.stream")
                || hay.contains("wbd.beam") || hay.contains("hbo.hbonow") || hay.contains("hbo.go")
                || hay.contains("warnerbros.hbo") || hay.contains("wbd.hbo")
                || (hay.contains("hbo") && (hay.contains("max") || hay.contains("now")
                || hay.contains("stream") || hay.contains("go")));
    }

    private static boolean isViu(String hay) {
        return hay.contains("viu") || hay.contains("vuclip");
    }

    private static boolean isMeWatch(String hay) {
        return hay.contains("mewatch") || hay.contains("me.watch") || hay.contains("me watch")
                || (hay.contains("mediacorp") && hay.contains("watch"));
    }

    static int categoryRes(String pkg, String label) {
        String hay = ((pkg == null ? "" : pkg) + " " + (label == null ? "" : label))
                .toLowerCase(Locale.US);
        if (hay.contains("yokee") || hay.contains("karafun") || hay.contains("karaoke")
                || hay.contains("singbox") || hay.contains("smule")) {
            return R.drawable.ic_alfie_cat_mic;
        }
        if (hay.contains("bluetooth")) return R.drawable.ic_alfie_cat_bluetooth;
        if (hay.contains("leankey") || hay.contains("inputmethod") || hay.contains(".ime")
                || hay.contains("latinime") || hay.contains("keyboard")) {
            return R.drawable.ic_alfie_cat_keyboard;
        }
        if (hay.contains("airscreen") || hay.contains("castplay") || hay.contains("miracast")
                || hay.contains("screencast") || hay.contains("chromecast")
                || hay.contains("cast") && (hay.contains("screen") || hay.contains("mirror")
                || hay.contains("tv"))) {
            return R.drawable.ic_alfie_cat_cast;
        }
        if (hay.contains("livetv") || hay.contains("live tv") || hay.contains("live.tv")
                || hay.contains("tuner") || hay.contains("dvb")
                || hay.contains("tvinput")) {
            return R.drawable.ic_alfie_cat_livetv;
        }
        if (hay.contains("browser") || hay.contains("firefox") || hay.contains("chrome")
                || hay.contains("opera") || hay.contains("brave") || hay.contains("webview")
                || hay.contains("internet")) {
            return R.drawable.ic_alfie_cat_browser;
        }
        if (hay.contains("deskclock") || hay.contains("clock") && !hay.contains("block")) {
            return R.drawable.ic_alfie_cat_clock;
        }
        if (hay.contains("multimedia") || hay.contains("mediaplayer") || hay.contains("player")
                || hay.contains("gallery") || hay.contains("music") || hay.contains("video")) {
            return R.drawable.ic_alfie_cat_media;
        }
        if (isLightsApp(hay)) return R.drawable.ic_alfie_bulb;
        return 0;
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

    static Drawable letterMark(Context ctx, String name) {
        if (ctx == null) return null;
        char ch = firstLetter(name);
        if (ch == 0) return null;
        return textMark(ctx, String.valueOf(ch));
    }

    private static char firstLetter(String name) {
        if (name == null) return 0;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetterOrDigit(c)) return Character.toUpperCase(c);
        }
        return 0;
    }

    static String label(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return "";
        if (AlfieHome.APPS_KEY.equals(pkg)) return "Apps";
        if (isPlayStore(pkg)) return PLAY_STORE;
        int slot = AlfieHome.slotIndex(pkg);
        if (slot >= 0 && slot < AlfieHome.SLOT_LABELS.length && AlfieHome.isSlotPkg(pkg, slot)
                && slot != GlassProfile.DOCK_SLOTS.length - 1) {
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

    static boolean isPlayStore(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(Locale.US);
        return p.equals("com.android.vending") || p.contains("play.store")
                || (p.contains("vending") && p.contains("android"));
    }

    /** System helpers and IMEs stay out of All apps. */
    static boolean hideFromAllApps(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        if (AlfieHome.APPS_KEY.equals(pkg) || isPlayStore(pkg)) return false;
        String p = pkg.toLowerCase(Locale.US);
        String name = label(ctx, pkg).toLowerCase(Locale.US);
        if (p.contains("inputmethod") || p.contains("latinime") || p.contains("leankey")
                || p.contains("leanback.ime") || p.contains(".ime")
                || p.contains("softkeyboard")) {
            return true;
        }
        if (name.contains("keyboard") && (p.contains("ime") || p.contains("leankey")
                || p.contains("input") || name.contains("ime"))) {
            return true;
        }
        if (p.contains("observer") || name.contains("observer")) return true;
        if (p.contains("disclaimer") || name.contains("disclaimer")) return true;
        if (name.contains("customization") && (p.contains("custom") || name.contains("disclaimer")
                || p.contains("overlay"))) {
            return true;
        }
        if (p.contains("setupwraith") || p.contains("setupwizard") || p.contains("partnersetup")
                || p.contains("factorymenu") || p.contains("hkcfac")) {
            return true;
        }
        return false;
    }

    static List<String> visibleApps(Context ctx, List<String> apps) {
        List<String> out = new ArrayList<>();
        if (apps == null) return out;
        for (String pkg : apps) {
            if (!hideFromAllApps(ctx, pkg)) out.add(pkg);
        }
        return out;
    }

    private static String namedLabel(String pkg) {
        String p = pkg.toLowerCase(Locale.US);
        if (p.contains("plex")) return "Plex";
        if (p.contains("crunchyroll")) return "Crunchyroll";
        if (p.contains("spotify")) return "Spotify";
        if (p.contains("twitch")) return "Twitch";
        if (isDisney(p)) return "Disney+";
        if (isPrime(p)) return "Prime Video";
        if (isHboMax(p)) return "HBO Max";
        if (isViu(p)) return "Viu";
        if (p.contains("zeus")) return "Zeus";
        if (p.contains("firefox")) return "Firefox";
        if (p.contains("bilibili") || p.contains("danmaku") || p.contains("bstar")) return "bilibili";
        if (p.contains("yokee")) return "Yokee";
        if (p.contains("karafun")) return "KaraFun";
        if (p.contains("mewatch")) return "meWATCH";
        if (p.contains("castplay")) return "CastPlayTV";
        if (p.contains("airscreen")) return "AirScreen";
        if (p.contains("livetv") || p.contains("live.tv")) return "LiveTV";
        if (p.contains("cryptotv") || p.contains("crypto.tv")) return "CryptoTV";
        if (p.contains("epop") || p.contains("e-pop") || p.contains("e.pop")) return "E-POP";
        if (p.contains("deskclock")) return "Clock";
        if (p.contains("bluetooth")) return "Bluetooth Audio";
        if (p.contains("multimedia") && p.contains("player")) return "Multimedia Player";
        if (isHuePkg(p)) return "Hue";
        if (p.contains("linkedin")) return "LinkedIn";
        if (p.contains("roblox")) return "Roblox";
        if (isLightsApp(p)) return "Lights";
        return null;
    }

    private static boolean genericTail(String tail) {
        String t = tail.toLowerCase(Locale.US);
        return t.equals("android") || t.equals("tv") || t.equals("app") || t.equals("ott")
                || t.equals("client") || t.equals("mobile") || t.equals("release")
                || t.equals("intl") || t.equals("in");
    }

    static String slugFor(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        String p = pkg.toLowerCase(Locale.US);
        String exact = exactSlug(p);
        if (exact != null) return exact;
        if (p.contains("netflix")) return "netflix";
        if (p.contains("disneyplus") || p.contains("disney.disney") || p.contains("hotstar")
                || p.contains("starplus") || (p.contains("disney") && p.contains("plus"))) {
            return "disneyplus";
        }
        if (p.contains("primevideo") || p.contains("prime.video") || p.contains("amazonvideo")
                || p.contains("avod")
                || (p.contains("amazon") && (p.contains("video") || p.contains("livingroom")
                || p.contains("aiv")))) {
            return "primevideo";
        }
        if (p.contains("hbomax") || p.contains("wbd.stream") || p.contains("wbd.beam")
                || p.contains("hbo.hbonow") || p.contains("hbo.hbomax") || p.contains("hbo.go")
                || p.contains("warnerbros.hbo") || p.contains("wbd.hbo")
                || (p.contains("hbo") && (p.contains("max") || p.contains("now")))) {
            return "hbomax";
        }
        if (p.contains("viu") || p.contains("vuclip")) return "viu";
        if (p.contains("mewatch") || p.contains("me.watch")
                || (p.contains("mediacorp") && p.contains("watch"))) {
            return "mewatch";
        }
        if (p.contains("youtubemusic") || p.contains("youtube.tvmusic") || p.contains("youtube.music")) {
            return "youtubemusic";
        }
        if (p.contains("youtubekids") || p.contains("youtube.kids") || p.contains("apps.youtube.kids")) {
            return "youtubekids";
        }
        if (p.contains("youtube.tvunplugged") || p.contains("youtubetv")) return "youtubetv";
        if (p.contains("youtube")) return "youtube";
        if (p.contains("bilibili") || p.contains("danmaku") || p.contains("bstar")) return "bilibili";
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
        if (isHuePkg(p)) return "philipshue";
        if (p.contains("linkedin")) return "linkedin";
        if (p.contains("roblox")) return "roblox";
        return null;
    }

    static boolean isHuePkg(String p) {
        if (p == null || p.isEmpty()) return false;
        String s = p.toLowerCase(Locale.US);
        return s.contains("huesync") || s.contains("hue.sync") || s.contains("philips.hue")
                || s.contains("signify.hue") || s.contains("lighting.hue")
                || s.contains("lighting.huesync") || s.contains("meethue")
                || s.contains("com.lighting.hue");
    }

    static boolean isLightsApp(String hay) {
        if (hay == null || hay.isEmpty()) return false;
        String s = hay.toLowerCase(Locale.US);
        if (isHuePkg(s)) return false;
        if (s.contains("flashlight") || s.contains("highlight") || s.contains("flight")) return false;
        return s.contains("smartlife") || s.contains("yeelight") || s.contains("lifx")
                || s.contains("wled") || s.contains("tuya")
                || s.contains("tplink.iot") || s.contains("kasa")
                || (s.contains("light") && (s.contains("bulb") || s.contains("lamp")
                || s.contains("iot") || s.contains("smart") || s.contains("hue")));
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
            case "com.bilibili.bilithv":
            case "tv.danmaku.bili":
            case "com.bilibili.ott":
            case "com.bilibili.app.in":
            case "com.bstar.intl":
            case "com.bilibili.tv":
            case "com.bilibili.app.tv":
            case "tv.danmaku.bilibilihd":
                return "bilibili";
            case "com.spotify.tv.android":
            case "com.spotify.music":
                return "spotify";
            case "com.disney.disneyplus":
            case "in.startv.hotstar":
            case "in.startv.hotstar.dplus":
            case "in.startv.hotstar.tv":
            case "com.disney.starplus":
            case "com.disneyplus.mea":
            case "com.disneyplus.ph":
                return "disneyplus";
            case "com.amazon.amazonvideo.livingroom":
            case "com.amazon.avod.thirdpartyclient":
                return "primevideo";
            case "com.wbd.stream":
            case "com.wbd.beam":
            case "com.hbo.hbonow":
            case "com.hbo.hbomax":
            case "com.hbo.go":
            case "com.warnerbros.hbomax":
            case "com.wbd.hbomax":
                return "hbomax";
            case "com.viu.tv":
            case "com.vuclip.viu":
            case "com.viu.phone":
                return "viu";
            case "com.mewatch.tv":
            case "sg.mediacorp.android.mewatch":
            case "com.mediacorp.mewatch":
                return "mewatch";
            case "com.twitch.android.tv":
            case "tv.twitch.android.app":
                return "twitch";
            case "com.plexapp.android":
            case "com.plexapp.mediaserver.smb":
                return "plex";
            case "com.android.vending":
                return "googleplay";
            case "com.lighting.huesync":
            case "com.philips.hue.hue":
            case "com.philips.lighting.hue2":
            case "com.signify.hue.hueentertainment":
            case "com.philips.hue.sync":
                return "philipshue";
            case "com.linkedin.android":
            case "com.linkedin.android.tv":
                return "linkedin";
            case "com.roblox.client":
            case "com.roblox.client.tv":
                return "roblox";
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
            case "disneyplus": return R.drawable.ic_alfie_disneyplus;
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
            case "hbo": return R.drawable.ic_alfie_hbomax;
            case "hbomax": return R.drawable.ic_alfie_hbomax;
            case "instagram": return R.drawable.ic_si_instagram;
            case "jellyfin": return R.drawable.ic_si_jellyfin;
            case "kakao": return R.drawable.ic_si_kakao;
            case "kodi": return R.drawable.ic_si_kodi;
            case "line": return R.drawable.ic_si_line;
            case "max": return R.drawable.ic_alfie_hbomax;
            case "mewatch": return R.drawable.ic_alfie_mewatch;
            case "netflix": return R.drawable.ic_si_netflix;
            case "niconico": return R.drawable.ic_si_niconico;
            case "opera": return R.drawable.ic_si_opera;
            case "pandora": return R.drawable.ic_si_pandora;
            case "paramountplus": return R.drawable.ic_si_paramountplus;
            case "philipshue": return R.drawable.ic_si_philipshue;
            case "playstation": return R.drawable.ic_si_playstation;
            case "plex": return R.drawable.ic_si_plex;
            case "linkedin": return R.drawable.ic_si_linkedin;
            case "primevideo": return R.drawable.ic_alfie_primevideo;
            case "reddit": return R.drawable.ic_si_reddit;
            case "roblox": return R.drawable.ic_si_roblox;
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
            case "viu": return R.drawable.ic_alfie_viu;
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
