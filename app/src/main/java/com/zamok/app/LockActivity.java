package com.zamok.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.window.OnBackInvokedDispatcher;

/** Экран блокировки, который появляется поверх защищённого приложения. */
public class LockActivity extends Activity {
    static final String EXTRA_PKG = "pkg";

    private PinPad pad;
    private Prefs prefs;
    private String pkg;
    private CancellationSignal bioCancel;
    private boolean pickerOpen;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        build();
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goHome);
        }
        handle(getIntent());
    }

    /** Строит экран в текущей теме. Вызывается заново при смене темы. */
    private void build() {
        h.removeCallbacksAndMessages(null); // таймер паузы заново запустит handle()
        Theme t = Theme.current(this);
        t.applyWindow(this);
        pad = new PinPad(this, t);
        pad.setListener(new PinPad.Listener() {
            @Override public void onPin(String pin) { check(pin); }
            @Override public void onBiometric() { startBio(); }
        });
        FrameLayout root = new FrameLayout(this);
        root.addView(pad, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        // Смена темы прямо на экране блокировки — без PIN-кода, это только внешний вид.
        int d48 = dp(48);
        // Кнопка палитры сверху, кружки тем — отдельной строкой под ней, чтобы влезали и на узких экранах.
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.END);
        LinearLayout picker = Theme.picker(this, t, i -> {
            prefs.setTheme(i);
            String keep = pad.typed();
            build();
            handle(getIntent());
            pad.restore(keep);
        });
        picker.setVisibility(pickerOpen ? View.VISIBLE : View.GONE);
        ImageView palette = new ImageView(this);
        palette.setImageResource(R.drawable.ic_palette);
        palette.setImageTintList(ColorStateList.valueOf(t.accent));
        palette.setScaleType(ImageView.ScaleType.CENTER);
        palette.setBackground(t.keyPlain());
        palette.setContentDescription(pickerOpen ? "Скрыть темы" : "Выбрать тему");
        palette.setOnClickListener(v -> {
            pickerOpen = !pickerOpen;
            picker.setVisibility(pickerOpen ? View.VISIBLE : View.GONE);
            palette.setContentDescription(pickerOpen ? "Скрыть темы" : "Выбрать тему");
        });
        top.addView(palette, new LinearLayout.LayoutParams(d48, d48));
        top.addView(picker);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        tp.topMargin = dp(8);
        tp.rightMargin = dp(8);
        root.addView(top, tp);

        Theme.fitSystemBars(root);
        setContentView(root);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handle(i);
    }

    private void handle(Intent i) {
        pkg = i.getStringExtra(EXTRA_PKG);
        pad.clear();
        pad.setTitle("Введите PIN");
        pad.setHint(appName(pkg), false);
        pad.setBiometricVisible(prefs.biometricEnabled() && Bio.available(this));
        refreshLockout();
    }

    @Override protected void onResume() {
        super.onResume();
        if (prefs.lockoutLeftMs() == 0) startBio();
    }

    @Override protected void onPause() {
        super.onPause();
        if (bioCancel != null) bioCancel.cancel();
        h.removeCallbacksAndMessages(null);
    }

    private void startBio() {
        if (!prefs.biometricEnabled() || !Bio.available(this) || prefs.lockoutLeftMs() > 0) return;
        if (bioCancel != null) bioCancel.cancel();
        bioCancel = Bio.show(this, appName(pkg), this::unlock);
    }

    private void check(String pin) {
        if (prefs.checkPin(pin)) { unlock(); return; }
        pad.clear();
        pad.shake();
        if (!refreshLockout()) pad.setHint("Неверный PIN", true);
    }

    /** @return true, если сейчас действует пауза после неверных попыток. */
    private boolean refreshLockout() {
        long left = prefs.lockoutLeftMs();
        if (left <= 0) { pad.setInputEnabled(true); return false; }
        pad.setInputEnabled(false);
        pad.setHint("Слишком много попыток. Подождите " + ((left + 999) / 1000) + " с", true);
        h.postDelayed(() -> {
            if (!refreshLockout()) pad.setHint(appName(pkg), false);
        }, 1000);
        return true;
    }

    private void unlock() {
        AppLockService.unlockedPkg = pkg;
        prefs.resetFails();
        finish();
        overridePendingTransition(0, 0);
    }

    private void goHome() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { goHome(); }

    private String appName(String p) {
        if (p == null) return "";
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString();
        } catch (Exception e) {
            return p;
        }
    }
}
