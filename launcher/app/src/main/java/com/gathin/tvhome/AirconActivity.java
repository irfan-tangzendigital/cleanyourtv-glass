package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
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
 * Local Gree / PRISM+ Zero aircon: scan list, then a Glass control card. Rename is stored on
 * this TV by mac. Status polls only while the control view is visible.
 */
public final class AirconActivity extends Activity {

    private static final long POLL_MS = 5000;
    private static final int WHITE = 0xFFFFFFFF, DARK = 0xFF1C1C1E, BLUE = 0xFF0A84FF;
    private static final int TYPE_SHADOW = 0x66000000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Map<String, GreeClient.Device> listed = new LinkedHashMap<>();
    private final Set<String> online = new HashSet<>();

    private View scanPage, controlPage, renamePage, acCard, acPower, acDot, scanAgain;
    private TextView scanStatus, acName, acMeta, acTemp, acMinus, acPlus, acPowerLabel, acRename, acFail;
    private ImageView acPowerIcon;
    private EditText acRenameInput;
    private View acRenameSave;
    private LinearLayout scanList;
    private GreeClient.Device unit;
    private GreeClient.Status shown;
    private boolean scanning;
    private boolean reducedMotion;
    private float density;

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (isDestroyed() || controlPage.getVisibility() != View.VISIBLE || unit == null) return;
            final GreeClient.Device d = unit;
            io.execute(() -> {
                GreeClient.Status s = GreeClient.status(d);
                handler.post(() -> {
                    if (isDestroyed() || unit != d) return;
                    if (s != null) {
                        paintStatus(s);
                        acFail.setVisibility(View.GONE);
                    }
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
        density = getResources().getDisplayMetrics().density;
        reducedMotion = Config.load(this).reducedMotion;
        scanPage = findViewById(R.id.scanPage);
        controlPage = findViewById(R.id.controlPage);
        renamePage = findViewById(R.id.renamePage);
        scanStatus = findViewById(R.id.scanStatus);
        scanAgain = findViewById(R.id.scanAgain);
        scanList = findViewById(R.id.scanList);
        acCard = findViewById(R.id.acCard);
        acName = findViewById(R.id.acName);
        acMeta = findViewById(R.id.acMeta);
        acDot = findViewById(R.id.acDot);
        acPower = findViewById(R.id.acPower);
        acPowerIcon = findViewById(R.id.acPowerIcon);
        acPowerLabel = findViewById(R.id.acPowerLabel);
        acTemp = findViewById(R.id.acTemp);
        acMinus = findViewById(R.id.acMinus);
        acPlus = findViewById(R.id.acPlus);
        acRename = findViewById(R.id.acRename);
        acFail = findViewById(R.id.acFail);
        acRenameInput = findViewById(R.id.acRenameInput);
        acRenameSave = findViewById(R.id.acRenameSave);

        WeatherCard.frost(acCard);
        WeatherCard.frost(findViewById(R.id.renameCard));
        glassButton(scanAgain, 28);
        glassButton(acMinus, 28);
        glassButton(acPlus, 28);
        glassButton(acRename, 22);
        glassButton(acRenameSave, 22);
        acPower.setOnFocusChangeListener((v, focused) -> {
            paintPower(focused);
            FocusSpring.lift(v, focused, 1.04f, reducedMotion);
        });

        scanAgain.setOnClickListener(v -> scan());
        acPower.setOnClickListener(v -> {
            if (unit == null || shown == null) return;
            setPower(!shown.power);
        });
        acMinus.setOnClickListener(v -> nudgeTemp(-1));
        acPlus.setOnClickListener(v -> nudgeTemp(1));
        acRename.setOnClickListener(v -> openRename(unit));
        acRenameSave.setOnClickListener(v -> closeRename(true));
        acRenameInput.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_DONE) {
                closeRename(true);
                return true;
            }
            return false;
        });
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
        if (renamePage.getVisibility() == View.VISIBLE) {
            closeRename(false);
            return;
        }
        if (controlPage.getVisibility() == View.VISIBLE) {
            showList();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                    && renamePage.getVisibility() == View.VISIBLE) {
                closeRename(false);
                return true;
            }
            if (event.getKeyCode() == KeyEvent.KEYCODE_MENU
                    && renamePage.getVisibility() != View.VISIBLE) {
                if (controlPage.getVisibility() == View.VISIBLE && unit != null) {
                    openRename(unit);
                    return true;
                }
                View focused = getCurrentFocus();
                if (focused != null && focused.getParent() == scanList) {
                    focused.performLongClick();
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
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

    void mergeScan(List<GreeClient.Device> units) {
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
        View dot = row.findViewById(R.id.acRowDot);
        name.setText(GreeStore.displayName(d));
        String ip = d.ip == null ? "" : d.ip;
        meta.setText(d.mac + " · " + ip + " · " + GreeClient.encLabel(d.enc));
        paintDot(dot, isOnline);
        name.setAlpha(isOnline ? 1f : 0.7f);
        meta.setAlpha(isOnline ? 1f : 0.7f);
        FrostDrawable glass = frost(24);
        row.setBackground(glass);
        row.setOnFocusChangeListener((v, focused) -> {
            glass.setFocused(focused);
            name.setTextColor(focused ? DARK : WHITE);
            meta.setTextColor(focused ? 0xB31C1C1E : 0xB3FFFFFF);
            shadow(focused, name, meta);
            FocusSpring.lift(v, focused, 1.03f, reducedMotion);
        });
        row.setOnClickListener(v -> pick(d));
        row.setOnLongClickListener(v -> {
            openRename(d);
            return true;
        });
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_MENU) {
                openRename(d);
                return true;
            }
            return false;
        });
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

    void showControl(GreeClient.Device d, GreeClient.Status s) {
        scanPage.setVisibility(View.GONE);
        controlPage.setVisibility(View.VISIBLE);
        unit = d;
        acName.setText(GreeStore.displayName(d));
        String ip = d.ip == null ? "" : d.ip;
        acMeta.setText(d.mac + " · " + ip);
        paintDot(acDot, true);
        paintStatus(s != null ? s : emptyStatus());
        acFail.setVisibility(View.GONE);
        if (acPlus.isFocusable()) acPlus.requestFocus();
        else acMinus.requestFocus();
        handler.removeCallbacks(poll);
        handler.postDelayed(poll, POLL_MS);
    }

    private void showList() {
        handler.removeCallbacks(poll);
        unit = null;
        shown = null;
        controlPage.setVisibility(View.GONE);
        scanPage.setVisibility(View.VISIBLE);
        paintRows();
        View first = scanList.getChildAt(0);
        if (first != null) first.requestFocus();
        else scanAgain.requestFocus();
    }

    void openRename(GreeClient.Device d) {
        if (d == null) return;
        unit = d;
        renamePage.setVisibility(View.VISIBLE);
        acRenameInput.setText(GreeStore.displayName(d));
        acRenameInput.setSelection(acRenameInput.getText().length());
        acRenameInput.requestFocus();
    }

    private void closeRename(boolean save) {
        if (save && unit != null) {
            String typed = acRenameInput.getText() == null ? "" : acRenameInput.getText().toString();
            GreeStore.saveAlias(this, unit.mac, typed);
            unit.alias = typed.trim();
            if (listed.containsKey(unit.mac)) listed.get(unit.mac).alias = unit.alias;
            acName.setText(GreeStore.displayName(unit));
            paintRows();
        }
        hideIme();
        renamePage.setVisibility(View.GONE);
        if (controlPage.getVisibility() == View.VISIBLE) {
            if (acPlus.isFocusable()) acPlus.requestFocus();
            else acMinus.requestFocus();
        } else {
            View first = scanList.getChildAt(0);
            if (first != null) first.requestFocus();
            else scanAgain.requestFocus();
        }
    }

    private void paintStatus(GreeClient.Status s) {
        shown = s;
        boolean on = s.power;
        acPowerLabel.setText(on ? R.string.aircon_on : R.string.aircon_off);
        acPower.setContentDescription(getString(R.string.aircon_power) + ", "
                + getString(on ? R.string.aircon_on : R.string.aircon_off));
        paintPower(acPower.isFocused());
        int t = GreeClient.clampTemp(s.setTemp);
        acTemp.setText(t + getString(R.string.wx_celsius));
        setStepper(acMinus, t > GreeClient.TEMP_MIN);
        setStepper(acPlus, t < GreeClient.TEMP_MAX);
    }

    private void setStepper(TextView btn, boolean on) {
        btn.setEnabled(on);
        btn.setFocusable(on);
        btn.setAlpha(on ? 1f : 0.35f);
        if (!on && btn.isFocused()) {
            if (btn == acPlus) acMinus.requestFocus();
            else acPlus.requestFocus();
        }
    }

    private void setPower(boolean on) {
        if (unit == null) return;
        if (shown != null) {
            shown.power = on;
            paintStatus(shown);
        }
        final GreeClient.Device d = unit;
        io.execute(() -> {
            boolean ok = GreeClient.cmdPower(d, on);
            GreeClient.Status s = ok ? GreeClient.status(d) : null;
            handler.post(() -> {
                if (isDestroyed() || unit != d) return;
                if (s != null) paintStatus(s);
                acFail.setVisibility(ok ? View.GONE : View.VISIBLE);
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
            boolean ok = GreeClient.cmdTemp(d, next);
            GreeClient.Status s = ok ? GreeClient.status(d) : null;
            handler.post(() -> {
                if (isDestroyed() || unit != d) return;
                if (s != null) paintStatus(s);
                acFail.setVisibility(ok ? View.GONE : View.VISIBLE);
            });
        });
    }

    private void glassButton(View v, float radiusDp) {
        FrostDrawable g = frost(radiusDp);
        v.setBackground(g);
        v.setOnFocusChangeListener((view, focused) -> {
            g.setFocused(focused);
            if (view instanceof TextView) {
                TextView t = (TextView) view;
                t.setTextColor(focused ? DARK : WHITE);
                shadow(focused, t);
            }
            if (view == acPower) paintPower(focused);
            FocusSpring.lift(view, focused, 1.04f, reducedMotion);
        });
    }

    private void paintPower(boolean focused) {
        boolean on = shown != null && shown.power;
        if (focused) {
            GradientDrawable bg = ovalish(28 * density);
            bg.setColor(0xF5FFFFFF);
            acPower.setBackground(bg);
            acPowerLabel.setTextColor(DARK);
            acPowerIcon.setColorFilter(DARK);
        } else if (on) {
            GradientDrawable bg = ovalish(28 * density);
            bg.setColor(BLUE);
            acPower.setBackground(bg);
            acPowerLabel.setTextColor(WHITE);
            acPowerIcon.setColorFilter(WHITE);
        } else {
            FrostDrawable g = frost(28);
            acPower.setBackground(g);
            acPowerLabel.setTextColor(WHITE);
            acPowerIcon.setColorFilter(WHITE);
        }
    }

    private FrostDrawable frost(float radiusDp) {
        return new FrostDrawable(radiusDp * density, 1.2f * density, 0x75505058, 0x8C34343C,
                0x8CFFFFFF, 0xF5FFFFFF);
    }

    private static GradientDrawable ovalish(float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radiusPx);
        return g;
    }

    private void paintDot(View dot, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(on ? BLUE : 0x66FFFFFF);
        dot.setBackground(g);
    }

    private void shadow(boolean focused, TextView... texts) {
        for (TextView t : texts) {
            if (focused) t.setShadowLayer(0f, 0f, 0f, 0);
            else t.setShadowLayer(4f * density, 0f, 0.5f * density, TYPE_SHADOW);
        }
    }

    private void hideIme() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && acRenameInput != null) {
            imm.hideSoftInputFromWindow(acRenameInput.getWindowToken(), 0);
        }
    }

    private static GreeClient.Status emptyStatus() {
        GreeClient.Status s = new GreeClient.Status();
        s.setTemp = 24;
        return s;
    }
}
