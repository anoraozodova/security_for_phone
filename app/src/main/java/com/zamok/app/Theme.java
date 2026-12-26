package com.zamok.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.Switch;

/** Цветовые темы. Все пары цветов проверены на контраст не ниже 4.5:1 для текста. */
final class Theme {
    final String name;
    final int bg, surface, accent, onAccent, text, dim, error, swatchA, swatchB;
    final boolean dark;

    private Theme(String name, boolean dark, int bg, int surface, int accent, int onAccent,
                  int text, int dim, int error, int swatchA, int swatchB) {
        this.name = name; this.dark = dark; this.bg = bg; this.surface = surface; this.accent = accent;
        this.onAccent = onAccent; this.text = text; this.dim = dim; this.error = error;
        this.swatchA = swatchA; this.swatchB = swatchB;
    }

    static final Theme[] ALL = {
            new Theme("Луг", false, 0xFFFBF5DC, 0xFFF3EAC2, 0xFF3E7B58, 0xFFFBF5DC, 0xFF2B3A2F, 0xFF6B7462, 0xFFA9472F, 0xFF3E7B58, 0xFFFBF5DC),
            new Theme("Гуава", false, 0xFFF2F0D6, 0xFFE3DFA8, 0xFF8A4F34, 0xFFFBF3E6, 0xFF3B2A21, 0xFF6A604A, 0xFFA3392E, 0xFFAA6D51, 0xFFB9B560),
            new Theme("Томат", false, 0xFFF8EBC0, 0xFFF0D98C, 0xFFA8352B, 0xFFFFF6DC, 0xFF3D2420, 0xFF6E5A3E, 0xFF8F2A21, 0xFFC9483C, 0xFFF0D98C),
            new Theme("Бассейн", false, 0xFFEEF6F7, 0xFFCFE4EB, 0xFF2A6577, 0xFFFFF8E1, 0xFF1F3640, 0xFF4F6973, 0xFFA8352B, 0xFF76AFC0, 0xFFF0D98C),
            new Theme("Пудра", false, 0xFFFBEDEB, 0xFFF3D3CF, 0xFF56352D, 0xFFFBEDEB, 0xFF3A231D, 0xFF75564E, 0xFFA3392E, 0xFFF3D3CF, 0xFF56352D),
            new Theme("Фондан", true, 0xFF2E1E1A, 0xFF45302A, 0xFFF2C4BE, 0xFF3A231D, 0xFFF7E6E2, 0xFFC7AAA3, 0xFFFF9A85, 0xFF56352D, 0xFFF2C4BE),
    };

    static Theme current(Context c) {
        int i = new Prefs(c).theme();
        return ALL[i >= 0 && i < ALL.length ? i : 0];
    }

    /** Фон окна и цвет значков в строке состояния и панели навигации. */
    @SuppressWarnings("deprecation")
    void applyWindow(Activity a) {
        Window w = a.getWindow();
        View decor = w.getDecorView(); // создаёт окно заранее, иначе getInsetsController() может вернуть null
        w.setBackgroundDrawable(new ColorDrawable(bg));
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        // Одинаково на всех версиях: рисуем под системными панелями, отступы добавляет fitSystemBars.
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController ic = w.getInsetsController();
            if (ic != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ic.setSystemBarsAppearance(dark ? 0 : light, light);
            }
        } else {
            int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int layout = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            int v = decor.getSystemUiVisibility() | layout;
            decor.setSystemUiVisibility(dark ? v & ~f : v | f);
        }
    }

    /**
     * На Android 15 приложение всегда рисуется под строкой состояния и панелью навигации,
     * поэтому добавляем их высоту к отступам, чтобы ничего не уезжало под системные панели.
     */
    static void fitSystemBars(View v) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener((view, insets) -> {
            int il, it, ir, ib;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets s = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                il = s.left; it = s.top; ir = s.right; ib = s.bottom;
            } else {
                il = insets.getSystemWindowInsetLeft(); it = insets.getSystemWindowInsetTop();
                ir = insets.getSystemWindowInsetRight(); ib = insets.getSystemWindowInsetBottom();
            }
            view.setPadding(l + il, t + it, r + ir, b + ib);
            return insets;
        });
        v.requestApplyInsets();
    }

    Drawable key() {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(surface);
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(accent, 0x33)), g, null);
    }

    Drawable keyPlain() {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(0xFFFFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(accent, 0x33)), null, mask);
    }

    Drawable dot(boolean full, int sizePx, int strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setSize(sizePx, sizePx);
        g.setColor(full ? accent : 0);
        g.setStroke(strokePx, accent);
        return g;
    }

    Drawable rounded(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    Drawable button(float radiusPx) {
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(onAccent, 0x40)), rounded(accent, radiusPx), null);
    }

    void tint(Switch s) {
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(st, new int[]{accent, dark ? dim : 0xFFFFFFFF}));
        s.setTrackTintList(new ColorStateList(st, new int[]{withAlpha(accent, 0x80), withAlpha(dim, 0x66)}));
        s.setTextColor(text);
    }

    static int withAlpha(int color, int alpha) { return (color & 0x00FFFFFF) | (alpha << 24); }

    // ---------- Выбор темы ----------

    interface OnPick { void pick(int index); }

    /** Ряд кружков-образцов; выбранная тема обведена. */
    static LinearLayout picker(Context c, Theme cur, OnPick onPick) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        float d = c.getResources().getDisplayMetrics().density;
        for (int i = 0; i < ALL.length; i++) {
            Theme t = ALL[i];
            View v = new View(c);
            v.setBackground(new Swatch(t.swatchA, t.swatchB, t == cur ? cur.accent : 0, d));
            v.setContentDescription("Тема «" + t.name + "»" + (t == cur ? ", выбрана" : ""));
            v.setFocusable(true);
            final int idx = i;
            v.setOnClickListener(x -> onPick.pick(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(44 * d), Math.round(44 * d));
            lp.rightMargin = Math.round(4 * d);
            row.addView(v, lp);
        }
        return row;
    }

    /** Кружок из двух половинок — цвета палитры темы. */
    private static final class Swatch extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int a, b, ring;
        private final float d;

        Swatch(int a, int b, int ring, float density) { this.a = a; this.b = b; this.ring = ring; this.d = density; }

        @Override public void draw(Canvas c) {
            RectF r = new RectF(getBounds());
            float inset = 7 * d;
            RectF in = new RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset);
            p.setStyle(Paint.Style.FILL);
            p.setColor(a); c.drawArc(in, 90, 180, true, p);
            p.setColor(b); c.drawArc(in, 270, 180, true, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1 * d);
            p.setColor(0x33000000);
            c.drawOval(in, p);
            if (ring != 0) {
                p.setStrokeWidth(2 * d);
                p.setColor(ring);
                c.drawOval(new RectF(r.left + 2.5f * d, r.top + 2.5f * d, r.right - 2.5f * d, r.bottom - 2.5f * d), p);
            }
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
