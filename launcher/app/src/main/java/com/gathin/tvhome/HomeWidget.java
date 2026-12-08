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

    /** Now Playing is showing in the shared slot: hide this widget until playback stops. */
    default void setMediaPlaying(boolean playing) {
    }

    /** Something to show in the shared slot (not Now Playing). {@link Widgets} rotates among these. */
    default boolean hasContent() {
        return view() != null && view().getVisibility() == View.VISIBLE;
    }
}
