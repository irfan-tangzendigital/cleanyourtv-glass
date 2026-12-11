package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import java.util.Collections;
import java.util.Map;

/**
 * Maps the remote's Input button to the system input switcher, from any app. Remotes such as the Chromecast voice
 * remote send KEYCODE_TV for it, others (KTC and Kalley Realtek Google TV remotes) KEYCODE_TV_INPUT; on Google TV
 * the stock launcher handles both, so with the stock launcher disabled the button does nothing. Buttons listed in
 * input_key_keycodes (config.xml or a theme) open the input switcher the same way, and app_keys start an app (a
 * YouTube button that only the stock launcher answered).
 *
 * A short HOME starts Glass (launcherx stays the system home). Down is never consumed, so a
 * long HOME still reaches launcherx, including while Glass is in front. A short up resets Home
 * (close panels, first tile) and is posted so the hold timer is cleared first. home_hold_panel
 * opens Control Center only on a genuine hold while another app is in front. If the system still
 * shows a stock home within 3s of that HOME key, Glass is started once more (HomeCatch). Any
 * exception in onKeyEvent or onAccessibilityEvent fails open. Opt-in: INPUT_KEY_SERVICE=1
 * build-and-install.sh (or -InputKeyService on Windows).
 */
public class InputKeyService extends AccessibilityService {

    private static final String ACTION_VIEW_INPUTS = "com.android.tv.action.VIEW_INPUTS";
    /** The Control Center opens this long after asking for its screenshot even when none has come. */
    private static final long CAPTURE_WAIT_MS = 350;

    /** The connected service, for the Control Center's screenshot; null while it is off. Main thread only. */
    static InputKeyService running;

