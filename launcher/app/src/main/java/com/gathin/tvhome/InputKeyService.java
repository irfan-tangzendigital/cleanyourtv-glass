package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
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
 * A short HOME starts Glass (launcherx stays the system home). When Glass is already in front,
 * both the down and the up are consumed so Home never clicks Settings or Control Center; that
 * start resets Home (close panels, first tile). When another app is in front, down still passes
 * and up is consumed only after that start succeeds; a failed start, a throw, or a long-press
 * HOME passes through so launcherx still gets Home. A long-press HOME is also watched for the
 * Control Center. Any exception in onKeyEvent returns false. Opt-in: INPUT_KEY_SERVICE=1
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
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable openControlCenter = () -> ControlCenterActivity.toggle(this);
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
     * DPAD, BACK and ENTER always pass through. Short HOME launches Glass. Glass in front: down
     * and up are both consumed. Another app in front: consumed only after a successful start.
     * Mapped buttons (YouTube) and the Input key are consumed only when this helper is sure they
     * are its own.
     */
    private boolean filterKey(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_HOME) {
            if (homeHoldPanel) watchHomeHold(event);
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
     * Short HOME: start Glass. Glass already in front: consume down and up (reset, never a sidebar).
     * Another app in front: consume up only if that start returned. Long press, canceled, or a throw
     * while another app is in front leaves the key for launcherx.
     */
    private boolean onHome(KeyEvent event) {
        boolean inFront = MainActivity.inFront;
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            return HomeOverride.consumeDown(inFront);
        }
        boolean should = HomeOverride.shouldLaunch(event.getAction(), event.isCanceled(), event.getDownTime(),
                event.getEventTime(), ViewConfiguration.getLongPressTimeout());
        int want = HomeOverride.decision(should, inFront);
        boolean launched = false;
        if (want != HomeOverride.PASS) {
            launched = HomeOverride.startGlass(this, true);
        }
        return HomeOverride.consumeUp(inFront, launched);
    }

    /**
     * home_hold_panel: watch HOME without consuming the long press, so the firmware still gets it.
     * Key repeats never reach an accessibility filter, so a timer started on the press opens the Control
     * Center after HOLD_MS. Cleared on up, unbind, interrupt and destroy, and never left armed across a rebind.
     */
    private void watchHomeHold(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() > 0) return;
            handler.removeCallbacks(openControlCenter);
            handler.postDelayed(openControlCenter, RemoteKeys.HOLD_MS);
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            handler.removeCallbacks(openControlCenter);
        }
    }

    private void clearHomeHold() {
        handler.removeCallbacks(openControlCenter);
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
    }

    @Override
    public void onInterrupt() {
        clearHomeHold();
    }
}
