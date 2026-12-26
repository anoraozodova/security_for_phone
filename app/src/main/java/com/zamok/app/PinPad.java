package com.zamok.app;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.CycleInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Минималистичная клавиатура для ввода 4-значного PIN-кода. */
final class PinPad extends LinearLayout {
    static final int LEN = 4;

    interface Listener {
        void onPin(String pin);
        void onBiometric();
    }

    private final TextView title, hint;
    private final LinearLayout dots;
    private final ImageView bioKey;
    private final StringBuilder pin = new StringBuilder();
    private Listener listener;
    private boolean enabled = true;

    PinPad(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView lock = new ImageView(c);
        lock.setImageResource(R.drawable.ic_lock);
        addView(lock, new LayoutParams(dp(44), dp(44)));

        title = text(c, 22, R.color.text);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        LayoutParams tp = wrap();
        tp.topMargin = dp(20);
        addView(title, tp);

        hint = text(c, 14, R.color.text_dim);
        LayoutParams hp = wrap();
        hp.topMargin = dp(6);
        addView(hint, hp);

        dots = new LinearLayout(c);
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < LEN; i++) {
            View d = new View(c);
            d.setBackgroundResource(R.drawable.dot_empty);
            LayoutParams lp = new LayoutParams(dp(14), dp(14));
            lp.leftMargin = lp.rightMargin = dp(10);
            dots.addView(d, lp);
        }
        LayoutParams dp = wrap();
        dp.topMargin = dp(32);
        dp.bottomMargin = dp(40);
        addView(dots, dp);

        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "bio", "0", "del"};
        ImageView bio = null;
        for (int r = 0; r < 4; r++) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER);
            for (int k = 0; k < 3; k++) {
                String key = keys[r * 3 + k];
                View v;
                if (key.equals("bio") || key.equals("del")) {
                    ImageView iv = new ImageView(c);
                    iv.setScaleType(ImageView.ScaleType.CENTER);
                    iv.setImageResource(key.equals("bio") ? R.drawable.ic_fingerprint : R.drawable.ic_backspace);
                    iv.setBackgroundResource(R.drawable.key_bg_plain);
                    iv.setContentDescription(key.equals("bio") ? "Отпечаток или лицо" : "Стереть");
                    if (key.equals("bio")) bio = iv;
                    v = iv;
                } else {
                    TextView tv = text(c, 28, R.color.green);
                    tv.setText(key);
                    tv.setGravity(Gravity.CENTER);
                    tv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
                    tv.setBackgroundResource(R.drawable.key_bg);
                    v = tv;
                }
                v.setOnClickListener(x -> press(key, x));
                FrameLayout cell = new FrameLayout(c);
                cell.addView(v, new FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER));
                row.addView(cell, new LayoutParams(dp(96), dp(84)));
            }
            addView(row, wrap());
        }
        bioKey = bio;
        setBiometricVisible(false);
    }

    void setListener(Listener l) { listener = l; }

    void setTitle(String t) { title.setText(t); }

    void setHint(String h, boolean error) {
        hint.setText(h);
        hint.setTextColor(getContext().getColor(error ? R.color.error : R.color.text_dim));
    }

    void setBiometricVisible(boolean v) { bioKey.setVisibility(v ? VISIBLE : INVISIBLE); }

    void setInputEnabled(boolean e) { enabled = e; setAlpha(e ? 1f : 0.5f); }

    void clear() { pin.setLength(0); refreshDots(); }

    void shake() {
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        dots.animate().cancel();
        dots.setTranslationX(0);
        dots.animate().translationX(dp(12)).setInterpolator(new CycleInterpolator(3)).setDuration(400)
                .withEndAction(() -> dots.setTranslationX(0)).start();
    }

    private void press(String key, View v) {
        if (key.equals("bio")) { if (listener != null) listener.onBiometric(); return; }
        if (!enabled) return;
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (key.equals("del")) {
            if (pin.length() > 0) pin.deleteCharAt(pin.length() - 1);
        } else if (pin.length() < LEN) {
            pin.append(key);
        }
        refreshDots();
        if (pin.length() == LEN && listener != null) {
            String p = pin.toString();
            postDelayed(() -> listener.onPin(p), 120);
        }
    }

    private void refreshDots() {
        for (int i = 0; i < LEN; i++) {
            dots.getChildAt(i).setBackgroundResource(i < pin.length() ? R.drawable.dot_full : R.drawable.dot_empty);
        }
    }

    private TextView text(Context c, int sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(c.getColor(color));
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private LayoutParams wrap() {
        return new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
