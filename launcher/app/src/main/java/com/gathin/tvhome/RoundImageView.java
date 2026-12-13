package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

/**
 * Alfie Continue Watching poster. Clips in {@link #draw} so rounded corners show in
 * software screenshots and on the TV; {@link #setClipToOutline} covers hardware layers.
 * Default Home never inflates this.
 */
public final class RoundImageView extends ImageView {

    private final Path path = new Path();
    private final RectF rect = new RectF();
    private float radius;

    public RoundImageView(Context context) {
        super(context);
        init();
    }

    public RoundImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public RoundImageView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        radius = AlfieHome.POSTER_RADIUS_DP * getResources().getDisplayMetrics().density;
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, Math.max(0, view.getWidth()),
                        Math.max(0, view.getHeight()), radius);
            }
        });
        setClipToOutline(true);
    }

    public void setCornerRadius(float px) {
        radius = Math.max(0f, px);
        invalidateOutline();
        invalidate();
    }

    float cornerRadius() {
        return radius;
    }

    @Override
    public void draw(Canvas canvas) {
        int save = canvas.save();
        int w = getWidth();
        int h = getHeight();
        if (w > 0 && h > 0 && radius > 0f) {
            rect.set(0, 0, w, h);
            path.reset();
            path.addRoundRect(rect, radius, radius, Path.Direction.CW);
            canvas.clipPath(path);
        }
        super.draw(canvas);
        canvas.restoreToCount(save);
    }
}
