package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.os.Handler;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Locale;

/**
 * Shared now-playing row (art, fixed-width title/artist with marquee, seek bar and times).
 * Home's slider page and the clock scene bind the same {@code now_playing} layout.
 */
final class NowPlayingStrip {

    final View root;
    final ImageView art;
    final TextView title, artist, elapsed, remaining;
    final View controls;
    final GlassCurrentView ribbon;
    final Marquee.Driver titleMarquee, artistMarquee;

    NowPlayingStrip(View root, Handler handler) {
        this.root = root;
        art = root.findViewById(R.id.npArt);
        title = root.findViewById(R.id.npTitle);
        artist = root.findViewById(R.id.npArtist);
        elapsed = root.findViewById(R.id.npElapsed);
        remaining = root.findViewById(R.id.npRemaining);
        controls = root.findViewById(R.id.npControls);
        ribbon = root.findViewById(R.id.npRibbon);
        titleMarquee = new Marquee.Driver(title, handler);
        artistMarquee = new Marquee.Driver(artist, handler);
    }

    void hideControls() {
        if (controls != null) controls.setVisibility(View.GONE);
    }

    void setText(String t, String a) {
        title.setText(t);
        artist.setText(a);
        artist.setVisibility(a == null || a.isEmpty() ? View.GONE : View.VISIBLE);
        titleMarquee.onText();
        artistMarquee.onText();
    }

    void setArt(Bitmap cover) {
        art.setImageBitmap(cover);
    }

    void setProgress(long pos, long dur) {
        float p = dur > 0 ? pos / (float) dur : -1f;
        ribbon.setProgress(p);
        elapsed.setText(clock(pos));
        if (dur > 0) {
            remaining.setVisibility(View.VISIBLE);
            remaining.setText(clock(dur));
        } else {
            remaining.setVisibility(View.GONE);
        }
    }

    void setMarqueeEnabled(boolean on) {
        titleMarquee.setEnabled(on);
        artistMarquee.setEnabled(on);
    }

    boolean titleMarqueeRunning() {
        return titleMarquee.running();
    }

    void show() {
        root.setVisibility(View.VISIBLE);
    }

    void hide() {
        setMarqueeEnabled(false);
        root.setVisibility(View.GONE);
    }

    static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }
}
