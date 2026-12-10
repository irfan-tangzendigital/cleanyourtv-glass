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
 * Alfie-only wallpaper. Home: near-black field, faint stars, a glowing bundle of thin
 * blue-white ribbons. Clock: the same dark field with soft leaf-shaped shadows in the
 * top-right and no ribbons. Drawn in code so the APK stays small.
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
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        ribbon.setStyle(Paint.Style.STROKE);
        ribbon.setStrokeCap(Paint.Cap.ROUND);
        ribbon.setStrokeJoin(Paint.Join.ROUND);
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

        if (clockLeaves) {
            fill.setShader(new LinearGradient(0, 0, 0, h,
                    0xFF05070A, 0xFF0A1210, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, fill);
            drawStars(canvas, w, h, 0.4f);
            drawLeaves(canvas, w, h);
            return;
        }

        fill.setShader(new LinearGradient(0, 0, w * 0.15f, h,
                new int[]{0xFF04080F, 0xFF071624, 0xFF0A2032},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, fill);
        drawStars(canvas, w, h, 1f);
        drawRibbonBundle(canvas, w, h, h * 0.40f, 0.12f, 0.15f);
        drawRibbonBundle(canvas, w, h, h * 0.54f, 0.10f, 1.05f);
        drawRibbonBundle(canvas, w, h, h * 0.67f, 0.08f, 2.1f);
    }

    private void drawStars(Canvas canvas, int w, int h, float alpha) {
        int cols = 18, rows = 10;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (((c * 31 + r * 17) % 5) != 0) continue;
                float x = (c + 0.35f + ((r * 17) % 7) * 0.05f) * w / cols;
                float y = (r + 0.4f + ((c * 13) % 5) * 0.08f) * h / rows;
                float s = 1.0f + ((c * r + c) % 4);
                int a = Math.round(0x66 * alpha);
                star.setColor((a << 24) | 0x00FFFFFF);
                canvas.drawCircle(x, y, s, star);
            }
        }
    }

    /** Soft foliage, not a green disc: overlapping dark ovals in the top-right. */
    private void drawLeaves(Canvas canvas, int w, int h) {
        float cx = w * 0.86f, cy = h * 0.12f;
        leaf.setShader(new RadialGradient(cx, cy, h * 0.42f,
                new int[]{0x3A121A16, 0x22101814, 0x00000000},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, h * 0.42f, leaf);
        leaf.setShader(null);
        drawLeafOval(canvas, cx - h * 0.02f, cy, -32f, h * 0.20f, h * 0.34f, 0x48141C18);
        drawLeafOval(canvas, cx + h * 0.10f, cy + h * 0.02f, 22f, h * 0.16f, h * 0.28f, 0x3A101814);
        drawLeafOval(canvas, cx - h * 0.10f, cy + h * 0.06f, 8f, h * 0.14f, h * 0.22f, 0x30101812);
        drawLeafOval(canvas, cx + h * 0.04f, cy - h * 0.06f, -12f, h * 0.12f, h * 0.20f, 0x28141A16);
    }

    private void drawLeafOval(Canvas canvas, float cx, float cy, float deg, float rx, float ry, int color) {
        leaf.setColor(color);
        canvas.save();
        canvas.rotate(deg, cx, cy);
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, leaf);
        canvas.restore();
    }

    private void drawRibbonBundle(Canvas canvas, int w, int h, float midY, float amp, float phase) {
        int strands = 13;
        float amplitude = h * amp;
        for (int s = 0; s < strands; s++) {
            float frac = (s - (strands - 1) / 2f) / ((strands - 1) / 2f);
            float yOff = frac * h * 0.028f;
            float phaseS = phase + frac * 0.22f;
            float ampS = amplitude * (1f - Math.abs(frac) * 0.28f);
            sine(w, midY + yOff, ampS, phaseS);
            float glow = Math.max(10f, h * 0.022f) * (1f - Math.abs(frac) * 0.45f);
            ribbon.setShader(null);
            int ga = Math.max(0x10, Math.round(0x28 * (1f - Math.abs(frac) * 0.5f)));
            ribbon.setColor((ga << 24) | 0x00A8E7FF);
            ribbon.setStrokeWidth(glow);
            canvas.drawPath(wave, ribbon);
            ribbon.setStrokeWidth(Math.max(1.4f, h * 0.0036f));
            ribbon.setShader(new LinearGradient(0, midY, w, midY,
                    new int[]{0x00FFFFFF, 0x66D6F4FF, 0xE8F4FCFF, 0xB090D8FF, 0x00A0D0FF},
                    new float[]{0f, 0.18f, 0.48f, 0.78f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawPath(wave, ribbon);
        }
        ribbon.setShader(null);
    }

    private void sine(int w, float midY, float amplitude, float phase) {
        wave.reset();
        int steps = 48;
        wave.moveTo(-24, midY + (float) Math.sin(phase * Math.PI) * amplitude * 0.2f);
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            float x = t * w + 24;
            float y = midY + (float) Math.sin((t * 2.15 + phase) * Math.PI) * amplitude
                    + (float) Math.sin((t * 4.4 + phase * 0.6) * Math.PI) * amplitude * 0.18f;
            float pt = (i - 0.5f) / steps;
            float px = pt * w + 24;
            float py = midY + (float) Math.sin((pt * 2.15 + phase) * Math.PI) * amplitude
                    + (float) Math.sin((pt * 4.4 + phase * 0.6) * Math.PI) * amplitude * 0.18f;
            wave.quadTo(px, py, x, y);
        }
    }
}
