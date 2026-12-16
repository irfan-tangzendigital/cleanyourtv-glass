package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Alfie All apps: every launchable package with a white glyph. Back returns Home. */
public class AlfieAppsActivity extends Activity {

    static final int COLS = 6;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alfie_apps);
        FanHome.resetLaunchPulse(findViewById(R.id.alfieAppsRoot));
        bind(this, WatchNext.launchablePackages(this), AlfieHome.pinnedPackages(this));
    }

    static void bind(Activity a, List<String> apps, List<String> pins) {
        if (a == null) return;
        ViewGroup grid = a.findViewById(R.id.alfieAppsGrid);
        if (grid == null) return;
        List<String> list = AlfieIcons.visibleApps(a, apps == null ? new ArrayList<>() : apps);
        grid.setTag(list);
        paint(grid, a, list, pins == null ? new ArrayList<>() : pins);
    }

    static void paint(ViewGroup grid, Context ctx, List<String> apps, List<String> pins) {
        grid.removeAllViews();
        grid.setTag(apps);
        LayoutInflater inf = LayoutInflater.from(ctx);
        float dp = ctx.getResources().getDisplayMetrics().density;
        int screen = ctx.getResources().getDisplayMetrics().widthPixels;
        int pad = Math.round(AlfieHome.PAD_DP * dp);
        int gap = Math.round(10 * dp);
        int tw = Math.max(Math.round(120 * dp),
                (int) ((screen - pad * 2 - gap * (COLS - 1)) / (float) COLS));
        LinearLayout row = null;
        View first = null;
        for (int i = 0; i < apps.size(); i++) {
            if (i % COLS == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                grid.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            String pkg = apps.get(i);
            View tile = inf.inflate(R.layout.item_alfie_dock, row, false);
            ViewGroup.LayoutParams tlp = tile.getLayoutParams();
            if (tlp == null) {
                tlp = new LinearLayout.LayoutParams(tw, ViewGroup.LayoutParams.WRAP_CONTENT);
            } else {
                tlp.width = tw;
            }
            if (tlp instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) tlp).setMarginEnd(gap);
                ((ViewGroup.MarginLayoutParams) tlp).bottomMargin = gap;
            }
            tile.setLayoutParams(tlp);
            tile.setTag(pkg);
            TextView label = tile.findViewById(R.id.alfieDockLabel);
            if (label != null) {
                label.setText(AlfieIcons.label(ctx, pkg));
                label.setVisibility(View.VISIBLE);
            }
            ImageView icon = tile.findViewById(R.id.alfieDockIcon);
            if (icon != null) {
                icon.setImageDrawable(AlfieIcons.glyph(ctx, pkg));
                icon.setBackground(null);
            }
            boolean pinned = pins.contains(pkg);
            View check = tile.findViewById(R.id.alfieDockPin);
            if (check != null) check.setVisibility(pinned ? View.VISIBLE : View.GONE);
            glow(tile, i == 0, dp);
            tile.setOnFocusChangeListener((v, has) -> glow(v, has, dp));
            final String launch = pkg;
            tile.setOnClickListener(v -> AlfieHome.openPkg(v, launch));
            tile.setLongClickable(true);
            tile.setOnLongClickListener(v -> {
                showPinMenu(grid, v, launch, pins.contains(launch));
                return true;
            });
            row.addView(tile);
            if (first == null) first = tile;
        }
        if (first != null) first.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Home's dock pulse leaves FanHome.launching true until MainActivity.onResume.
        // All Apps is in front, so that reset never runs; click/Open would no-op.
        FanHome.resetLaunchPulse(findViewById(R.id.alfieAppsRoot));
    }

    private static void glow(View tile, boolean on, float dp) {
        View card = tile.findViewById(R.id.alfieDockCard);
        if (card == null) card = tile;
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(16 * dp);
        g.setColor(AlfieHome.GLASS_FILL);
        int stroke = on ? Math.max(3, Math.round(3 * dp)) : Math.max(1, Math.round(dp));
        g.setStroke(stroke, on ? AlfieHome.GLASS_STROKE_FOCUS : AlfieHome.GLASS_STROKE);
        card.setBackground(g);
    }

    static void showPinMenu(ViewGroup grid, View tile, String pkg, boolean pinned) {
        if (grid == null || tile == null || pkg == null) return;
        Context ctx = tile.getContext();
        View found = grid.getRootView().findViewById(R.id.alfieAppsRoot);
        if (!(found instanceof ViewGroup) && grid.getParent() instanceof View) {
            found = (View) grid.getParent();
        }
        if (!(found instanceof ViewGroup)) return;
        final View root = found;
        AlfieHome.dismissMenu(root);
        View panel = LayoutInflater.from(ctx).inflate(R.layout.popup_inputs, (ViewGroup) root, false);
        LinearLayout rows = panel.findViewById(R.id.rows);
        AlfieHome.addMenuRow(rows, ctx.getString(R.string.library_open), () -> {
            AlfieHome.dismissMenu(root);
            FanHome.resetLaunchPulse(root);
            AlfieHome.openPkg(tile, pkg);
        });
        if (AlfieHome.uninstallIntent(pkg) != null) {
            AlfieHome.addMenuRow(rows, ctx.getString(R.string.library_uninstall), () -> {
                AlfieHome.dismissMenu(root);
                AlfieHome.uninstallPkg(ctx, pkg);
            });
        }
        int title = pinned ? R.string.alfie_unpin : R.string.alfie_pin;
        AlfieHome.addMenuRow(rows, ctx.getString(title), () -> {
            if (pinned) AlfieHome.unpin(ctx, pkg);
            else AlfieHome.pin(ctx, pkg);
            AlfieHome.dismissMenu(root);
            if (ctx instanceof Activity) {
                Activity a = (Activity) ctx;
                @SuppressWarnings("unchecked")
                List<String> apps = grid.getTag() instanceof List
                        ? (List<String>) grid.getTag() : WatchNext.launchablePackages(a);
                bind(a, apps, AlfieHome.pinnedPackages(a));
            }
        });
        panel.setTag(AlfieHome.MENU_TAG);
        ((ViewGroup) root).addView(panel, menuParams(root, tile, panel));
        AlfieHome.bindMenuHost(root);
        if (rows.getChildCount() > 0) rows.getChildAt(0).requestFocus();
    }

    private static ViewGroup.LayoutParams menuParams(View root, View tile, View panel) {
        float dp = tile.getResources().getDisplayMetrics().density;
        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int[] at = AlfieHome.offsetIn(root, tile);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                Math.max(panel.getMeasuredWidth(), Math.round(160 * dp)),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = Math.max(0, at[0]);
        int above = at[1] - panel.getMeasuredHeight() - Math.round(8 * dp);
        lp.topMargin = above > 8 ? above : at[1] + tile.getHeight() + Math.round(8 * dp);
        return lp;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        View root = findViewById(R.id.alfieAppsRoot);
        if (AlfieHome.menuOpen(root) && AlfieHome.onMenuKey(event)) {
            return true;
        }
        if (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                && (event.getKeyCode() == KeyEvent.KEYCODE_MENU
                || event.getKeyCode() == KeyEvent.KEYCODE_INFO)) {
            View focused = getCurrentFocus();
            while (focused != null && !(focused.getTag() instanceof String)) {
                if (!(focused.getParent() instanceof View)) break;
                focused = (View) focused.getParent();
            }
            Object tag = focused == null ? null : focused.getTag();
            if (tag instanceof String) {
                ViewGroup grid = findViewById(R.id.alfieAppsGrid);
                showPinMenu(grid, focused, (String) tag, AlfieHome.isPinned(this, (String) tag));
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
}
