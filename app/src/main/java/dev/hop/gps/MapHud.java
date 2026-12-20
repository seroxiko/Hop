package dev.hop.gps;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import static dev.hop.gps.Ui.*;

/** Sized from the current window, including split-screen, route side rail, and changing system insets. */
final class MapHud extends ViewGroup {
    final ActionButton action;
    final TextView credit;
    final ImageButton settings;
    final RouteChip routeToggle;
    final ScrollView routeScroll;
    final RouteChip routeSpeed, routeAdd, routeUndo, routeLoop, routePlay, routeImport, routeExport;

    private final LinearLayout routeRail;
    private final AtlasView map;
    private int margin, gap;
    private boolean side;
    private MapStyle style;
    private int px(float n) { return dp(getContext(), n); }

    MapHud(Context context, AtlasView atlas) {
        super(context);
        map = atlas;
        action = new ActionButton(context);
        addView(action);

        credit = label(context, "© OpenStreetMap", 11, 0xff152932, true);
        credit.setGravity(Gravity.CENTER);
        credit.setSingleLine(true); credit.setHorizontallyScrolling(false);
        credit.setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, TypedValue.COMPLEX_UNIT_DIP);
        credit.setBackground(bg(context, 0xeaffffff, 6));
        credit.setContentDescription(context.getString(R.string.credit_cd));
        addView(credit);

        settings = new ImageButton(context, null, 0);
        settings.setId(View.generateViewId());
        settings.setContentDescription(context.getString(R.string.settings_title));
        settings.setTooltipText(context.getString(R.string.settings_title));
        settings.setImageResource(R.drawable.ic_settings);
        settings.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        settings.setPadding(px(12), px(12), px(12), px(12));
        settings.setFocusable(true);
        addView(settings);

        // Quick Route <-> Point mode toggle directly below Settings gear
        routeToggle = new RouteChip(context, RouteChip.Glyph.ROUTE);
        routeToggle.setContentDescription(context.getString(R.string.menu_to_route));
        routeToggle.setTooltipText(context.getString(R.string.menu_to_route));
        addView(routeToggle);

        // Floating vertical route toolbar (visible only in Route mode, aligned below routeToggle)
        routeScroll = new ScrollView(context);
        routeScroll.setVerticalScrollBarEnabled(false);
        routeScroll.setHorizontalScrollBarEnabled(false);
        routeScroll.setOverScrollMode(OVER_SCROLL_NEVER);
        routeScroll.setClipToPadding(false);
        routeScroll.setVisibility(GONE);

