package com.gathin.tvhome;

import android.content.Intent;

import java.util.Arrays;
import java.util.List;

/**
 * Control Center Search on Google TV: try these actions in order, start the first that resolves, toast
 * only if every one fails. launcherx stays enabled; no extra permission.
 *
 * The fallback order is a pure-Java walk of {@link Spec}s. Building an {@link Intent} is a separate
 * step so unit tests never touch android.jar stubs.
 */
final class SearchLaunch {

    static final String KATNISS = "com.google.android.katniss";
    static final String ASSIST = "android.intent.action.ASSIST";
    static final String SEARCH = "android.intent.action.SEARCH";
    static final String GLOBAL_SEARCH = "android.search.action.GLOBAL_SEARCH";
    static final String SEARCH_LONG_PRESS = "android.intent.action.SEARCH_LONG_PRESS";
    static final String WEB_SEARCH = "android.intent.action.WEB_SEARCH";

    static final class Spec {
        final String action;
        final String pkg;

        Spec(String action, String pkg) {
            this.action = action;
            this.pkg = pkg;
        }
    }

    interface Resolver {
        boolean canStart(Spec spec);
    }

    interface Starter {
        void start(Spec spec) throws Exception;
    }

    private SearchLaunch() {
    }

    static List<Spec> specs() {
        return Arrays.asList(
                new Spec(ASSIST, null),
                new Spec(SEARCH, KATNISS),
                new Spec(GLOBAL_SEARCH, KATNISS),
                new Spec(GLOBAL_SEARCH, null),
                new Spec(SEARCH_LONG_PRESS, null),
                new Spec(WEB_SEARCH, null));
    }

    /** The first candidate {@code resolver} accepts, or null. */
    static Spec first(List<Spec> candidates, Resolver resolver) {
        if (candidates == null) return null;
        for (Spec spec : candidates) {
            try {
                if (resolver.canStart(spec)) return spec;
            } catch (RuntimeException ignored) {
            }
        }
        return null;
    }

    /** Starts the first resolvable candidate; false when every one failed or threw. */
    static boolean start(List<Spec> candidates, Resolver resolver, Starter starter) {
        if (candidates == null) return false;
        for (Spec spec : candidates) {
            try {
                if (!resolver.canStart(spec)) continue;
                starter.start(spec);
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    static boolean start(Resolver resolver, Starter starter) {
        return start(specs(), resolver, starter);
    }

    /** Intent for a spec; Assist has no DEFAULT category. Call only on a real device, not in JVM tests. */
    static Intent intent(Spec spec) {
        Intent i = new Intent(spec.action);
        if (spec.pkg != null) i.setPackage(spec.pkg);
        if (!ASSIST.equals(spec.action)) i.addCategory(Intent.CATEGORY_DEFAULT);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }
}
