package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * WMO weather glyph for the Home widget and the clock screen: sun, cloud, rain, snow, storm or fog.
 * A coloured oval used to stand in for these; rain then looked like a plain blue dot.
 */
final class WeatherIcon extends Drawable {

    private final String kind;
    private final int color;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    WeatherIcon(String kind) {
        this.kind = kind == null ? "cloud" : kind;
        this.color = Weather.iconColor(this.kind);
    }

    static WeatherIcon create(String kind) {
        return new WeatherIcon(kind);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float s = Math.min(b.width(), b.height());
        if (s <= 0f) return;
        float cx = b.exactCenterX();
        float cy = b.exactCenterY();
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        switch (kind) {
            case "sun":
                drawSun(canvas, cx, cy, s);
                break;
            case "rain":
                drawRain(canvas, cx, cy, s);
                break;
            case "snow":
                drawSnow(canvas, cx, cy, s);
                break;
            case "storm":
                drawStorm(canvas, cx, cy, s);
                break;
            case "fog":
                drawFog(canvas, cx, cy, s);
                break;
            default:
                drawCloud(canvas, cx, cy, s);
                break;
        }
    }

    private void drawSun(Canvas canvas, float cx, float cy, float s) {
        float r = s * 0.22f;
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s * 0.07f);
        float inner = r + s * 0.10f;
        float outer = s * 0.46f;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0;
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            canvas.drawLine(cx + cos * inner, cy + sin * inner, cx + cos * outer, cy + sin * outer, paint);
        }
    }

    private void drawCloud(Canvas canvas, float cx, float cy, float s) {
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx - s * 0.16f, cy + s * 0.04f, s * 0.22f, paint);
        canvas.drawCircle(cx + s * 0.14f, cy + s * 0.06f, s * 0.20f, paint);
        canvas.drawCircle(cx, cy - s * 0.10f, s * 0.24f, paint);
        canvas.drawRect(cx - s * 0.30f, cy + s * 0.02f, cx + s * 0.28f, cy + s * 0.26f, paint);
    }

    private void drawRain(Canvas canvas, float cx, float cy, float s) {
        drawCloud(canvas, cx, cy - s * 0.10f, s * 0.78f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s * 0.07f);
        float y0 = cy + s * 0.10f;
        float y1 = cy + s * 0.38f;
        canvas.drawLine(cx - s * 0.16f, y0, cx - s * 0.24f, y1, paint);
        canvas.drawLine(cx, y0 + s * 0.04f, cx - s * 0.08f, y1, paint);
        canvas.drawLine(cx + s * 0.16f, y0, cx + s * 0.08f, y1, paint);
    }

    private void drawSnow(Canvas canvas, float cx, float cy, float s) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s * 0.08f);
        float arm = s * 0.36f;
        canvas.drawLine(cx, cy - arm, cx, cy + arm, paint);
        canvas.drawLine(cx - arm * 0.86f, cy - arm * 0.50f, cx + arm * 0.86f, cy + arm * 0.50f, paint);
        canvas.drawLine(cx + arm * 0.86f, cy - arm * 0.50f, cx - arm * 0.86f, cy + arm * 0.50f, paint);
    }

    private void drawStorm(Canvas canvas, float cx, float cy, float s) {
        path.reset();
        path.moveTo(cx + s * 0.04f, cy - s * 0.40f);
        path.lineTo(cx - s * 0.18f, cy + s * 0.02f);
        path.lineTo(cx + s * 0.02f, cy + s * 0.02f);
        path.lineTo(cx - s * 0.08f, cy + s * 0.42f);
        path.lineTo(cx + s * 0.22f, cy - s * 0.06f);
        path.lineTo(cx + s * 0.02f, cy - s * 0.06f);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, paint);
    }

    private void drawFog(Canvas canvas, float cx, float cy, float s) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s * 0.08f);
        float half = s * 0.34f;
        canvas.drawLine(cx - half, cy - s * 0.18f, cx + half * 0.70f, cy - s * 0.18f, paint);
        canvas.drawLine(cx - half * 0.70f, cy, cx + half, cy, paint);
        canvas.drawLine(cx - half, cy + s * 0.18f, cx + half * 0.55f, cy + s * 0.18f, paint);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