        routeRail = box(context, true);
        routeRail.setGravity(Gravity.CENTER_HORIZONTAL);
        routeSpeed  = addRailChip(context, RouteChip.Glyph.SPEED);
        routeAdd    = addRailChip(context, RouteChip.Glyph.ADD);
        routeUndo   = addRailChip(context, RouteChip.Glyph.UNDO);
        routeLoop   = addRailChip(context, RouteChip.Glyph.LOOP);
        routePlay   = addRailChip(context, RouteChip.Glyph.PLAY);
        routeImport = addRailChip(context, RouteChip.Glyph.IMPORT);
        routeExport = addRailChip(context, RouteChip.Glyph.EXPORT);
        routeScroll.addView(routeRail, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        addView(routeScroll);

        setStyle(atlas.style());
        setOnApplyWindowInsetsListener((v, in) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = in.getInsets(WindowInsets.Type.systemBars() |
                        WindowInsets.Type.displayCutout() | WindowInsets.Type.mandatorySystemGestures());
                setPadding(safe.left, safe.top, safe.right, safe.bottom);
            } else {
                int l = in.getSystemWindowInsetLeft(), t = in.getSystemWindowInsetTop(),
                    r = in.getSystemWindowInsetRight(), b = in.getSystemWindowInsetBottom();
                if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
                    DisplayCutout cut = in.getDisplayCutout();
                    l = Math.max(l, cut.getSafeInsetLeft()); t = Math.max(t, cut.getSafeInsetTop());
                    r = Math.max(r, cut.getSafeInsetRight()); b = Math.max(b, cut.getSafeInsetBottom());
                }
                setPadding(l, t, r, b);
            }
            return in;
        });
    }

    private RouteChip addRailChip(Context c, RouteChip.Glyph glyph) {
        RouteChip chip = new RouteChip(c, glyph);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(48), px(48));
        lp.topMargin = routeRail.getChildCount() == 0 ? 0 : px(4);
        routeRail.addView(chip, lp);
        return chip;
    }

    void updateRouteBar(boolean routeMode, boolean editing, Motion m) {
        Context c = getContext();
        routeToggle.setActive(routeMode);
        String toggleCd = c.getString(routeMode ? R.string.menu_to_point : R.string.menu_to_route);
        routeToggle.setContentDescription(toggleCd);
        routeToggle.setTooltipText(toggleCd);

        int wantVis = routeMode ? VISIBLE : GONE;
        if (routeScroll.getVisibility() != wantVis) {
            routeScroll.setVisibility(wantVis);
            requestLayout();
        }
        if (!routeMode) return;
        String sp = speed(m.speeds[m.speedIndex]);
        routeSpeed.setLabel(sp);
        String speedCd = c.getString(R.string.rail_speed_cd, sp);
        routeSpeed.setContentDescription(speedCd);
        routeSpeed.setTooltipText(speedCd);

        routeAdd.setGlyph(editing ? RouteChip.Glyph.CHECK : RouteChip.Glyph.ADD);
        routeAdd.setActive(editing);
        String addCd = c.getString(editing ? R.string.rail_done_cd : R.string.rail_add_cd);
        routeAdd.setContentDescription(addCd);
        routeAdd.setTooltipText(addCd);

        boolean hasPoints = !m.route.isEmpty();
        routeUndo.setEnabled(hasPoints);
        routeUndo.setAlpha(hasPoints ? 1f : 0.42f);
        String undoCd = c.getString(R.string.rail_undo_cd);
        routeUndo.setContentDescription(undoCd);
        routeUndo.setTooltipText(undoCd);

        routeLoop.setActive(m.loop);
        String loopCd = c.getString(R.string.rail_loop_cd);
        routeLoop.setContentDescription(loopCd);
        routeLoop.setTooltipText(loopCd);

        boolean valid = m.route.size() >= 2 && m.length() > .01;
        boolean moving = m.next >= 0 && !m.paused;
        routePlay.setEnabled(valid || m.next >= 0);
        routePlay.setAlpha((valid || m.next >= 0) ? 1f : 0.42f);
        routePlay.setGlyph(moving ? RouteChip.Glyph.PAUSE : RouteChip.Glyph.PLAY);
        routePlay.setActive(moving);
        String playCd = c.getString(moving ? R.string.rail_pause_cd
                : (m.next >= 0 ? R.string.rail_resume_cd : R.string.rail_play_cd));
        routePlay.setContentDescription(playCd);
        routePlay.setTooltipText(playCd);

        String impCd = c.getString(R.string.rail_import_cd);
        routeImport.setContentDescription(impCd);
        routeImport.setTooltipText(impCd);

        routeExport.setEnabled(m.route.size() >= 2);
        routeExport.setAlpha(m.route.size() >= 2 ? 1f : 0.42f);
        String expCd = c.getString(R.string.rail_export_cd);
        routeExport.setContentDescription(expCd);
        routeExport.setTooltipText(expCd);
    }

    private static boolean hasHardShadow(MapStyle style) {
        return style == MapStyle.HOP || style == MapStyle.STROKE;
    }

    private static GradientDrawable shape(Context c, int startColor, int endColor, int radiusDp) {
        GradientDrawable g;
        if (startColor != endColor) {
            g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        } else {
            g = new GradientDrawable();
            g.setColor(startColor);
        }
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    // The hard ink shadow sits inside the touch target so insets and hit areas stay stable.
    private static Drawable surface(Context c, MapStyle style, int startColor, int endColor,
                                    int radiusDp, int strokeColor, float strokeDp, int shadowOffsetPx) {
        GradientDrawable face = shape(c, startColor, endColor, radiusDp);
        if (strokeDp > 0) face.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        int ripple = style.dark ? 0x33ffffff : 0x33000000;
        RippleDrawable touch = new RippleDrawable(ColorStateList.valueOf(ripple), face, null);
        if (!hasHardShadow(style) || shadowOffsetPx <= 0) return touch;
        LayerDrawable layers = new LayerDrawable(new Drawable[]{bg(c, style.ink, radiusDp), touch});
        layers.setLayerInset(0, shadowOffsetPx, shadowOffsetPx, 0, 0);
        layers.setLayerInset(1, 0, 0, shadowOffsetPx, shadowOffsetPx);
        return layers;
    }

    private Drawable chipSurface(MapStyle next, boolean active, int[] outFg) {
        Context c = getContext();
        int bgStart, bgEnd, fg, radius, stroke = 0, offset = 0;
        float strokeDp = 0f;
        switch (next) {
            case HOP:
                bgStart = active ? next.route : 0xfffffdf6;
                bgEnd = bgStart;
                fg = active ? 0xffffffff : next.ink;
                radius = 10; stroke = next.ink; strokeDp = 2.0f; offset = px(2.5f);
                break;
            case STROKE:
                bgStart = active ? next.accent : 0xffffffff;
                bgEnd = bgStart;
                fg = active ? 0xffffffff : next.ink;
                radius = 8; stroke = next.ink; strokeDp = 1.8f; offset = px(2.5f);
                break;
            case MIRAGE:
                bgStart = active ? next.accent : 0xe0161e29;
                bgEnd = bgStart;
                fg = active ? 0xff071a15 : next.ink;
                radius = 22; stroke = active ? 0x33ffffff : 0xff2b3b4f; strokeDp = 1.1f;
                break;
            case SHIFT:
                bgStart = active ? next.accent : next.ink;
                bgEnd = bgStart;
                fg = 0xffffffff;
                radius = 10;
                break;
            case MOSS:
                bgStart = active ? next.accent : 0xfffafbf7;
                bgEnd = bgStart;
                fg = active ? 0xfff4f7f2 : next.ink;
                radius = 15; stroke = active ? next.accent : 0xffc8d3bf; strokeDp = 1.2f;
                break;
            case FLIP:
                bgStart = active ? next.accent : 0xe8ffffff;
                bgEnd = active ? next.accentEnd : 0xe8ffffff;
                fg = active ? 0xffffffff : 0xff2b3252;
                radius = 22; stroke = active ? 0 : 0x2a6b4eff; strokeDp = active ? 0f : 1.1f;
                break;
            case ANCHOR:
            default:
                bgStart = active ? next.accent : 0xffffffff;
                bgEnd = bgStart;
                fg = active ? 0xffffffff : next.ink;
                radius = 22;
                break;
        }
        outFg[0] = fg;
        return new InsetDrawable(surface(c, next, bgStart, bgEnd, radius, stroke, strokeDp, offset), px(3));
    }

    void setStyle(MapStyle next) {
        style = next;
        Context c = getContext();
        int gearBg, gearFg, gearRadius, gearStroke = 0, gearOffset = 0;
        float gearStrokeDp = 0f, gearElev = 4f;

        switch (next) {
            case HOP:
                gearBg = next.accent; gearFg = next.ink; gearRadius = 10;
                gearStroke = next.ink; gearStrokeDp = 2.4f; gearOffset = px(3); gearElev = 0f;
                break;
            case STROKE:
                gearBg = 0xffffffff; gearFg = next.ink; gearRadius = 8;
                gearStroke = next.ink; gearStrokeDp = 1.8f; gearOffset = px(2.5f); gearElev = 0f;
                break;
            case MIRAGE:
                gearBg = 0xe0161e29; gearFg = next.ink; gearRadius = 24;
                gearStroke = 0xff2b3b4f; gearStrokeDp = 1.1f; gearElev = 5f;
                break;
            case SHIFT:
                gearBg = next.ink; gearFg = 0xfff4f5f7; gearRadius = 10;
                gearElev = 4f;
                break;
            case MOSS:
                gearBg = 0xfffafbf7; gearFg = next.ink; gearRadius = 16;
                gearStroke = 0xffc8d3bf; gearStrokeDp = 1.2f; gearElev = 3f;
                break;
            case FLIP:
                gearBg = 0xe8ffffff; gearFg = 0xff2b3252; gearRadius = 24;
                gearStroke = 0x2a6b4eff; gearStrokeDp = 1.1f; gearElev = 5f;
                break;
            case ANCHOR:
            default:
                gearBg = 0xffffffff; gearFg = next.ink; gearRadius = 24;
                gearElev = 4f;
                break;
        }

        settings.setImageTintList(ColorStateList.valueOf(gearFg));
        settings.setBackground(new InsetDrawable(
                surface(c, next, gearBg, gearBg, gearRadius, gearStroke, gearStrokeDp, gearOffset), px(4)));
        int extra = Math.max(0, gearOffset);
        settings.setPadding(px(12), px(12), px(12) + extra, px(12) + extra);
        settings.setElevation(px(gearElev));

        if (next.dark) {
            credit.setBackground(bg(c, 0xd90d1117, 6));
            credit.setTextColor(0xff9fb1c5);
        } else {
            credit.setBackground(bg(c, 0xeaffffff, 6));
            credit.setTextColor(next.ink);
        }

        routeToggle.applyStyle(next);
        for (int i = 0; i < routeRail.getChildCount(); i++) {
            ((RouteChip) routeRail.getChildAt(i)).applyStyle(next);
        }
        action.applyStyle(next);
        requestLayout();
    }

    private static int exact(int pixels) { return MeasureSpec.makeMeasureSpec(Math.max(0, pixels), MeasureSpec.EXACTLY); }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        int safeW = Math.max(1, w - getPaddingLeft() - getPaddingRight());
        int safeH = Math.max(1, h - getPaddingTop() - getPaddingBottom());
        boolean compact = safeH < px(390) || safeW < px(310);
        boolean large = Math.min(safeW, safeH) >= px(600);
        margin = Math.min(px(compact ? 6 : 9), safeW / 12);
        gap = px(compact ? 6 : 10);
        int usable = Math.max(1, safeW - margin * 2);
        int textWidth = Math.min(usable, px(120));
        boolean compactAction = style == MapStyle.HOP || style == MapStyle.STROKE || style == MapStyle.SHIFT;
        int actionW = Math.min(usable, px(compactAction
                ? (large ? 204 : compact ? 148 : 176)
                : (large ? 276 : compact ? 182 : 228)));
        int actionH = px(large ? 66 : compact ? 50 : 58);
        side = usable >= actionW + 2 * (textWidth + gap);
        int creditH = Math.min(px(21), Math.max(1, safeH / 5));
        int room = safeH - (side ? 0 : creditH) - margin - gap;
        action.measure(exact(actionW), exact(Math.min(actionH, Math.max(1, room))));
        credit.measure(exact(textWidth), exact(creditH));
        int hitSize = Math.min(px(48), Math.min(usable, safeH - 2 * margin));
        settings.measure(exact(hitSize), exact(hitSize));
        routeToggle.measure(exact(hitSize), exact(hitSize));

        if (routeScroll.getVisibility() == VISIBLE) {
            int bottomLimit = safeH - margin - Math.max(credit.getMeasuredHeight() + gap,
                    (side ? 0 : credit.getMeasuredHeight()) + gap + action.getMeasuredHeight() + gap);
            int maxRailH = Math.max(0, bottomLimit - (margin + hitSize + gap + hitSize + gap));
            routeScroll.measure(exact(hitSize), MeasureSpec.makeMeasureSpec(maxRailH, MeasureSpec.AT_MOST));
        } else {
            routeScroll.measure(exact(0), exact(0));
        }
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int r = getWidth() - getPaddingRight() - margin;
        int b = getHeight() - getPaddingBottom() - margin;
        int end = side ? b - gap : b - credit.getMeasuredHeight() - gap;
        int y = Math.max(getPaddingTop(), end - action.getMeasuredHeight());
        int x = (getPaddingLeft() + getWidth() - getPaddingRight() - action.getMeasuredWidth()) / 2;
        action.layout(x, y, x + action.getMeasuredWidth(), y + action.getMeasuredHeight());
        credit.layout(r - credit.getMeasuredWidth(), b - credit.getMeasuredHeight(), r, b);
        int gearTop = getPaddingTop() + margin;
        int gearBottom = gearTop + settings.getMeasuredHeight();
        settings.layout(r - settings.getMeasuredWidth(), gearTop, r, gearBottom);
        int toggleTop = gearBottom + gap;
        int toggleBottom = toggleTop + routeToggle.getMeasuredHeight();
        int limitBottom = Math.min(y - gap, b - credit.getMeasuredHeight() - gap);
        if (toggleBottom <= limitBottom) {
            routeToggle.layout(r - routeToggle.getMeasuredWidth(), toggleTop, r, toggleBottom);
        } else {
            routeToggle.layout(r, toggleTop, r, toggleTop);
        }
        if (routeScroll.getVisibility() == VISIBLE && routeScroll.getMeasuredHeight() > 0) {
            int railTop = toggleBottom + gap;
            int railBottom = Math.min(limitBottom, railTop + routeScroll.getMeasuredHeight());
            if (railBottom > railTop) {
                routeScroll.layout(r - routeScroll.getMeasuredWidth(), railTop, r, railBottom);
            } else {
                routeScroll.layout(r, railTop, r, railTop);
            }
        }
        map.paddingForControls(getPaddingTop(), getHeight() - y);
    }

    /** Compact themed icon/value button for the Route Mode floating side rail. */
    final class RouteChip extends View {
        enum Glyph { ROUTE, SPEED, ADD, CHECK, UNDO, LOOP, PLAY, PAUSE, IMPORT, EXPORT }

        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private Glyph glyph;
        private String label = "";
        private boolean active;
        private int fgColor = 0xff21182c;
        private MapStyle chipStyle = MapStyle.HOP;
        private final float d;

        RouteChip(Context c, Glyph glyph) {
            super(c);
            this.glyph = glyph;
            this.d = c.getResources().getDisplayMetrics().density;
            setClickable(true);
            setFocusable(true);
        }

        void applyStyle(MapStyle next) {
            chipStyle = next;
            refreshSurface();
        }

        void setGlyph(Glyph next) {
            if (glyph != next) { glyph = next; invalidate(); }
        }

        void setLabel(String text) {
            if (!label.equals(text)) { label = text; invalidate(); }
        }

        void setActive(boolean value) {
            if (active != value) { active = value; refreshSurface(); }
        }

        private void refreshSurface() {
            int[] fg = new int[1];
            setBackground(chipSurface(chipStyle, active, fg));
            fgColor = fg[0];
            setElevation(hasHardShadow(chipStyle) ? 0 : dp(getContext(), 3.5f));
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float shift = hasHardShadow(chipStyle) ? 1.2f * d : 0f;
            float cx = getWidth() * 0.5f - shift;
            float cy = getHeight() * 0.5f - shift;

            if (glyph == Glyph.SPEED) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(fgColor);
                p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                p.setTextAlign(Paint.Align.CENTER);
                float sp = label.length() > 3 ? 10.5f : (label.length() > 2 ? 12f : 13.5f);
                p.setTextSize(sp * d);
                Paint.FontMetrics fm = p.getFontMetrics();
                c.drawText(label, cx, cy - (fm.ascent + fm.descent) * 0.5f, p);
                return;
            }

            float u = 1.0f * d;
            p.setStyle(Paint.Style.STROKE);
            p.setColor(fgColor);
            p.setStrokeWidth(2.0f * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            path.reset();

            switch (glyph) {
                case ROUTE:
                    c.drawCircle(cx - 5.2f * u, cy + 4.8f * u, 2.1f * u, p);
                    c.drawCircle(cx + 5.2f * u, cy - 4.8f * u, 2.1f * u, p);
                    path.moveTo(cx - 3.2f * u, cy + 3.8f * u);
                    path.cubicTo(cx + 3.6f * u, cy + 3.8f * u, cx - 3.6f * u, cy - 3.8f * u, cx + 3.2f * u, cy - 3.8f * u);
                    c.drawPath(path, p);
                    break;
                case ADD:
                    c.drawLine(cx, cy - 6.5f * u, cx, cy + 6.5f * u, p);
                    c.drawLine(cx - 6.5f * u, cy, cx + 6.5f * u, cy, p);
                    break;
                case CHECK:
                    path.moveTo(cx - 6.2f * u, cy + 0.4f * u);
                    path.lineTo(cx - 1.6f * u, cy + 5.0f * u);
                    path.lineTo(cx + 6.6f * u, cy - 4.8f * u);
                    c.drawPath(path, p);
                    break;
                case UNDO:
                    path.moveTo(cx - 6.0f * u, cy - 2.2f * u);
                    path.lineTo(cx - 2.2f * u, cy - 6.0f * u);
                    path.moveTo(cx - 6.0f * u, cy - 2.2f * u);
                    path.lineTo(cx - 2.2f * u, cy + 1.6f * u);
                    c.drawPath(path, p);
                    c.drawArc(cx - 5.2f * u, cy - 2.2f * u, cx + 6.6f * u, cy + 7.2f * u, -90, 180, false, p);
                    break;
                case LOOP:
                    c.drawArc(cx - 6.4f * u, cy - 6.4f * u, cx + 6.4f * u, cy + 6.4f * u, -50, 260, false, p);
                    path.moveTo(cx + 2.8f * u, cy - 6.6f * u);
                    path.lineTo(cx + 5.8f * u, cy - 3.6f * u);
                    path.lineTo(cx + 2.0f * u, cy - 2.4f * u);
                    c.drawPath(path, p);
                    break;
                case PLAY:
                    p.setStyle(Paint.Style.FILL);
                    path.moveTo(cx - 4.0f * u, cy - 6.2f * u);
                    path.lineTo(cx + 6.6f * u, cy);
                    path.lineTo(cx - 4.0f * u, cy + 6.2f * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                case PAUSE:
                    p.setStrokeWidth(2.6f * d);
                    c.drawLine(cx - 3.2f * u, cy - 5.5f * u, cx - 3.2f * u, cy + 5.5f * u, p);
                    c.drawLine(cx + 3.2f * u, cy - 5.5f * u, cx + 3.2f * u, cy + 5.5f * u, p);
                    break;
                case IMPORT:
                    // Arrow pointing down into tray
                    c.drawLine(cx, cy - 6.8f * u, cx, cy + 2.2f * u, p);
                    path.moveTo(cx - 3.6f * u, cy - 1.2f * u);
                    path.lineTo(cx, cy + 2.6f * u);
                    path.lineTo(cx + 3.6f * u, cy - 1.2f * u);
                    c.drawPath(path, p);
                    path.reset();
                    path.moveTo(cx - 6.4f * u, cy + 3.2f * u);
                    path.lineTo(cx - 6.4f * u, cy + 6.4f * u);
                    path.lineTo(cx + 6.4f * u, cy + 6.4f * u);
                    path.lineTo(cx + 6.4f * u, cy + 3.2f * u);
                    c.drawPath(path, p);
                    break;
                case EXPORT:
                    // Arrow pointing up out of tray
                    c.drawLine(cx, cy + 2.4f * u, cx, cy - 6.6f * u, p);
                    path.moveTo(cx - 3.6f * u, cy - 3.2f * u);
                    path.lineTo(cx, cy - 7.0f * u);
                    path.lineTo(cx + 3.6f * u, cy - 3.2f * u);
                    c.drawPath(path, p);
                    path.reset();
                    path.moveTo(cx - 6.4f * u, cy + 3.2f * u);
                    path.lineTo(cx - 6.4f * u, cy + 6.4f * u);
                    path.lineTo(cx + 6.4f * u, cy + 6.4f * u);
                    path.lineTo(cx + 6.4f * u, cy + 3.2f * u);
                    c.drawPath(path, p);
                    break;
                default:
                    break;
            }
        }
    }

    static final class ActionButton extends Button {
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path symbol = new Path();
        private boolean running;
        private MapStyle style = MapStyle.HOP;
        private int d(float n) { return dp(getContext(), n); }

        ActionButton(Context context) {
            super(context, null, 0);
            setAllCaps(false); setSingleLine(true); setHorizontallyScrolling(false);
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            setGravity(Gravity.CENTER); setIncludeFontPadding(false);
            setPadding(d(30), 0, d(8), 0);
            setMinWidth(0); setMinHeight(0);
            int max = Math.min(d(26), Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 19,
                    getResources().getDisplayMetrics())));
            setAutoSizeTextTypeUniformWithConfiguration(d(12), Math.max(d(13), max), 1, TypedValue.COMPLEX_UNIT_PX);
            setStateListAnimator(null);
        }

        void applyStyle(MapStyle next) {
            style = next;
            setRotation(next == MapStyle.HOP ? -3f : 0f);
            setElevation(d(hasHardShadow(next) ? 0 : (next == MapStyle.FLIP ? 7 : 5)));
            updateSurface();
        }

        void setState(boolean active) {
            if (active == running && getText().length() > 0) return;
            running = active;
            updateSurface();
        }

        private void updateSurface() {
            Context c = getContext();
            String name = c.getString(running ? R.string.action_stop : R.string.action_start);
            if (!name.contentEquals(getText())) setText(name);
            setContentDescription(c.getString(R.string.action_cd, name));

            int startCol = running ? style.stopFill : style.accent;
            int endCol = running ? style.stopFillEnd : style.accentEnd;
            int textCol = running ? style.stopText : style.startText;
            setTextColor(textCol);
            ink.setColor(running && style == MapStyle.SHIFT ? 0xffff4d4d : textCol);

            int radius, strokeColor = 0, offset = 0;
            float strokeDp = 0f;
            switch (style) {
                case HOP:
                    radius = 14; strokeColor = style.ink; strokeDp = 2.4f; offset = d(4); break;
                case STROKE:
                    radius = 8; strokeColor = style.ink; strokeDp = 2.0f; offset = d(3); break;
                case MIRAGE:
                    radius = 30; strokeColor = 0x33ffffff; strokeDp = 1.0f; break;
                case SHIFT:
                    radius = 10; strokeColor = 0x22000000; strokeDp = 1.0f; break;
                case MOSS:
                    radius = 18; break;
                case FLIP:
                    radius = 30; break;
                case ANCHOR:
                default:
                    radius = 20; break;
            }
            setBackground(surface(c, style, startCol, endCol, radius, strokeColor, strokeDp, offset));
            setPadding(d(30), 0, d(8) + offset, offset);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            if (getWidth() < d(100) || getLayout() == null) return;
            float mid = (getHeight() - getPaddingBottom()) / 2f;
            float x = (getWidth() - getPaddingBottom()) / 2f - getPaint().measureText(getText().toString()) / 2f - d(7);
            float s = d(7);
            if (running) {
                c.drawRoundRect(x - s, mid - s, x + s, mid + s, d(2), d(2), ink);
            } else {
                symbol.reset();
                symbol.moveTo(x - s * .8f, mid - s * 1.12f);
                symbol.lineTo(x + s, mid);
                symbol.lineTo(x - s * .8f, mid + s * 1.12f);
                symbol.close();
                c.drawPath(symbol, ink);
            }
        }
    }
}
