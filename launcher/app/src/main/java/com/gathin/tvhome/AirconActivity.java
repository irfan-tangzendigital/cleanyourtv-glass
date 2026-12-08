package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local Gree / PRISM+ Zero aircon page: scan list, then bind and control one unit. Opened from
 * Control Center. Status polls only while the control view is visible. Rescan merges by mac;
 * stored units that stay quiet show as offline.
 */
public final class AirconActivity extends Activity {

    private static final long POLL_MS = 5000;
    private static final float ONLINE_ALPHA = 1f;
    private static final float OFFLINE_ALPHA = 0.45f;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Map<String, GreeClient.Device> listed = new LinkedHashMap<>();
    private final Set<String> online = new HashSet<>();

    private View scanPage, controlPage;
    private TextView scanStatus, scanAgain, acName, acPower, acTemp, acMinus, acPlus;
    private LinearLayout scanList;
    private GreeClient.Device unit;
    private GreeClient.Status shown;
    private boolean scanning;

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (isDestroyed() || controlPage.getVisibility() != View.VISIBLE || unit == null) return;
            final GreeClient.Device d = unit;
            io.execute(() -> {
                GreeClient.Status s = GreeClient.status(d);
                handler.post(() -> {
                    if (isDestroyed() || unit != d) return;
                    if (s != null) paintStatus(s);
                    if (controlPage.getVisibility() == View.VISIBLE) {
                        handler.postDelayed(poll, POLL_MS);
                    }
                });
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_aircon);
        scanPage = findViewById(R.id.scanPage);
        controlPage = findViewById(R.id.controlPage);
        scanStatus = findViewById(R.id.scanStatus);
        scanAgain = findViewById(R.id.scanAgain);
        scanList = findViewById(R.id.scanList);
        acName = findViewById(R.id.acName);
        acPower = findViewById(R.id.acPower);
        acTemp = findViewById(R.id.acTemp);
        acMinus = findViewById(R.id.acMinus);
        acPlus = findViewById(R.id.acPlus);

        scanAgain.setOnClickListener(v -> scan());
        acPower.setOnClickListener(v -> {
            if (unit == null || shown == null) return;
            setPower(!shown.power);
        });
        acMinus.setOnClickListener(v -> nudgeTemp(-1));
        acPlus.setOnClickListener(v -> nudgeTemp(1));
        seedStored(false);
        paintRows();
        scan();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (controlPage.getVisibility() == View.VISIBLE) {
            handler.removeCallbacks(poll);
            handler.post(poll);
        }
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(poll);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(poll);
        io.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (controlPage.getVisibility() == View.VISIBLE) {
            showList();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && controlPage.getVisibility() == View.VISIBLE) {
            showList();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void scan() {
        if (scanning) return;
        WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        try {
            if (wifi != null && !wifi.isWifiEnabled()) {
                seedStored(false);
                paintRows();
                scanStatus.setText(R.string.aircon_offline);
                scanAgain.requestFocus();
                return;
            }
        } catch (RuntimeException ignored) {
        }
        scanning = true;
        scanStatus.setText(R.string.aircon_scanning);
        scanAgain.requestFocus();
        io.execute(() -> {
            List<GreeClient.Device> found;
            try {
                found = GreeClient.scan(this);
            } catch (RuntimeException e) {
                found = java.util.Collections.emptyList();
            }
            final List<GreeClient.Device> units = found;
            handler.post(() -> {
                scanning = false;
                if (isDestroyed()) return;
                mergeScan(units);
            });
        });
    }

    private void seedStored(boolean keepOnline) {
        if (!keepOnline) online.clear();
        for (GreeClient.Device d : GreeStore.loadAll(this)) {
            if (!listed.containsKey(d.mac)) listed.put(d.mac, d);
        }
    }

    private void mergeScan(List<GreeClient.Device> units) {
        seedStored(true);
        online.clear();
        for (GreeClient.Device d : units) {
            GreeStore.applySaved(this, d);
            GreeStore.remember(this, d);
            listed.put(d.mac, d);
            online.add(d.mac);
        }
        paintRows();
        if (listed.isEmpty()) {
            scanStatus.setText(R.string.aircon_none);
            scanAgain.requestFocus();
        } else {
            scanStatus.setText(getString(R.string.aircon_units, listed.size()));
            View first = scanList.getChildAt(0);
            if (first != null) first.requestFocus();
            else scanAgain.requestFocus();
        }
    }

    private void paintRows() {
        scanList.removeAllViews();
        for (GreeClient.Device d : listed.values()) addRow(d, online.contains(d.mac));
    }

    private void addRow(GreeClient.Device d, boolean isOnline) {
        View row = getLayoutInflater().inflate(R.layout.item_aircon_row, scanList, false);
        TextView name = row.findViewById(R.id.acRowName);
        TextView meta = row.findViewById(R.id.acRowMeta);
        name.setText(d.name);
        String line = (d.ip == null ? "" : d.ip) + "  " + d.mac + "  " + GreeClient.encLabel(d.enc);
        if (!isOnline) line = line + "  " + getString(R.string.aircon_row_offline);
        meta.setText(line.trim());
        float a = isOnline ? ONLINE_ALPHA : OFFLINE_ALPHA;
        name.setAlpha(a);
        meta.setAlpha(a);
        row.setOnClickListener(v -> pick(d));
        scanList.addView(row);
    }

    private void pick(GreeClient.Device d) {
        scanStatus.setText(R.string.aircon_binding);
        io.execute(() -> {
            GreeStore.applySaved(this, d);
            boolean ok;
            try {
                ok = GreeClient.bind(d);
            } catch (RuntimeException e) {
                ok = false;
            }
            if (ok) GreeStore.save(this, d);
            GreeClient.Status s = ok ? GreeClient.status(d) : null;
            final boolean bound = ok;
            handler.post(() -> {
                if (isDestroyed()) return;
                if (!bound) {
                    Toast.makeText(this, R.string.aircon_bind_fail, Toast.LENGTH_SHORT).show();
                    scanStatus.setText(R.string.aircon_bind_fail);
                    return;
                }
                unit = d;
                showControl(d, s);
            });
        });
    }

    private void showControl(GreeClient.Device d, GreeClient.Status s) {
        scanPage.setVisibility(View.GONE);
        controlPage.setVisibility(View.VISIBLE);
        acName.setText(d.name);
        paintStatus(s != null ? s : emptyStatus());
        acPower.requestFocus();
        handler.removeCallbacks(poll);
        handler.postDelayed(poll, POLL_MS);
    }

    private void showList() {
        handler.removeCallbacks(poll);
        unit = null;
        shown = null;
        controlPage.setVisibility(View.GONE);
        scanPage.setVisibility(View.VISIBLE);
        View first = scanList.getChildAt(0);
        if (first != null) first.requestFocus();
        else scanAgain.requestFocus();
    }

    private void paintStatus(GreeClient.Status s) {
        shown = s;
        acPower.setText(s.power ? R.string.aircon_on : R.string.aircon_off);
        acPower.setContentDescription(getString(R.string.aircon_power) + ", "
                + getString(s.power ? R.string.aircon_on : R.string.aircon_off));
        acTemp.setText(GreeClient.clampTemp(s.setTemp) + getString(R.string.wx_celsius));
    }

    private void setPower(boolean on) {
        if (unit == null) return;
        if (shown != null) {
            shown.power = on;
            paintStatus(shown);
        }
        final GreeClient.Device d = unit;
        io.execute(() -> {
            GreeClient.cmdPower(d, on);
            GreeClient.Status s = GreeClient.status(d);
            handler.post(() -> {
                if (isDestroyed() || unit != d || s == null) return;
                paintStatus(s);
            });
        });
    }

    private void nudgeTemp(int delta) {
        if (unit == null) return;
        int now = shown == null ? 24 : shown.setTemp;
        int next = GreeClient.clampTemp(now + delta);
        if (shown != null) {
            shown.setTemp = next;
            paintStatus(shown);
        } else {
            acTemp.setText(next + getString(R.string.wx_celsius));
        }
        final GreeClient.Device d = unit;
        io.execute(() -> {
            GreeClient.cmdTemp(d, next);
            GreeClient.Status s = GreeClient.status(d);
            handler.post(() -> {
                if (isDestroyed() || unit != d || s == null) return;
                paintStatus(s);
            });
        });
    }

    private static GreeClient.Status emptyStatus() {
        GreeClient.Status s = new GreeClient.Status();
        s.setTemp = 24;
        return s;
    }
}
