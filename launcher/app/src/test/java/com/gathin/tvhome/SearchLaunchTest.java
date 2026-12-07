package com.gathin.tvhome;

import android.app.SearchManager;
import android.content.Intent;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Control Center Search: Assist, then Katniss, then global / long-press / web search. Toast only if all fail. */
public class SearchLaunchTest {

    @Test
    public void fallbackOrderIsAssistThenKatnissThenGlobalThenLongPressThenWeb() {
        List<String> got = new ArrayList<>();
        for (SearchLaunch.Spec spec : SearchLaunch.specs()) {
            got.add(spec.action + "|" + (spec.pkg == null ? "" : spec.pkg));
        }
        assertEquals(Arrays.asList(
                Intent.ACTION_ASSIST + "|",
                Intent.ACTION_SEARCH + "|" + SearchLaunch.KATNISS,
                SearchManager.INTENT_ACTION_GLOBAL_SEARCH + "|" + SearchLaunch.KATNISS,
                SearchManager.INTENT_ACTION_GLOBAL_SEARCH + "|",
                Intent.ACTION_SEARCH_LONG_PRESS + "|",
                Intent.ACTION_WEB_SEARCH + "|"), got);
    }

    @Test
    public void firstResolvableKatnissSearchWinsOverLaterGlobals() {
        Intent found = SearchLaunch.first(i -> SearchLaunch.KATNISS.equals(i.getPackage())
                && Intent.ACTION_SEARCH.equals(i.getAction()));
        assertEquals(Intent.ACTION_SEARCH, found.getAction());
        assertEquals(SearchLaunch.KATNISS, found.getPackage());
    }

    @Test
    public void toastOnlyWhenEveryIntentFails() {
        assertNull(SearchLaunch.first(i -> false));
        assertFalse(SearchLaunch.start(i -> false, i -> {
            throw new AssertionError("must not start");
        }));
        final Intent[] started = {null};
        assertTrue(SearchLaunch.start(i -> Intent.ACTION_WEB_SEARCH.equals(i.getAction()), i -> started[0] = i));
        assertEquals(Intent.ACTION_WEB_SEARCH, started[0].getAction());
    }
}
