package com.gathin.tvhome;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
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
                SearchLaunch.ASSIST + "|",
                SearchLaunch.SEARCH + "|" + SearchLaunch.KATNISS,
                SearchLaunch.GLOBAL_SEARCH + "|" + SearchLaunch.KATNISS,
                SearchLaunch.GLOBAL_SEARCH + "|",
                SearchLaunch.SEARCH_LONG_PRESS + "|",
                SearchLaunch.WEB_SEARCH + "|"), got);
    }

    @Test
    public void firstResolvableKatnissSearchWinsOverLaterGlobals() {
        List<SearchLaunch.Spec> candidates = SearchLaunch.specs();
        SearchLaunch.Spec found = SearchLaunch.first(candidates,
                spec -> SearchLaunch.KATNISS.equals(spec.pkg)
                        && SearchLaunch.SEARCH.equals(spec.action));
        assertEquals(SearchLaunch.SEARCH, found.action);
        assertEquals(SearchLaunch.KATNISS, found.pkg);
        assertSame(candidates.get(1), found);
    }

    @Test
    public void toastOnlyWhenEveryIntentFails() {
        List<SearchLaunch.Spec> candidates = SearchLaunch.specs();
        assertNull(SearchLaunch.first(candidates, spec -> false));
        assertFalse(SearchLaunch.start(candidates, spec -> false, spec -> {
            throw new AssertionError("must not start");
        }));
        final SearchLaunch.Spec[] started = {null};
        assertTrue(SearchLaunch.start(candidates,
                spec -> SearchLaunch.WEB_SEARCH.equals(spec.action),
                spec -> started[0] = spec));
        assertEquals(SearchLaunch.WEB_SEARCH, started[0].action);
        assertNull(started[0].pkg);
        assertSame(candidates.get(5), started[0]);
    }
}
