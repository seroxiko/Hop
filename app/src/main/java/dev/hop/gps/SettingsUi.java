package dev.hop.gps;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

import java.util.List;

import static dev.hop.gps.Ui.*;

/** Theme-aware custom dialogs, vector icon badges, and mini map-palette theme picker. */
final class SettingsUi {
    enum Icon {
        METHOD, THEME, LANGUAGE, INTERVAL, ROUTE, POINT, ADD, UNDO, SPEED, PLAY, PAUSE,
        OPTIONS, COORDS, FAVORITE, CENTER, ZOOM, CHECK, APP, HELP, STAR
    }

    static final class Row {
        final String title, hint, value;
        final Icon icon;
        final Runnable job;

        Row(String title, String hint, String value, Icon icon, Runnable job) {
            this.title = title;
            this.hint = hint;
            this.value = value;
            this.icon = icon;
            this.job = job;
        }

        @Override public String toString() { return title; }
    }

    static final class Choice {
        final String title, subtitle;
        Choice(String title, String subtitle) { this.title = title; this.subtitle = subtitle; }
        @Override public String toString() { return title; }
    }

    private SettingsUi() {}

    static int dialogThemeRes(MapStyle style) {
        if (style.dark) return R.style.MirageDialog;
        if (style == MapStyle.HOP || style == MapStyle.STROKE) return R.style.HopDialog;
        return R.style.AnchorDialog;
    }

    static int accentForText(MapStyle style) {
        if (style == MapStyle.HOP) return style.route;
        return style.accent;
    }

    static AlertDialog showStyled(AlertDialog dialog, MapStyle style) {
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            Context c = dialog.getContext();
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(style.surface);
            bg.setCornerRadius(dp(c, 22));
            float strokeDp = (style == MapStyle.HOP || style == MapStyle.STROKE) ? 2.0f : 1.1f;
            bg.setStroke(Math.max(1, dp(c, strokeDp)), style.surfaceBorder);
            w.setBackgroundDrawable(bg);
            int screenW = c.getResources().getDisplayMetrics().widthPixels;
            int maxW = dp(c, 420);
            if (screenW > dp(c, 452)) {
                w.setLayout(maxW, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        }
        ListView list = dialog.getListView();
        if (list != null) {
            list.setDivider(null);
            list.setDividerHeight(0);
            int pad = dp(dialog.getContext(), 10);
            list.setPadding(pad, dp(dialog.getContext(), 4), pad, dp(dialog.getContext(), 8));
            list.setClipToPadding(false);
            list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        }
        int btnColor = accentForText(style);
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
            Button b = dialog.getButton(which);
            if (b != null) {
                b.setAllCaps(false);
                b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                b.setTextColor(which == AlertDialog.BUTTON_NEGATIVE ? style.muted : btnColor);
            }
        }
        return dialog;
    }