    private int[] inputKeycodes = new int[0];
    private Map<Integer, String> appKeys = Collections.emptyMap();
    private Map<Integer, String> appScancodes = Collections.emptyMap();
    private Map<Integer, String> holdAppKeys = Collections.emptyMap();
    private Map<Integer, String> holdAppScancodes = Collections.emptyMap();
    /** restore_key_services was on when the config was read: this helper is noted for ServiceRepair. */
    private boolean repairRecord;
    /** consume_volume_keys: Volume Up/Down go to VolumeKeys instead of on to the firmware. */
    private boolean consumeVolumeKeys;
    /** Stops key filtering while a game controller is connected; null unless gamepad_passthrough and key_filter. */
    private GamepadPassthrough gamepads;
    /** home_hold_panel: a held Home opens the Control Center; a short press opens Glass. */
    private boolean homeHoldPanel;
    private final HomeHold homeHold = new HomeHold();
    private final HomeCatch homeCatch = new HomeCatch();
    private final Handler handler = new Handler(Looper.getMainLooper());
    /** Long HOME: drop the 3s stock-home catch so launcherx / PatchWall can stay. */
    private final Runnable disarmIfLongHome = () -> {
        try {
            if (homeHold.held()) {
                homeCatch.disarm();
                Log.i(HomeCatch.TAG, "long home, disarmed");
            }
        } catch (RuntimeException ignored) {
        }
    };
    private final Runnable openControlCenter = () -> {
        if (!homeHold.shouldOpen(SystemClock.uptimeMillis(), MainActivity.inFront, RemoteKeys.HOLD_MS)) {
            return;
        }
        ControlCenterActivity.open(this);
    };
    /** ACTION_SCREEN_ON is not a manifest broadcast; registered here while the helper is bound. */
    private BroadcastReceiver screenOn;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        running = this;
        // From config.xml or a theme's config.json; theme.sh rebinds this service after a push.
        Config config = Config.load(this);
        // restore_key_services: note that this helper runs, so Home can put it back after a force stop.
        repairRecord = config.restoreKeyServices;
        if (repairRecord) ServiceRepair.connected(this, getClass());
        inputKeycodes = config.inputKeycodes;
        consumeVolumeKeys = config.consumeVolumeKeys;
        homeHoldPanel = getResources().getBoolean(R.bool.home_hold_panel);
        appKeys = RemoteKeys.parseAppKeys(config.appKeys);
        appScancodes = RemoteKeys.parseAppScancodes(config.appKeys);
        RemoteKeys.applyKeyFilter(this, config.keyFilter);
        try {
            AccessibilityServiceInfo info = getServiceInfo();
            if (info != null) {
                info.eventTypes |= AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
                setServiceInfo(info);
            }
        } catch (RuntimeException ignored) {
        }
        holdAppKeys = RemoteKeys.parseHoldAppKeys(config.appKeys);
        holdAppScancodes = RemoteKeys.parseHoldAppScancodes(config.appKeys);
        // gamepad_passthrough, off by default. Only with key_filter on: off, the service never filters keys.
        if (config.gamepadPassthrough && config.keyFilter && gamepads == null) {
            gamepads = new GamepadPassthrough(this);
            gamepads.start();
        }
        if (screenOn == null) {
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent != null && Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                        HomeOverride.startGlass(InputKeyService.this);
                    }
                }
            };
            try {
                IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    registerReceiver(receiver, filter);
                }
                screenOn = receiver;
            } catch (RuntimeException ignored) {
                // SCREEN_ON is optional; a failed register must not take the helper down.
            }
        }
    }

    private boolean isInputKey(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_TV || keyCode == KeyEvent.KEYCODE_TV_INPUT) return true;
        for (int code : inputKeycodes) if (keyCode == code) return true;
        return false;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        try {
            return filterKey(event);
        } catch (RuntimeException e) {
            clearHomeHold();
            return KeyFilter.consumeOnError();
        }
    }

    /**
     * DPAD, BACK and ENTER always pass through. Short HOME launches Glass and is consumed on up.
     * Down and a long HOME pass through so launcherx still gets Home. Mapped buttons (YouTube)
     * and the Input key are consumed only when this helper is sure they are its own.
     */
    private boolean filterKey(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_HOME) {
            return onHome(event);
        }
        if (KeyFilter.passthrough(code)) return false;
        if (consumeVolumeKeys && VolumeKeys.handle(this, event)) return KeyFilter.consume(code, true);
        // A scancode entry is more specific than any keycode, so it goes first.
        if (RemoteKeys.handle(this, event, appScancodes.get(event.getScanCode()),
                holdAppScancodes.get(event.getScanCode()))) return KeyFilter.consume(code, true);
        if (RemoteKeys.handle(this, event, appKeys.get(code), holdAppKeys.get(code))) {
            return KeyFilter.consume(code, true);
        }
        if (!isInputKey(code)) return false;
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
            try {
                startActivity(new Intent(ACTION_VIEW_INPUTS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ActivityNotFoundException ignored) {
            }
        }
        return KeyFilter.consume(code, true);
    }

    /**
     * Short HOME: clear the hold timer, then post the Glass reset so startActivity does not run
     * on this key callback. Long press, canceled, or a throw leaves the key for launcherx.
     */
    private boolean onHome(KeyEvent event) {
        boolean inFront = MainActivity.inFront;
        long now = SystemClock.uptimeMillis();
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() == 0) {
                homeHold.onDown(event.getDownTime());
                homeCatch.noteHomeKey(now);
                handler.removeCallbacks(disarmIfLongHome);
                handler.postDelayed(disarmIfLongHome, ViewConfiguration.getLongPressTimeout());
                handler.removeCallbacks(openControlCenter);
                // While Glass is in front a long HOME goes to launcherx, not Control Center.
                if (homeHoldPanel && !inFront) {
                    handler.postDelayed(openControlCenter, RemoteKeys.HOLD_MS);
                }
                Log.i(HomeCatch.TAG, "home key, armed");
            }
            return HomeOverride.consumeDown(inFront);
        }
        handler.removeCallbacks(openControlCenter);
        handler.removeCallbacks(disarmIfLongHome);
        boolean canceled = event.isCanceled();
        if (canceled) homeHold.onCancel();
        else homeHold.onUp();
        boolean should = HomeOverride.shouldLaunch(event.getAction(), canceled, event.getDownTime(),
                event.getEventTime(), ViewConfiguration.getLongPressTimeout());
        if (should) {
            // Down already armed this press; a lone up (no down delivered) still opens the 3s window.
            if (!homeCatch.armed(now)) homeCatch.noteHomeKey(now);
            if (homeCatch.consumePending(now) == HomeCatch.REDIRECT) {
                handler.post(() -> {
                    try {
                        boolean ok = HomeOverride.startGlass(this, true);
                        Log.i(HomeCatch.TAG, ok ? "redirect pending" : "redirect failed, fail open");
                    } catch (RuntimeException e) {
                        Log.i(HomeCatch.TAG, "redirect failed, fail open");
                    }
                });
            }
        } else {
            homeCatch.disarm();
            Log.i(HomeCatch.TAG, "long home, disarmed");
        }
        if (homeHold.shouldDismissOnUp(should)) {
            handler.post(() -> {
                ControlCenterActivity.dismissIfShown();
                HomeOverride.startGlass(this, true);
            });
            return HomeOverride.consumeUp(inFront, true);
        }
        return HomeOverride.consumeUp(inFront, false);
    }

    private void clearHomeHold() {
        handler.removeCallbacks(openControlCenter);
        handler.removeCallbacks(disarmIfLongHome);
        homeHold.onUnbind();
        homeCatch.disarm();
    }

    /**
     * Takes one screenshot for the Control Center's Liquid Glass (ScreenGlass), then runs {@code then}: as soon as
     * the picture is in, or after CAPTURE_WAIT_MS without it (the panel then draws its plain frost). Needs
     * canTakeScreenshot in xml/input_key_service.xml.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    void capture(Runnable then) {
        boolean[] done = {false};
        Runnable go = () -> {
            if (done[0]) return;
            done[0] = true;
            then.run();
        };
        handler.postDelayed(go, CAPTURE_WAIT_MS);
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override
                public void onSuccess(@NonNull ScreenshotResult result) {
                    HardwareBuffer buffer = result.getHardwareBuffer();
                    if (done[0]) {
                        buffer.close();   // too late: the panel is already up and must not be in its own glass
                        return;
                    }
                    Bitmap screen = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                    if (screen != null) ScreenGlass.set(screen, buffer);
                    else buffer.close();
                    handler.removeCallbacks(go);
                    go.run();
                }

                @Override
                public void onFailure(int errorCode) {
                    handler.removeCallbacks(go);
                    go.run();
                }
            });
        } catch (RuntimeException e) {
            handler.removeCallbacks(go);
            go.run();
        }
    }

    /** Unbound by Android: the user turned the helper off, so Home doesn't put it back (ServiceRepair). */
    @Override
    public boolean onUnbind(Intent intent) {
        clearHomeHold();
        stopScreenOn();
        if (repairRecord) ServiceRepair.disconnected(this, getClass());
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (running == this) running = null;
        clearHomeHold();
        stopScreenOn();
        if (gamepads != null) gamepads.stop();
        if (consumeVolumeKeys) VolumeKeys.stop();
        super.onDestroy();
    }

    private void stopScreenOn() {
        if (screenOn == null) return;
        try {
            unregisterReceiver(screenOn);
        } catch (RuntimeException ignored) {
        }
        screenOn = null;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        try {
            if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                return;
            }
            CharSequence pkgCs = event.getPackageName();
            CharSequence clsCs = event.getClassName();
            String pkg = pkgCs == null ? null : pkgCs.toString();
            String cls = clsCs == null ? null : clsCs.toString();
            int want = homeCatch.onWindow(SystemClock.uptimeMillis(), pkg, cls, homeHold.held());
            if (want == HomeCatch.REDIRECT) {
                boolean ok = HomeOverride.startGlass(this, true);
                Log.i(HomeCatch.TAG, ok ? "redirect " + pkg : "redirect failed, fail open " + pkg);
            } else if (HomeCatch.isStockHome(pkg, cls)) {
                Log.i(HomeCatch.TAG, "skip " + pkg + " " + homeCatch.lastSkip());
            }
        } catch (RuntimeException e) {
            Log.i(HomeCatch.TAG, "event fail open");
        }
    }

    @Override
    public void onInterrupt() {
        clearHomeHold();
    }
}
