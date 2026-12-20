package dev.hop.gps;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Renders crisp 4x high-DPI marker and route arrow bitmaps for all 7 themes in MapLibre GPU layers. */
final class MapIcons {
    static final float SCALE = 4f;
    static final int DENSITY_DPI = 640; // 4x (DENSITY_XXXHIGH) so dp sizes map 1:1

    private MapIcons() {}

    static Bitmap pin(MapStyle style) {
        int dpSize = style == MapStyle.MIRAGE ? 44 : (style == MapStyle.STROKE ? 40 : 36);
        int px = Math.round(dpSize * SCALE);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        bmp.setDensity(DENSITY_DPI);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = px * 0.5f;
        float cy = px * 0.5f;

        switch (style) {
            case HOP:
                p.setStyle(Paint.Style.FILL);
                p.setColor(style.ink);
                c.drawCircle(cx + 2.3f * SCALE, cy + 2.5f * SCALE, 10.6f * SCALE, p);
                c.drawCircle(cx, cy, 10.6f * SCALE, p);
                p.setColor(style.accent);
                c.drawCircle(cx, cy, 8.2f * SCALE, p);
                p.setColor(style.ink);
                c.drawCircle(cx, cy, 4.0f * SCALE, p);
                break;

            case ANCHOR:
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x38ff591d);
                c.drawCircle(cx, cy, 16.0f * SCALE, p);
                p.setColor(0xffffffff);
                c.drawCircle(cx, cy, 9.0f * SCALE, p);
                p.setColor(style.accent);
                c.drawCircle(cx, cy, 6.6f * SCALE, p);
                p.setColor(0xffffffff);
                c.drawCircle(cx, cy, 2.4f * SCALE, p);
                break;

            case STROKE:
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x242455ff);
                c.drawCircle(cx, cy, 13.5f * SCALE, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.6f * SCALE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(style.ink);
                c.drawCircle(cx, cy, 13.5f * SCALE, p);
                c.drawLine(cx, cy - 18f * SCALE, cx, cy - 11.5f * SCALE, p);
                c.drawLine(cx, cy + 11.5f * SCALE, cx, cy + 18f * SCALE, p);
                c.drawLine(cx - 18f * SCALE, cy, cx - 11.5f * SCALE, cy, p);
                c.drawLine(cx + 11.5f * SCALE, cy, cx + 18f * SCALE, cy, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xffffffff);
                c.drawCircle(cx, cy, 7.2f * SCALE, p);
                p.setColor(style.accent);
                c.drawCircle(cx, cy, 5.2f * SCALE, p);
                break;

            case MIRAGE:
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x2600e5b0);
                c.drawCircle(cx, cy, 20.0f * SCALE, p);
                p.setColor(0x4700e5b0);
                c.drawCircle(cx, cy, 12.2f * SCALE, p);
                p.setColor(0xffffffff);
                c.drawCircle(cx, cy, 8.6f * SCALE, p);
                p.setColor(style.accent);
                c.drawCircle(cx, cy, 6.6f * SCALE, p);
                p.setColor(0xff071a15);
                c.drawCircle(cx, cy, 2.4f * SCALE, p);
                break;

            case SHIFT:
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x2622252a);
                c.drawCircle(cx, cy + 1.5f * SCALE, 12.2f * SCALE, p);
                p.setColor(style.ink);
                c.drawCircle(cx, cy, 11.2f * SCALE, p);
                p.setColor(style.accent);
                c.drawCircle(cx, cy, 8.6f * SCALE, p);
                p.setColor(0xffffffff);
                c.drawCircle(cx, cy, 3.2f * SCALE, p);
                break;

            case MOSS:
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x2c1b4332);
                c.drawCircle(cx, cy, 15.2f * SCALE, p);
                p.setColor(0xffffffff);
                c.drawCircle(cx, cy, 9.2f * SCALE, p);
                p.setColor(style.accent);
                c.drawCircle(cx, cy, 6.8f * SCALE, p);
                p.setColor(0xff74c69d);
                c.drawCircle(cx, cy, 2.7f * SCALE, p);
                break;

            case FLIP:
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x3a6b4eff);
                c.drawCircle(cx, cy + 2.0f * SCALE, 12.5f * SCALE, p);
                p.setColor(0xffffffff);
                c.drawCircle(cx, cy, 10.0f * SCALE, p);
                p.setColor(style.accent);
                c.drawCircle(cx, cy, 7.2f * SCALE, p);
                p.setColor(0xffffffff);
                c.drawCircle(cx, cy, 2.7f * SCALE, p);
                break;
        }
        return bmp;
    }

    static Bitmap routeArrow(MapStyle style) {
        int px = Math.round(36 * SCALE);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        bmp.setDensity(DENSITY_DPI);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = px * 0.5f;
        float cy = px * 0.5f;

        p.setStyle(Paint.Style.FILL);
        p.setColor((0x39 << 24) | (style.accent & 0xffffff));
        c.drawCircle(cx, cy, 15.0f * SCALE, p);

        c.save();
        c.translate(cx, cy);
        c.scale(SCALE * 0.72f, SCALE * 0.72f);
        Path arrow = new Path();
        arrow.moveTo(0, -16);
        arrow.lineTo(12, 13);
        arrow.lineTo(0, 8);
        arrow.lineTo(-12, 13);
        arrow.close();

        int stroke = style.dark ? 0xff071a15 : style.ink;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(5f);
        p.setColor(stroke);
        c.drawPath(arrow, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(style.accent);
        c.drawPath(arrow, p);
        c.restore();
        return bmp;
    }

    /** Crisp 4x white geometric 'M' emblem rendered atop line-colored metro station circles. */
    static Bitmap metroGlyph() {
        int px = Math.round(18 * SCALE);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        bmp.setDensity(DENSITY_DPI);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0xffffffff);
        p.setStrokeWidth(2.1f * SCALE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);

        float cx = px * 0.5f;
        float cy = px * 0.5f;
        Path m = new Path();
        m.moveTo(cx - 4.8f * SCALE, cy + 3.8f * SCALE);
        m.lineTo(cx - 3.6f * SCALE, cy - 3.6f * SCALE);
        m.lineTo(cx, cy + 1.4f * SCALE);
        m.lineTo(cx + 3.6f * SCALE, cy - 3.6f * SCALE);
        m.lineTo(cx + 4.8f * SCALE, cy + 3.8f * SCALE);
        c.drawPath(m, p);
        return bmp;
    }
}
