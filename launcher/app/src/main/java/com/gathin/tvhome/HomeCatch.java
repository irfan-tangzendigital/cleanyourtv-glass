package com.gathin.tvhome;

/**
 * After a short HOME key, if a known stock home still comes to the front (the system handled HOME
 * before the helper, or won a race), send Glass forward once. JVM tests need no AccessibilityEvent.
 *
 * <p>Armed only by a HOME key this helper actually saw. A stock home window with no recent press
 * is left alone so Settings, setup and a long HOME to launcherx still work. Exceptions skip
 * (fail open).
 */
final class HomeCatch {

    static final String TAG = "GlassHome";
    static final long WINDOW_MS = 3_000L;

    static final int SKIP = 0, REDIRECT = 1;

    static final String SELF = "com.gathin.tvhome";
    static final String TVLAUNCHER = "com.google.android.tvlauncher";
    static final String LAUNCHERX = "com.google.android.apps.tv.launcherx";
    static final String MITV = "com.mitv.tvhome";
    static final String XIAOMI_MITV = "com.xiaomi.mitv.tvhome";

    private long armedUntil;
    private boolean redirectedThisPress;
    private long pendingStockAt;
    private String pendingStockPkg;
    private String pendingStockCls;
    private String lastSkip = "idle";
    /** Test seam: {@link #onWindow} throws once, then fails open. */
    boolean throwNext;

    void noteHomeKey(long now) {
        armedUntil = now + WINDOW_MS;
        redirectedThisPress = false;
        lastSkip = "armed";
    }

    void disarm() {
        armedUntil = 0;
        redirectedThisPress = false;
        pendingStockPkg = null;
        pendingStockCls = null;
        lastSkip = "disarmed";
    }

    boolean armed(long now) {
        return now <= armedUntil;
    }

    String lastSkip() {
        return lastSkip;
    }

    static boolean isSelf(String pkg) {
        return SELF.equals(pkg);
    }

    /**
     * Known stock homes Fan's TVs resolve HOME to. Setup, settings and factory packages are never
     * stock, even if a FallbackHome class name appears.
     */
    static boolean isStockHome(String pkg, String className) {
        if (pkg == null || pkg.isEmpty() || isSelf(pkg) || isProtected(pkg)) return false;
        if (TVLAUNCHER.equals(pkg) || LAUNCHERX.equals(pkg)
                || MITV.equals(pkg) || XIAOMI_MITV.equals(pkg)
                || pkg.startsWith("com.mitv.tvhome.")) {
            return true;
        }
        return className != null && className.contains("FallbackHome");
    }

    static boolean isProtected(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        return pkg.contains("setupwraith")
                || pkg.contains("setupwizard")
                || "com.android.tv.settings".equals(pkg)
                || "com.android.settings".equals(pkg)
                || pkg.contains("factory")
                || pkg.contains("packageinstaller");
    }

    /**
     * A TYPE_WINDOW_STATE_CHANGED package. Redirect at most once per armed press. Never throws.
     */
    int onWindow(long now, String pkg) {
        return onWindow(now, pkg, null);
    }

    int onWindow(long now, String pkg, String className) {
        return onWindow(now, pkg, className, false);
    }

    int onWindow(long now, String pkg, String className, boolean held) {
        try {
            if (throwNext) {
                throwNext = false;
                throw new RuntimeException("test");
            }
            if (!isStockHome(pkg, className)) {
                lastSkip = "not stock";
                return SKIP;
            }
            if (!armed(now)) {
                pendingStockAt = now;
                pendingStockPkg = pkg;
                pendingStockCls = className;
                lastSkip = "not armed";
                return SKIP;
            }
            if (held) {
                pendingStockAt = now;
                pendingStockPkg = pkg;
                pendingStockCls = className;
                lastSkip = "held";
                return SKIP;
            }
            if (redirectedThisPress) {
                lastSkip = "already redirected";
                return SKIP;
            }
            redirectedThisPress = true;
            lastSkip = "redirect";
            return REDIRECT;
        } catch (RuntimeException e) {
            lastSkip = "exception";
            return SKIP;
        }
    }

    /**
     * Short HOME up: if stock home already appeared (window event before the key up), redirect now.
     */
    int consumePending(long now) {
        try {
            if (throwNext) {
                throwNext = false;
                throw new RuntimeException("test");
            }
            if (pendingStockPkg == null) return SKIP;
            if (now - pendingStockAt > WINDOW_MS) {
                pendingStockPkg = null;
                pendingStockCls = null;
                return SKIP;
            }
            String pkg = pendingStockPkg;
            String cls = pendingStockCls;
            pendingStockPkg = null;
            pendingStockCls = null;
            return onWindow(now, pkg, cls, false);
        } catch (RuntimeException e) {
            lastSkip = "exception";
            return SKIP;
        }
    }
}
