package com.gathin.tvhome;

import android.view.View;

/**
 * A small home-row widget: an id, a view, and a refresh interval. More types add another
 * {@link HomeWidget} and go in {@link Widgets}; they never touch the tile grid.
 */
interface HomeWidget {
    String id();
    View view();
    long refreshMs();
    /** Home became visible or hidden: fetch only while it is on screen. */
    void setHomeVisible(boolean visible);

    /** Kept for older callers; the strip now keeps weather and prayer as pages while media plays. */
    default void setMediaPlaying(boolean playing) {
    }

    /** Something to show as a strip page. {@link Widgets} slides among these plus Now Playing. */
    default boolean hasContent() {
        return view() != null && view().getVisibility() == View.VISIBLE;
    }
}
