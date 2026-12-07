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
}
