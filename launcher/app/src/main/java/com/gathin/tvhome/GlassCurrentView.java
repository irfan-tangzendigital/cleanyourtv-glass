package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Now-playing progress: a straight round-rect track with a played fill on the same band. No arch, drift,
 * rotationX/Y, cameraDistance or path bend — those read as a warped bar on Android 11 / 1080p.
 */
public class GlassCurrentView extends View {

    private final float density;
    private final GradientDrawable restBar = new GradientDrawable();
    private final GradientDrawable playedBar = new GradientDrawable();
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Played share, 0 to 1, or negative when the track's length is unknown (no fill, no playhead). */
    private float progress = -1f;
    private int accent = 0xFFFFFFFF;
    /** 0 unfocused to 1 focused, animated: the playhead grows. */
    private float focusAmount;
    private ValueAnimator focusAnimator;

    public GlassCurrentView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        restBar.setShape(GradientDrawable.RECTANGLE);
        playedBar.setShape(GradientDrawable.RECTANGLE);
        setRotation(0f);
        setRotationX(0f);
        setRotationY(0f);
        setScaleX(1f);
        setScaleY(1f);
    }

    /** Played share of the track, 0 to 1; negative when the length is unknown. */
    void setProgress(float value) {
        float p = value < 0 ? -1f : Math.min(1f, value);
        if (p == progress) return;
        progress = p;
        invalidate();
    }

    /** The played fill's colour, a light tint of the artwork's. */
    void setAccent(int argb) {
        accent = 0xFF000000 | argb;
        invalidate();
    }

    /** Kept so Home can pause work while hidden; the bar itself does not animate. */
    void setRunning(boolean value) {
        if (!value) invalidate();
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        if (focusAnimator != null) focusAnimator.cancel();
        focusAnimator = ValueAnimator.ofFloat(focusAmount, gainFocus ? 1f : 0f);
        focusAnimator.setDuration(gainFocus ? 320 : 220);
        focusAnimator.setInterpolator(new DecelerateInterpolator(2f));
        focusAnimator.addUpdateListener(a -> {
            focusAmount = (float) a.getAnimatedValue();
            invalidate();
        });
        focusAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (focusAnimator != null) focusAnimator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        NowPlayingBar.Layout bar = NowPlayingBar.layout(w, h, density, progress);
        int left = Math.round(bar.left);
        int top = Math.round(bar.top);
        int right = Math.round(bar.right);
        int bottom = Math.round(bar.bottom);
        restBar.setCornerRadius(bar.radius);
        restBar.setColor(Math.round(0x4D + 0x1A * focusAmount) << 24 | 0xFFFFFF);
        restBar.setBounds(left, top, right, bottom);
        restBar.draw(canvas);
        if (bar.known) {
            int playedRight = Math.round(bar.playedRight);
            if (playedRight > left) {
                int rgb = accent & 0xFFFFFF;
                playedBar.setCornerRadius(bar.radius);
                playedBar.setColor(0xFF000000 | rgb);
                playedBar.setBounds(left, top, playedRight, bottom);
                playedBar.draw(canvas);
            }
            float cy = (bar.top + bar.bottom) / 2f;
            if (focusAmount > 0f) {
                head.setColor(Math.round(0x40 * focusAmount) << 24 | (accent & 0xFFFFFF));
                canvas.drawCircle(bar.playedRight, cy, 13f * density * focusAmount, head);
            }
            head.setColor(0xFFFFFFFF);
            canvas.drawCircle(bar.playedRight, cy, (3.4f + 3.1f * focusAmount) * density, head);
        }
    }
}
