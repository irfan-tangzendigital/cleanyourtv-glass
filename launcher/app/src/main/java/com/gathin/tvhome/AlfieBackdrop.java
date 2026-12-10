package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * Alfie-only wallpaper: dark field, faint stars, flowing blue-white ribbons.
 * Clock mode adds soft leaf-shaped shadows in the top-right. Drawn in code so the APK stays small
 * and default TVs never load it.
 */
public class AlfieBackdrop extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ribbon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint leaf = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wave = new Path();
    private boolean clockLeaves;

    public AlfieBackdrop(Context context) {
        super(context);
        init();
    }

    public AlfieBackdrop(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public AlfieBackdrop(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setWillNotDraw(false);
        ribbon.setStyle(Paint.Style.STROKE);
        ribbon.setStrokeCap(Paint.Cap.ROUND);
        star.setStyle(Paint.Style.FILL);
        leaf.setStyle(Paint.Style.FILL);
    }

    void setClockLeaves(boolean on) {
        clockLeaves = on;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        fill.setShader(new LinearGradient(0, 0, 0, h,
                0xFF071018, 0xFF0B1C2E, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, fill);

        star.setColor(0x66FFFFFF);
        int cols = 18, rows = 10;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                float x = (c + 0.35f + ((r * 17) % 7) * 0.05f) * w / cols;
                float y = (r + 0.4f + ((c * 13) % 5) * 0.08f) * h / rows;
                float s = 1.1f + ((c * r + c) % 4);
                if (((c * 31 + r * 17) % 5) == 0) canvas.drawCircle(x, y, s, star);
            }
        }

        ribbon.setStrokeWidth(Math.max(8f, h / 90f));
        drawRibbon(canvas, w, h, h * 0.38f, 0x66A8E7FF, 1.15f, 0f);
        ribbon.setStrokeWidth(Math.max(14f, h / 55f));
        drawRibbon(canvas, w, h, h * 0.52f, 0x5590D4FF, 0.9f, 0.7f);
        ribbon.setStrokeWidth(Math.max(6f, h / 110f));
        drawRibbon(canvas, w, h, h * 0.64f, 0x33FFFFFF, 1.4f, 1.3f);

        if (clockLeaves) {
            float cx = w * 0.82f, cy = h * 0.18f;
            leaf.setShader(new RadialGradient(cx, cy, h * 0.42f,
                    new int[]{0x332E5A38, 0x221C3A28, 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, h * 0.42f, leaf);
            leaf.setShader(null);
            leaf.setColor(0x22182A1C);
            canvas.save();
            canvas.rotate(-18f, cx, cy);
            canvas.drawOval(cx - h * 0.12f, cy - h * 0.22f, cx + h * 0.18f, cy + h * 0.08f, leaf);
            canvas.restore();
        }
    }

    private void drawRibbon(Canvas canvas, int w, int h, float midY, int color, float amp, float phase) {
        wave.reset();
        float amplitude = h * 0.07f * amp;
        wave.moveTo(-20, midY);
        int steps = 12;
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            float x = t * w;
            float y = midY + (float) Math.sin((t * 2.2 + phase) * Math.PI) * amplitude;
            float px = (i - 0.5f) / steps * w;
            float py = midY + (float) Math.sin(((i - 0.5f) / steps * 2.2 + phase) * Math.PI) * amplitude
                    * (i % 2 == 0 ? 1.15f : 0.85f);
            wave.quadTo(px, py, x, y);
        }
        ribbon.setColor(color);
        canvas.drawPath(wave, ribbon);
    }
}