    static View header(Context c, MapStyle style, String title, String subtitle, boolean live) {
        LinearLayout root = box(c, true);
        LinearLayout top = box(c, false);
        top.setPadding(dp(c, 20), dp(c, 18), dp(c, 16), dp(c, 12));

        LinearLayout texts = box(c, true);
        texts.setGravity(Gravity.START);
        TextView t = label(c, title, 19, style.ink, true);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        texts.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            LinearLayout subRow = box(c, false);
            subRow.setPadding(0, dp(c, 5), 0, 0);
            if (live) {
                View dot = new View(c);
                dot.setBackground(bg(c, style.dark ? style.accent : 0xff16a34a, 4));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(c, 7), dp(c, 7));
                dlp.rightMargin = dp(c, 6);
                subRow.addView(dot, dlp);
            }
            TextView sub = label(c, subtitle, 12, style.muted, true);
            subRow.addView(sub);
            texts.addView(subRow);
        }

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        top.addView(texts, tlp);

        // Theme color signature badge on the right of the header
        View swatch = new View(c);
        swatch.setBackground(new ThemeSwatchDrawable(c, style, true));
        top.addView(swatch, new LinearLayout.LayoutParams(dp(c, 32), dp(c, 22)));

        root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(c);
        divider.setBackgroundColor(withAlpha(style.surfaceBorder, style.dark ? 0xaa : 0x55));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1)));
        hlp.leftMargin = dp(c, 16);
        hlp.rightMargin = dp(c, 16);
        root.addView(divider, hlp);
        return root;
    }

    static ArrayAdapter<Row> menuAdapter(Context c, MapStyle style, List<Row> rows) {
        int ripple = style.dark ? 0x22ffffff : 0x16000000;
        int iconTint = accentForText(style);
        int badgeBg = withAlpha(iconTint, style.dark ? 0x28 : 0x1a);
        int chipBg = withAlpha(style.ink, style.dark ? 0x1c : 0x0e);
        return new ArrayAdapter<Row>(c, 0, rows) {
            @Override public View getView(int position, View reuse, ViewGroup parent) {
                Row item = getItem(position);
                boolean isStar = item.icon == Icon.STAR;
                int rowTint = isStar ? (style.dark ? 0xfffbbf24 : 0xffd97706) : iconTint;
                int rowBadgeBg = isStar ? withAlpha(0xfff59e0b, style.dark ? 0x30 : 0x22) : badgeBg;

                LinearLayout wrap = box(c, false);
                wrap.setPadding(dp(c, 10), dp(c, 9), dp(c, 10), dp(c, 9));
                wrap.setMinimumHeight(dp(c, 52));
                GradientDrawable mask = bg(c, 0xffffffff, 13);
                if (isStar) {
                    GradientDrawable starBg = bg(c, withAlpha(0xfff59e0b, style.dark ? 0x1a : 0x14), 13);
                    starBg.setStroke(Math.max(1, dp(c, 1.0f)), withAlpha(0xfff59e0b, style.dark ? 0x55 : 0x44));
                    wrap.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), starBg, mask));
                } else {
                    wrap.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), null, mask));
                }

                // Left vector icon badge
                View iconView = new View(c);
                iconView.setBackground(new VectorIconBadge(c, item.icon, rowBadgeBg, rowTint));
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(c, 34), dp(c, 34));
                ilp.rightMargin = dp(c, 12);
                wrap.addView(iconView, ilp);

                // Middle title + optional hint
                LinearLayout col = box(c, true);
                col.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                TextView titleView = label(c, item.title, 15, style.ink, true);
                titleView.setSingleLine(true);
                titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(titleView);
                if (item.hint != null && !item.hint.isEmpty()) {
                    TextView hintView = label(c, item.hint, 12, style.muted, false);
                    hintView.setPadding(0, dp(c, 2), 0, 0);
                    hintView.setSingleLine(true);
                    hintView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    col.addView(hintView);
                }
                wrap.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                // Right value pill chip
                if (item.value != null && !item.value.isEmpty()) {
                    TextView chip = label(c, item.value, 12, isStar ? rowTint : (style.dark ? style.accent : style.ink), true);
                    chip.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
                    chip.setBackground(bg(c, isStar ? rowBadgeBg : chipBg, 9));
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    clp.leftMargin = dp(c, 8);
                    wrap.addView(chip, clp);
                }

                // Subtle chevron
                TextView chev = label(c, "›", 18, style.muted, false);
                LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                al.leftMargin = dp(c, 6);
                wrap.addView(chev, al);
                return wrap;
            }
        };
    }

    static ArrayAdapter<String> themeAdapter(Context c, MapStyle current, MapStyle[] choices) {
        String[] names = new String[choices.length];
        for (int i = 0; i < choices.length; i++) names[i] = choices[i].label;
        int ripple = current.dark ? 0x22ffffff : 0x16000000;
        return new ArrayAdapter<String>(c, 0, names) {
            @Override public View getView(int position, View reuse, ViewGroup parent) {
                MapStyle choice = choices[position];
                boolean selected = choice == current;

                LinearLayout row = box(c, false);
                row.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
                row.setMinimumHeight(dp(c, 58));

                GradientDrawable cardBg = bg(c, selected
                        ? withAlpha(accentForText(current), current.dark ? 0x22 : 0x14)
                        : Color.TRANSPARENT, 14);
                if (selected) {
                    cardBg.setStroke(Math.max(1, dp(c, 1.4f)), accentForText(current));
                }
                row.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), cardBg, bg(c, 0xffffffff, 14)));

                // Mini 3-layer map preview swatch
                View preview = new View(c);
                preview.setBackground(new ThemeSwatchDrawable(c, choice, false));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(c, 48), dp(c, 34));
                plp.rightMargin = dp(c, 13);
                row.addView(preview, plp);

                // English name + Russian descriptor + Dark badge
                LinearLayout col = box(c, true);
                col.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);

                LinearLayout nameRow = box(c, false);
                TextView title = label(c, choice.label, 15, current.ink, true);
                title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                nameRow.addView(title);
                if (choice.dark) {
                    TextView tag = label(c, "OLED", 10, 0xff00e5b0, true);
                    tag.setPadding(dp(c, 6), dp(c, 2), dp(c, 6), dp(c, 2));
                    tag.setBackground(bg(c, 0xff0d1117, 6));
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tlp.leftMargin = dp(c, 7);
                    nameRow.addView(tag, tlp);
                }
                col.addView(nameRow);

                TextView sub = label(c, choice.subtitle(c), 12, current.muted, false);
                sub.setPadding(0, dp(c, 2), 0, 0);
                col.addView(sub);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                // Check radio indicator
                View radio = new View(c);
                radio.setBackground(new RadioBadge(c, selected, accentForText(current), current.surfaceBorder,
                        current.dark ? 0xff071a15 : 0xffffffff));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22));
                rlp.leftMargin = dp(c, 8);
                row.addView(radio, rlp);

                return row;
            }
        };
    }

    static ArrayAdapter<Choice> choiceAdapter(Context c, MapStyle style, Choice[] choices, int selectedIndex) {
        int ripple = style.dark ? 0x22ffffff : 0x16000000;
        int accent = accentForText(style);
        return new ArrayAdapter<Choice>(c, 0, choices) {
            @Override public View getView(int position, View reuse, ViewGroup parent) {
                Choice item = getItem(position);
                boolean selected = position == selectedIndex;

                LinearLayout row = box(c, false);
                row.setPadding(dp(c, 14), dp(c, 11), dp(c, 14), dp(c, 11));
                row.setMinimumHeight(dp(c, 54));

                GradientDrawable cardBg = bg(c, selected
                        ? withAlpha(accent, style.dark ? 0x22 : 0x14)
                        : Color.TRANSPARENT, 14);
                if (selected) cardBg.setStroke(Math.max(1, dp(c, 1.3f)), accent);
                row.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), cardBg, bg(c, 0xffffffff, 14)));

                LinearLayout col = box(c, true);
                col.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                TextView title = label(c, item.title, 15, style.ink, true);
                col.addView(title);
                if (item.subtitle != null && !item.subtitle.isEmpty()) {
                    TextView sub = label(c, item.subtitle, 12, style.muted, false);
                    sub.setPadding(0, dp(c, 2), 0, 0);
                    col.addView(sub);
                }
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (selectedIndex >= 0) {
                    View radio = new View(c);
                    radio.setBackground(new RadioBadge(c, selected, accent, style.surfaceBorder,
                            style.dark ? 0xff071a15 : 0xffffffff));
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22));
                    rlp.leftMargin = dp(c, 8);
                    row.addView(radio, rlp);
                }
                return row;
            }
        };
    }

    static int withAlpha(int color, int alpha) {
        return ((alpha & 0xff) << 24) | (color & 0x00ffffff);
    }

    /** Mini vector map card previewing paper, park, river, and pin accent of a MapStyle. */
    private static final class ThemeSwatchDrawable extends Drawable {
        private final float d;
        private final MapStyle theme;
        private final boolean compact;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF box = new RectF();

        ThemeSwatchDrawable(Context c, MapStyle theme, boolean compact) {
            this.d = c.getResources().getDisplayMetrics().density;
            this.theme = theme;
            this.compact = compact;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width(), h = b.height(), r = (compact ? 7 : 9) * d;
            box.set(b.left, b.top, b.right, b.bottom);
            canvas.save();
            clip.reset();
            clip.addRoundRect(box, r, r, Path.Direction.CW);
            canvas.clipPath(clip);

            // Paper base
            p.setStyle(Paint.Style.FILL);
            p.setColor(theme.paper);
            canvas.drawRect(box, p);

            // Park corner
            p.setColor(theme.park);
            canvas.drawRect(b.left, b.top, b.left + w * 0.44f, b.top + h * 0.56f, p);

            // River ribbon
            p.setColor(theme.water);
            Path river = new Path();
            river.moveTo(b.left, b.bottom - h * 0.22f);
            river.lineTo(b.right, b.bottom - h * 0.46f);
            river.lineTo(b.right, b.bottom);
            river.lineTo(b.left, b.bottom);
            river.close();
            canvas.drawPath(river, p);

            // Road line
            p.setColor(theme.dark ? 0xff283548 : 0xffffffff);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth((compact ? 2.0f : 2.6f) * d);
            canvas.drawLine(b.left + w * 0.42f, b.top, b.left + w * 0.55f, b.bottom, p);

            // Pin dot
            float px = b.left + w * 0.66f, py = b.top + h * 0.42f;
            float pr = (compact ? 4.2f : 5.6f) * d;
            p.setStyle(Paint.Style.FILL);
            p.setColor(theme.dark ? 0xff0d1117 : 0xffffffff);
            canvas.drawCircle(px, py, pr + 1.4f * d, p);
            p.setColor(theme.accent);
            canvas.drawCircle(px, py, pr, p);

            canvas.restore();

            // Outer border
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * d);
            p.setColor(theme.dark ? 0xff32455c : withAlpha(theme.ink, 0x33));
            RectF stroke = new RectF(b.left + 0.6f * d, b.top + 0.6f * d, b.right - 0.6f * d, b.bottom - 0.6f * d);
            canvas.drawRoundRect(stroke, r, r, p);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class RadioBadge extends Drawable {
        private final float d;
        private final boolean checked;
        private final int fill, border, tick;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        RadioBadge(Context c, boolean checked, int fill, int border, int tick) {
            this.d = c.getResources().getDisplayMetrics().density;
            this.checked = checked;
            this.fill = fill;
            this.border = border;
            this.tick = tick;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            float r = Math.min(b.width(), b.height()) * 0.46f;
            if (checked) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(fill);
                canvas.drawCircle(cx, cy, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(tick);
                p.setStrokeWidth(2.0f * d);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                Path check = new Path();
                check.moveTo(cx - r * 0.42f, cy + r * 0.02f);
                check.lineTo(cx - r * 0.10f, cy + r * 0.34f);
                check.lineTo(cx + r * 0.45f, cy - r * 0.28f);
                canvas.drawPath(check, p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f * d);
                p.setColor(border);
                canvas.drawCircle(cx, cy, r - 0.8f * d, p);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Crisp 2dp-stroke geometric icons drawn natively for every settings row. */
    private static final class VectorIconBadge extends Drawable {
        private final float d;
        private final Icon icon;
        private final int bg, fg;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        VectorIconBadge(Context c, Icon icon, int bg, int fg) {
            this.d = c.getResources().getDisplayMetrics().density;
            this.icon = icon;
            this.bg = bg;
            this.fg = fg;
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            RectF r = new RectF(b);
            p.setStyle(Paint.Style.FILL);
            p.setColor(bg);
            c.drawRoundRect(r, 10 * d, 10 * d, p);

            float cx = b.exactCenterX(), cy = b.exactCenterY(), u = Math.min(b.width(), b.height()) / 24f;
            p.setStyle(Paint.Style.STROKE);
            p.setColor(fg);
            p.setStrokeWidth(1.75f * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);

            Path path = new Path();
            switch (icon) {
                case METHOD:
                    c.drawCircle(cx, cy, 2.2f * u, p);
                    c.drawArc(cx - 5.5f * u, cy - 5.5f * u, cx + 5.5f * u, cy + 5.5f * u, -45, 90, false, p);
                    c.drawArc(cx - 5.5f * u, cy - 5.5f * u, cx + 5.5f * u, cy + 5.5f * u, 135, 90, false, p);
                    break;
                case THEME:
                    c.drawCircle(cx - 2.3f * u, cy - 1.5f * u, 3.2f * u, p);
                    c.drawCircle(cx + 2.5f * u, cy - 1.2f * u, 3.2f * u, p);
                    c.drawCircle(cx, cy + 2.8f * u, 3.2f * u, p);
                    break;
                case LANGUAGE:
                    c.drawCircle(cx, cy, 5.8f * u, p);
                    c.drawOval(cx - 2.8f * u, cy - 5.8f * u, cx + 2.8f * u, cy + 5.8f * u, p);
                    c.drawLine(cx - 5.6f * u, cy, cx + 5.6f * u, cy, p);
                    break;
                case INTERVAL:
                    c.drawCircle(cx, cy, 5.6f * u, p);
                    c.drawLine(cx, cy - 3.4f * u, cx, cy, p);
                    c.drawLine(cx, cy, cx + 2.8f * u, cy + 1.8f * u, p);
                    break;
                case ROUTE:
                    c.drawCircle(cx - 4.5f * u, cy + 4 * u, 1.8f * u, p);
                    c.drawCircle(cx + 4.5f * u, cy - 4 * u, 1.8f * u, p);
                    path.moveTo(cx - 2.8f * u, cy + 3.2f * u);
                    path.cubicTo(cx + 3 * u, cy + 3.2f * u, cx - 3 * u, cy - 3.2f * u, cx + 2.8f * u, cy - 3.2f * u);
                    c.drawPath(path, p);
                    break;
                case POINT:
                    c.drawCircle(cx, cy - 1.5f * u, 3.2f * u, p);
                    path.moveTo(cx - 4.5f * u, cy - 1 * u);
                    path.quadTo(cx, cy + 7.5f * u, cx + 4.5f * u, cy - 1 * u);
                    c.drawPath(path, p);
                    break;
                case ADD:
                    c.drawLine(cx, cy - 5 * u, cx, cy + 5 * u, p);
                    c.drawLine(cx - 5 * u, cy, cx + 5 * u, cy, p);
                    break;
                case UNDO:
                    path.moveTo(cx - 4.5f * u, cy - 1.5f * u);
                    path.lineTo(cx - 1.5f * u, cy - 4.5f * u);
                    path.moveTo(cx - 4.5f * u, cy - 1.5f * u);
                    path.lineTo(cx - 1.5f * u, cy + 1.5f * u);
                    c.drawPath(path, p);
                    c.drawArc(cx - 4 * u, cy - 1.5f * u, cx + 5 * u, cy + 5.5f * u, -90, 180, false, p);
                    break;
                case SPEED:
                    c.drawArc(cx - 6 * u, cy - 5 * u, cx + 6 * u, cy + 7 * u, 180, 180, false, p);
                    c.drawLine(cx, cy + 2 * u, cx + 3.5f * u, cy - 2 * u, p);
                    break;
                case PLAY:
                    path.moveTo(cx - 3 * u, cy - 4.5f * u);
                    path.lineTo(cx + 5 * u, cy);
                    path.lineTo(cx - 3 * u, cy + 4.5f * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                case PAUSE:
                    c.drawLine(cx - 2.5f * u, cy - 4.5f * u, cx - 2.5f * u, cy + 4.5f * u, p);
                    c.drawLine(cx + 2.5f * u, cy - 4.5f * u, cx + 2.5f * u, cy + 4.5f * u, p);
                    break;
                case OPTIONS:
                    c.drawLine(cx - 5.5f * u, cy - 3.2f * u, cx + 5.5f * u, cy - 3.2f * u, p);
                    c.drawLine(cx - 5.5f * u, cy + 3.2f * u, cx + 5.5f * u, cy + 3.2f * u, p);
                    c.drawCircle(cx - 1.5f * u, cy - 3.2f * u, 1.6f * u, p);
                    c.drawCircle(cx + 2.0f * u, cy + 3.2f * u, 1.6f * u, p);
                    break;
                case COORDS:
                    c.drawCircle(cx, cy, 4.2f * u, p);
                    c.drawLine(cx, cy - 6.8f * u, cx, cy - 4.2f * u, p);
                    c.drawLine(cx, cy + 4.2f * u, cx, cy + 6.8f * u, p);
                    c.drawLine(cx - 6.8f * u, cy, cx - 4.2f * u, cy, p);
                    c.drawLine(cx + 4.2f * u, cy, cx + 6.8f * u, cy, p);
                    break;
                case FAVORITE:
                    for (int i = 0; i < 10; i++) {
                        double a = Math.toRadians(i * 36 - 90);
                        float rad = (i % 2 == 0 ? 6.0f : 2.7f) * u;
                        float x = cx + (float) (Math.cos(a) * rad);
                        float y = cy + (float) (Math.sin(a) * rad);
                        if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                    path.close();
                    c.drawPath(path, p);
                    break;
                case CENTER:
                    c.drawCircle(cx, cy, 5.2f * u, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(cx, cy, 2.0f * u, p);
                    break;
                case ZOOM:
                    c.drawCircle(cx - 1.2f * u, cy - 1.2f * u, 4.3f * u, p);
                    c.drawLine(cx + 2.0f * u, cy + 2.0f * u, cx + 5.5f * u, cy + 5.5f * u, p);
                    break;
                case CHECK:
                    path.moveTo(cx - 4.5f * u, cy + 0.3f * u);
                    path.lineTo(cx - 1.2f * u, cy + 3.8f * u);
                    path.lineTo(cx + 5.0f * u, cy - 3.5f * u);
                    c.drawPath(path, p);
                    break;
                case APP:
                    c.drawRoundRect(cx - 5 * u, cy - 5 * u, cx + 5 * u, cy + 5 * u, 2.2f * u, 2.2f * u, p);
                    c.drawLine(cx - 2 * u, cy, cx + 2 * u, cy, p);
                    break;
                case STAR:
                    for (int i = 0; i < 10; i++) {
                        double a = Math.toRadians(i * 36 - 90);
                        float rad = (i % 2 == 0 ? 6.2f : 2.8f) * u;
                        float x = cx + (float) (Math.cos(a) * rad);
                        float y = cy + (float) (Math.sin(a) * rad);
                        if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                    path.close();
                    p.setStyle(Paint.Style.FILL);
                    c.drawPath(path, p);
                    break;
                case HELP:
                default:
                    c.drawCircle(cx, cy, 5.8f * u, p);
                    c.drawLine(cx, cy - 0.5f * u, cx, cy + 2.5f * u, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(cx, cy - 3.0f * u, 1.0f * u, p);
                    break;
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
