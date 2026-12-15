package dev.hop.gps;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

/** The map, HUD and settings share the same theme preference. No location state is touched. */
enum MapStyle {
    HOP(
            "Hop", R.string.theme_hop_sub, false,
            0xff21182c, 0xffffe12d, 0xffffe12d, 0xff7324df,
            0xfffbf5fc, 0xffd6efbc, 0xffa7a4eb,
            0xfffffdf6, 0xff21182c, 0xff675778,
            0xff21182c, 0xffffabe0, 0xffffabe0, 0xff21182c
    ),
    ANCHOR(
            "Anchor", R.string.theme_anchor_sub, false,
            0xff30251f, 0xfff65017, 0xfff65017, 0xfff65017,
            0xfff7f2e8, 0xffd8e9c4, 0xffa3d5da,
            0xfffffaf4, 0xffe4d7c4, 0xff6f6054,
            0xffffffff, 0xff30251f, 0xff30251f, 0xffffffff
    ),
    STROKE(
            "Stroke", R.string.theme_stroke_sub, false,
            0xff141414, 0xff2455ff, 0xff2455ff, 0xff2455ff,
            0xfff8f7f4, 0xffdce6d8, 0xffc7d6e2,
            0xfffdfcf9, 0xff141414, 0xff5a5955,
            0xffffffff, 0xff141414, 0xff141414, 0xffffffff
    ),
    MIRAGE(
            "Mirage", R.string.theme_mirage_sub, true,
            0xffe6eef8, 0xff00e5b0, 0xff00e5b0, 0xff00e5b0,
            0xff0d1117, 0xff132622, 0xff0f2742,
            0xff141b24, 0xff29384a, 0xff8ea0b5,
            0xff071a15, 0xffff4d6a, 0xffff4d6a, 0xffffffff
    ),
    SHIFT(
            "Shift", R.string.theme_shift_sub, false,
            0xff22252a, 0xffff521b, 0xffff521b, 0xffff521b,
            0xfff1f2f4, 0xffd9e5d4, 0xffbdd2e4,
            0xfff4f5f7, 0xffd0d4dc, 0xff626873,
            0xffffffff, 0xff22252a, 0xff22252a, 0xffffffff
    ),
    MOSS(
            "Moss", R.string.theme_moss_sub, false,
            0xff1b4332, 0xff1b4332, 0xff1b4332, 0xff1b4332,
            0xfff5f6f0, 0xffcbe2bd, 0xffb5d6de,
            0xfff9faf5, 0xffd5ddcf, 0xff54695d,
            0xfff4f7f2, 0xffc85a32, 0xffc85a32, 0xffffffff
    ),
    FLIP(
            "Flip", R.string.theme_flip_sub, false,
            0xff1e2438, 0xff6b4eff, 0xff3b82f6, 0xff6b4eff,
            0xfff7f9fc, 0xffccf0de, 0xff9ed0ff,
            0xfff9fbff, 0xffd8e0f2, 0xff5c6680,
            0xffffffff, 0xfff43f5e, 0xfffb7185, 0xffffffff
    );

    private static final String KEY = "map_style";
    final String label;
    final int subtitleRes;
    final boolean dark;
    final int ink, accent, accentEnd, route, paper, park, water;
    final int surface, surfaceBorder, muted;
    final int startText, stopFill, stopFillEnd, stopText;

    MapStyle(String label, int subtitleRes, boolean dark,
             int ink, int accent, int accentEnd, int route,
             int paper, int park, int water,
             int surface, int surfaceBorder, int muted,
             int startText, int stopFill, int stopFillEnd, int stopText) {
        this.label = label;
        this.subtitleRes = subtitleRes;
        this.dark = dark;
        this.ink = ink;
        this.accent = accent;
        this.accentEnd = accentEnd;
        this.route = route;
        this.paper = paper;
        this.park = park;
        this.water = water;
        this.surface = surface;
        this.surfaceBorder = surfaceBorder;
        this.muted = muted;
        this.startText = startText;
        this.stopFill = stopFill;
        this.stopFillEnd = stopFillEnd;
        this.stopText = stopText;
    }

    String subtitle(Context c) { return c.getString(subtitleRes); }

    static MapStyle read(SharedPreferences prefs) {
        if (prefs == null) return HOP;
        String raw = prefs.getString(KEY, null);
        if (raw == null) return HOP;
        for (MapStyle s : values()) {
            if (s.name().equals(raw)) return s;
        }
        return HOP;
    }

    void save(SharedPreferences prefs) { prefs.edit().putString(KEY, name()).apply(); }

    // Software fallback palette mapping (used under Robolectric tests).
    void tint(Bitmap frame) {
        int w = frame.getWidth(), h = frame.getHeight();
        int[] pixels = new int[w * 16];
        for (int y = 0; y < h; y += 16) {
            int rows = Math.min(16, h - y);
            frame.getPixels(pixels, 0, w, 0, y, w, rows);
            for (int i = 0; i < rows * w; i++) pixels[i] = mapColor(pixels[i]);
            frame.setPixels(pixels, 0, w, 0, y, w, rows);
        }
    }

    int mapColor(int argb) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        if (r + g + b < 470 || Math.min(r, Math.min(g, b)) < 117) return argb;
        if (this == HOP) {
            if (b > r + 22 && g > r + 14 && b >= g) return 0xffaba7eb;
            if (g > r + 9 && g > b + 8) return g >= 228 ? 0xffd7efbd : 0xffb9dda8;
            if (r >= 249 && g >= 249 && b >= 249) return argb;
            if (r >= 234 && g >= 225 && b >= 218 && Math.abs(r - g) <= 10 && Math.abs(g - b) <= 14) return paper;
            if (r >= 225 && b > r + 6 && b > g + 6) return 0xffeee3f8;
            if (r > 235 && g > 200 && b < 194) return 0xffffefae;
            if (r >= 178 && r <= 232 && Math.abs(r - g) < 24 && Math.abs(g - b) < 22)
                return g <= 193 ? 0xffada0be : 0xffe5d4ef;
            return argb;
        }
        if (this == ANCHOR) {
            if (b > r + 22 && g > r + 14 && b >= g) return 0xffa6d7dc;
            if (g > r + 9 && g > b + 8) return g >= 228 ? 0xffdbe9c8 : 0xffc9dfb9;
            if (r >= 249 && g >= 249 && b >= 249) return argb;
            if (r >= 234 && g >= 225 && b >= 218 && Math.abs(r - g) <= 10 && Math.abs(g - b) <= 14) return paper;
            if (r >= 225 && b > r + 6 && b > g + 6) return 0xffeee8da;
            if (r > 235 && g > 200 && b < 194) return 0xffffe4b7;
            if (r >= 178 && r <= 232 && Math.abs(r - g) < 24 && Math.abs(g - b) < 22)
                return g <= 193 ? 0xffc3b9a6 : 0xffe4ddcf;
            return argb;
        }
        if (b > r + 22 && g > r + 14 && b >= g) return water;
        if (g > r + 9 && g > b + 8) return park;
        if (r >= 234 && g >= 225 && b >= 218 && Math.abs(r - g) <= 10 && Math.abs(g - b) <= 14) return paper;
        return dark ? paper : argb;
    }
}
