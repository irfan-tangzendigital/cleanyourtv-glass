package com.gathin.tvhome;

import android.service.dreams.DreamService;

/**
 * Screensaver: the launcher's thin clock and date over Home's current wallpaper (ClockScene).
 * Weather and prayer are the last cache, never a live fetch from the dream.
 * Fan: muted Jarvis loop behind the clock. Living: muted cats loop. Still until first frame.
 */
public class ClockDream extends DreamService {

    private ClockScene scene;

    ClockScene scene() {
        return scene;
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);   // any key wakes the TV back to where it was
        setFullscreen(true);
        setScreenBright(false);
        setContentView(GlassProfile.clockLayout(this));
        scene = new ClockScene(getWindow().getDecorView());
        scene.useHomeWallpaper(this);
        scene.bindWeather(Widgets.cachedWeather(this));
        scene.bindPrayer(this);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (scene != null) scene.start();
    }

    @Override
    public void onDreamingStopped() {
        if (scene != null) scene.stop();
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        if (scene != null) scene.stop();
        super.onDetachedFromWindow();
    }
}
