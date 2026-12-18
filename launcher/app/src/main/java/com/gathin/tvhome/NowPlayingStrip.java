package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Outline;
import android.os.Handler;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Locale;

/**
 * Shared now-playing bind (art, title/artist with marquee, seek bar and times).
 * Home's slider page uses {@code now_playing}; the clock scene uses {@code clock_now_playing}.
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

    /** Cover, or the music-note tile so a missing bitmap does not collapse the art square. */
    void setArt(Bitmap cover) {
        if (art == null) return;
        if (cover != null && !cover.isRecycled()) {
            art.setImageBitmap(cover);
            art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.setTag(ClockArt.BITMAP);
        } else {
            art.setImageResource(R.drawable.ic_np_note);
            art.setScaleType(ImageView.ScaleType.CENTER);
            art.setTag(ClockArt.FALLBACK);
        }
    }

    boolean artIsFallback() {
        return art != null && Integer.valueOf(ClockArt.FALLBACK).equals(art.getTag());
    }

    /** Rounded clip for the clock's 68dp square. Home sets its own outline on the same ImageView. */
    void roundArt(float radiusPx) {
        if (art == null) return;
        final float r = Math.max(0f, radiusPx);
        art.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        art.setClipToOutline(true);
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
