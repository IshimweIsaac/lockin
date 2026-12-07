package com.isaacishimwe.lockin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Small view helpers. The app has no layout files: every screen is built in code with these. */
public final class Ui {
    public static final int BG = Color.parseColor("#0B0B0B");
    public static final int CARD = Color.parseColor("#161616");
    public static final int LINE = Color.parseColor("#2A2A2A");
    public static final int TEXT = Color.parseColor("#F2F2F2");
    public static final int MUTED = Color.parseColor("#9A9A9A");
    public static final int AMBER = Color.parseColor("#F5A524");
    public static final int RED = Color.parseColor("#FF6B5B");
    public static final int GREEN = Color.parseColor("#5BD18B");

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    /** A scrolling column that keeps clear of the status and navigation bars. */
    public static LinearLayout page(Activity a) {
        ScrollView scroll = new ScrollView(a);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 20);
        col.setPadding(p, p, p, p);
        scroll.addView(col);
        insets(scroll);
        a.setContentView(scroll);
        return col;
    }

    /** Pads a root view by the system bars, since Android 15 draws apps under them. */
    public static void insets(View root) {
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int l, t, r, b;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = i.left; t = i.top; r = i.right; b = i.bottom;
            } else {
                l = in.getSystemWindowInsetLeft(); t = in.getSystemWindowInsetTop();
                r = in.getSystemWindowInsetRight(); b = in.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return in;
        });
    }

    /** A day button: filled amber when picked, outlined when not, so the difference is obvious. */
    public static android.widget.ToggleButton dayToggle(Context c, String letter, boolean on) {
        android.widget.ToggleButton t = new android.widget.ToggleButton(c);
        t.setText(letter);
        t.setTextOn(letter);
        t.setTextOff(letter);
        t.setAllCaps(false);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setStateListAnimator(null);
        GradientDrawable onBg = new GradientDrawable();
        onBg.setShape(GradientDrawable.OVAL);
        onBg.setColor(AMBER);
        GradientDrawable offBg = new GradientDrawable();
        offBg.setShape(GradientDrawable.OVAL);
        offBg.setColor(CARD);
        offBg.setStroke(dp(c, 1), LINE);
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_checked}, onBg);
        bg.addState(new int[]{}, offBg);
        t.setBackground(bg);
        t.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Color.BLACK, MUTED}));
        t.setChecked(on);
        t.setMinWidth(0);
        t.setMinimumWidth(0);
        t.setMinHeight(0);
        t.setMinimumHeight(0);
        t.setPadding(0, 0, 0, 0);
        return t;
    }

    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    public static TextView title(Context c, CharSequence s) {
        TextView t = text(c, s, 28, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static TextView label(Context c, CharSequence s) {
        TextView t = text(c, s, 13, MUTED);
        t.setAllCaps(true);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, dp(c, 22), 0, dp(c, 8));
        return t;
    }

    public static Button button(Context c, CharSequence s, boolean primary, View.OnClickListener on) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTextColor(primary ? Color.BLACK : TEXT);
        b.setTypeface(primary ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 12));
        g.setColor(primary ? AMBER : CARD);
        if (!primary) g.setStroke(dp(c, 1), LINE);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null));
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        b.setOnClickListener(on);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        b.setLayoutParams(lp);
        return b;
    }

    /** A rounded box. */
    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 14));
        g.setColor(CARD);
        g.setStroke(dp(c, 1), LINE);
        l.setBackground(g);
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        l.setLayoutParams(lp);
        return l;
    }

    public static View gap(Context c, int dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dp)));
        return v;
    }

    public static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    public static void toast(Context c, String s) {
        Toast t = Toast.makeText(c, s, Toast.LENGTH_LONG);
        t.show();
    }

    /** "21:00 today", "07:00 tomorrow", "Sat 12 Dec, 09:00". */
    public static String when(long ms, ZoneId z) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), z);
        LocalDate today = LocalDate.now(z);
        String hm = t.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US));
        if (t.toLocalDate().equals(today)) return hm + " today";
        if (t.toLocalDate().equals(today.plusDays(1))) return hm + " tomorrow";
        return t.format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.US));
    }

    /** "2 h 05 min", "3 days 4 h", "45 s". */
    public static String left(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000, m = s / 60, h = m / 60, d = h / 24;
        if (d > 0) return d + (d == 1 ? " day " : " days ") + (h % 24) + " h";
        if (h > 0) return h + " h " + String.format(Locale.US, "%02d", m % 60) + " min";
        if (m > 0) return m + " min";
        return s + " s";
    }

    public static void center(TextView t) {
        t.setGravity(Gravity.CENTER_HORIZONTAL);
    }
}
