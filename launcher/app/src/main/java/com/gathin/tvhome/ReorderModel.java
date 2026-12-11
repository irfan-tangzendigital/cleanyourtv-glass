package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One-tile reorder: pick up, nudge one slot with the d-pad, drop to keep, cancel to restore.
 * Persist/restore is {@link Order} plus {@link #restore}: uninstalled keys drop out, new installs append.
 */
final class ReorderModel {

    static final int LEFT = 1, RIGHT = 2, UP = 3, DOWN = 4;

    private final int columns;
    private final boolean rtl;
    private final boolean singleRow;
    private List<String> keys;
    private List<String> pickup;
    private String carried;

    ReorderModel(List<String> keys, int columns) {
        this(keys, columns, false, false);
    }

    ReorderModel(List<String> keys, int columns, boolean rtl, boolean singleRow) {
        this.keys = new ArrayList<>(keys == null ? Collections.emptyList() : keys);
        this.columns = Math.max(1, columns);
        this.rtl = rtl;
        this.singleRow = singleRow;
    }

    List<String> keys() {
        return Collections.unmodifiableList(keys);
    }

    String carried() {
        return carried;
    }

    boolean carrying() {
        return carried != null;
    }

    boolean pickUp(int index) {
        if (index < 0 || index >= keys.size()) return false;
        carried = keys.get(index);
        pickup = new ArrayList<>(keys);
        return true;
    }

    /** New index after one d-pad step; the list shifts. Same index when it cannot move. */
    int nudge(int dir) {
        int from = carried == null ? -1 : keys.indexOf(carried);
        int to = destination(from, keys.size(), columns, dir, rtl, singleRow);
        if (from < 0 || to == from) return from;
        keys.add(to, keys.remove(from));
        return to;
    }

    void drop() {
        carried = null;
        pickup = null;
    }

    /** Restores the order from pick-up. False when nothing was carried. */
    boolean cancel() {
        if (pickup == null) return false;
        keys = new ArrayList<>(pickup);
        carried = null;
        pickup = null;
        return true;
    }

    /**
     * One step: Left/Right stay on the row (and wrap as a list across the row edge), Up/Down move a
     * whole row. Down into a short last row lands on its last tile.
     */
    static int destination(int from, int n, int columns, int dir, boolean rtl, boolean singleRow) {
        if (from < 0 || from >= n || columns < 1) return from;
        if (singleRow && (dir == UP || dir == DOWN)) return from;
        int to;
        if (dir == LEFT) to = rtl ? from + 1 : from - 1;
        else if (dir == RIGHT) to = rtl ? from - 1 : from + 1;
        else if (dir == UP) to = from - columns;
        else if (dir == DOWN) {
            if (from + columns < n) to = from + columns;
            else to = from / columns < (n - 1) / columns ? n - 1 : from;
        } else {
            return from;
        }
        if (to < 0 || to >= n) return from;
        return to;
    }

    /** Saved keys that are still installed, then new installs in their given order. */
    static List<String> restore(List<String> saved, List<String> installed) {
        List<String> out = new ArrayList<>();
        if (saved != null) {
            for (String k : saved) if (installed.contains(k) && !out.contains(k)) out.add(k);
        }
        if (installed != null) {
            for (String k : installed) if (!out.contains(k)) out.add(k);
        }
        return out;
    }
}
