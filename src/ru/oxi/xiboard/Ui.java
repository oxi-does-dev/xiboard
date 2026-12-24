package ru.oxi.xiboard;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Элементы интерфейса: карточки, кнопки, переключатели, диалог. */
final class Ui {

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    static Typeface regular(Context c) {
        return c.getResources().getFont(R.font.serif_regular);
    }

    static Typeface semibold(Context c) {
        return c.getResources().getFont(R.font.serif_semibold);
    }

    static TextView text(Context c, CharSequence s, float sp, int color,
                         boolean bold) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(bold ? semibold(c) : regular(c));
        tv.setIncludeFontPadding(false);
        return tv;
    }

    /** Векторная иконка слева от текста вместо эмодзи. */
    static void iconLeft(Context c, TextView tv, int res, int color,
                         float sizeDp, float gapDp) {
        try {
            Drawable d = c.getDrawable(res);
            if (d == null) return;
            d = d.mutate();
            d.setTint(color);
            int px = dp(c, sizeDp);
            d.setBounds(0, 0, px, px);
            tv.setCompoundDrawablesRelative(d, null, null, null);
            tv.setCompoundDrawablePadding(dp(c, gapDp));
        } catch (Throwable ignored) {
        }
    }

    static GradientDrawable rounded(Context c, int fill, int stroke,
                                    float radiusDp, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(0); // OxiEcosystem: No-round (radiusDp ignored)
        if (stroke != Color.TRANSPARENT) {
            d.setStroke(Math.max(1, dp(c, strokeDp)), stroke);
        }
        return d;
    }

    static GradientDrawable circle(Context c, int fill, int stroke, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        if (stroke != Color.TRANSPARENT) {
            d.setStroke(Math.max(1, dp(c, strokeDp)), stroke);
        }
        return d;
    }

    static LinearLayout card(Context c, Theme t) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        box.setBackground(rounded(c, t.key, t.border, 3, 1));
        return box;
    }

    static LinearLayout row(Context c) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    static View spacer(Context c, float dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dp)));
        return v;
    }

    static TextView sectionTitle(Context c, String s, Theme t) {
        TextView tv = text(c, s == null ? "" : s.toUpperCase(java.util.Locale.ROOT),
                10, t.muted, true);
        tv.setLetterSpacing(0.1f);
        tv.setPadding(0, 0, 0, dp(c, 8));
        return tv;
    }

    static TextView label(Context c, String s, Theme t) {
        TextView tv = text(c, s, 11, t.muted, false);
        tv.setLetterSpacing(0.06f);
        tv.setPadding(0, dp(c, 12), 0, dp(c, 4));
        return tv;
    }

    static TextView pill(Context c, String s, Theme t, boolean filled) {
        TextView tv = text(c, s, 13, filled ? t.accentText() : t.accent, true);
        tv.setGravity(Gravity.CENTER);
        tv.setLetterSpacing(0.03f);
        tv.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        tv.setBackground(rounded(c, filled ? t.accentFill() : Color.TRANSPARENT,
                filled ? t.accentStroke() : t.accent, 3, 1));
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    static LinearLayout switchRow(Context c, String title, String subtitle,
                                  boolean checked, Theme t,
                                  CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout r = row(c);
        r.setPadding(0, dp(c, 7), 0, dp(c, 7));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(c, title, 14, t.text, false);
        texts.addView(name);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(c, subtitle, 11, t.muted, false);
            sub.setPadding(0, dp(c, 2), 0, 0);
            texts.addView(sub);
        }
        r.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(c);
        sw.setChecked(checked);
        sw.setShowText(false);
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states,
                new int[]{t.accent, t.muted}));
        sw.setTrackTintList(new ColorStateList(states,
                new int[]{Theme.withAlpha(t.accent, 0x66), t.border}));
        sw.setOnCheckedChangeListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(c, 12);
        r.addView(sw, lp);
        return r;
    }

    static void toast(Context c, String message) {
        TextView tv = text(c, message, 14, 0xFFFFFFFF, false);
        tv.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        tv.setBackground(rounded(c, 0xF21A1A1A, 0x33FFFFFF, 3, 1));
        Toast toast = new Toast(c);
        toast.setView(tv);
        toast.setDuration(Toast.LENGTH_SHORT);
        toast.setGravity(Gravity.BOTTOM, 0, dp(c, 90));
        toast.show();
    }

    static void confirm(final Activity a, Theme t, String title, String message,
                        String positive, final Runnable yes) {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(a, 18), dp(a, 18), dp(a, 18), dp(a, 14));
        box.setBackground(rounded(a, t.key, t.border, 3, 1));

        TextView h = text(a, title, 20, t.text, true);
        box.addView(h);
        TextView m = text(a, message, 13, t.muted, false);
        m.setPadding(0, dp(a, 10), 0, dp(a, 16));
        m.setLineSpacing(dp(a, 3), 1f);
        box.addView(m);

        LinearLayout buttons = row(a);
        buttons.setGravity(Gravity.END);
        TextView cancel = pill(a, "Отмена", t, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
            }
        });
        TextView ok = pill(a, positive, t, true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                yes.run();
            }
        });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = dp(a, 8);
        buttons.addView(cancel);
        buttons.addView(ok, gap);
        box.addView(buttons);

        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.6f);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        if (w != null) {
            int width = a.getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.round(width * 0.90f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
