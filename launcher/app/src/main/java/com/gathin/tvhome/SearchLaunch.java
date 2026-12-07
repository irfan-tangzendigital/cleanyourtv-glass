package com.gathin.tvhome;

import android.app.SearchManager;
import android.content.Intent;

import java.util.Arrays;
import java.util.List;

/**
 * Control Center Search on Google TV: try these intents in order, start the first that resolves, toast only
 * if every one fails. launcherx stays enabled; no extra permission.
 */
final class SearchLaunch {

    static final String KATNISS = "com.google.android.katniss";

    static final class Spec {
        final String action;
        final String pkg;

        Spec(String action, String pkg) {
            this.action = action;
            this.pkg = pkg;
        }

        Intent intent() {
            Intent i = new Intent(action);
            if (pkg != null) i.setPackage(pkg);
            if (!Intent.ACTION_ASSIST.equals(action)) i.addCategory(Intent.CATEGORY_DEFAULT);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return i;
        }
    }

    interface Resolver {
        boolean canStart(Intent intent);
    }

    interface Starter {
        void start(Intent intent) throws Exception;
    }

    private SearchLaunch() {
    }

    static List<Spec> specs() {
        return Arrays.asList(
                new Spec(Intent.ACTION_ASSIST, null),
                new Spec(Intent.ACTION_SEARCH, KATNISS),
                new Spec(SearchManager.INTENT_ACTION_GLOBAL_SEARCH, KATNISS),
                new Spec(SearchManager.INTENT_ACTION_GLOBAL_SEARCH, null),
                new Spec(Intent.ACTION_SEARCH_LONG_PRESS, null),
                new Spec(Intent.ACTION_WEB_SEARCH, null));
    }

    /** The first spec {@code resolver} accepts, or null. */
    static Intent first(Resolver resolver) {
        for (Spec spec : specs()) {
            Intent i = spec.intent();
            try {
                if (resolver.canStart(i)) return i;
            } catch (RuntimeException ignored) {
            }
        }
        return null;
    }

    /** Starts the first resolvable intent; false when every one failed or threw. */
    static boolean start(Resolver resolver, Starter starter) {
        for (Spec spec : specs()) {
            Intent i = spec.intent();
            try {
                if (!resolver.canStart(i)) continue;
                starter.start(i);
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }
}
