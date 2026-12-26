package com.zamok.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final long RELOCK_MS = 20_000;
    private static final int REQ_ADMIN = 7;
    private static final String[] STORES = {"com.android.vending", "com.sec.android.app.samsungapps",
            "com.xiaomi.mipicks", "com.xiaomi.market"};

    private Prefs prefs;
    private Theme t;
    private boolean authed;
    private long leftAt;
    private String firstPin;
    private CancellationSignal bioCancel;

    private TextView statusText, statusSteps, statusBtn, guardHint;
    private Switch guardSwitch;
    private View statusDot;
    private AppAdapter adapter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        t = Theme.current(this);
        t.applyWindow(this);
        if (!prefs.hasPin()) showSetup(false); else showAuth();
    }

    @Override protected void onStart() {
        super.onStart();
        if (authed && System.currentTimeMillis() - leftAt > RELOCK_MS) {
            authed = false;
            showAuth();
        } else if (authed) {
            refreshStatus();
        }
    }

    @Override protected void onStop() {
        super.onStop();
        leftAt = System.currentTimeMillis();
        if (bioCancel != null) bioCancel.cancel();
    }

    // ---------- Создание / смена PIN ----------

    private void showSetup(boolean change) {
        firstPin = null;
        PinPad pad = new PinPad(this, t);
        pad.setTitle(change ? "Новый PIN" : "Придумайте PIN");
        pad.setHint("4 цифры", false);
        pad.setListener(new PinPad.Listener() {
            @Override public void onPin(String pin) {
                if (firstPin == null) {
                    firstPin = pin;
                    pad.clear();
                    pad.setTitle("Повторите PIN");
                    pad.setHint("Ещё раз те же 4 цифры", false);
                } else if (firstPin.equals(pin)) {
                    prefs.setPin(pin);
                    authed = true;
                    showMain();
                } else {
                    firstPin = null;
                    pad.clear();
                    pad.shake();
                    pad.setTitle(change ? "Новый PIN" : "Придумайте PIN");
                    pad.setHint("PIN не совпал, попробуйте снова", true);
                }
            }
            @Override public void onBiometric() { }
        });
        setCentered(pad);
    }

    // ---------- Вход ----------

    private void showAuth() {
        PinPad pad = new PinPad(this, t);
        pad.setTitle("Введите PIN");
        pad.setHint("", false);
        boolean bio = prefs.biometricEnabled() && Bio.available(this);
        pad.setBiometricVisible(bio);
        pad.setListener(new PinPad.Listener() {
            @Override public void onPin(String pin) {
                if (prefs.checkPin(pin)) {
                    authed = true;
                    showMain();
                } else {
                    pad.clear();
                    pad.shake();
                    if (!showLockout(pad)) pad.setHint("Неверный PIN", true);
                }
            }
            @Override public void onBiometric() { startBio(); }
        });
        setCentered(pad);
        showLockout(pad);
        if (bio) pad.post(this::startBio);
    }

    /** Блокирует клавиатуру на время паузы после неверных попыток. @return true, если пауза идёт. */
    private boolean showLockout(PinPad pad) {
        long left = prefs.lockoutLeftMs();
        if (left <= 0) { pad.setInputEnabled(true); return false; }
        pad.setInputEnabled(false);
        pad.setHint("Слишком много попыток. Подождите " + ((left + 999) / 1000) + " с", true);
        pad.postDelayed(() -> { if (!showLockout(pad)) pad.setHint("", false); }, 1000);
        return true;
    }

    private void startBio() {
        if (bioCancel != null) bioCancel.cancel();
        bioCancel = Bio.show(this, null, () -> { authed = true; prefs.resetFails(); showMain(); });
    }

    private void setCentered(View v) {
        FrameLayout root = new FrameLayout(this);
        root.addView(v, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        Theme.fitSystemBars(root);
        setContentView(root);
    }

    // ---------- Главный экран ----------

    private void showMain() {
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setClipToPadding(false);
        list.setPadding(dp(20), dp(28), dp(20), dp(28));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(32);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        title.setTextColor(t.text);
        head.addView(title);

        // Статус защиты
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(t.rounded(t.surface, dp(18)));
        card.setPadding(dp(18), dp(16), dp(16), dp(16));
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusDot = new View(this);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(10), dp(10));
        dl.rightMargin = dp(12);
        statusRow.addView(statusDot, dl);
        statusText = new TextView(this);
        statusText.setTextSize(16);
        statusText.setTextColor(t.text);
        statusRow.addView(statusText, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(statusRow);
        // Android не даёт приложению включить службу специальных возможностей самому: только вручную.
        statusSteps = new TextView(this);
        statusSteps.setText("Android разрешает включить это только вручную. В открывшемся окне: "
                + "Установленные приложения → Замок → включить. Если переключатель серый — "
                + "Настройки → Приложения → Замок → ⋮ → «Разрешить ограниченные настройки».");
        statusSteps.setTextSize(13);
        statusSteps.setTextColor(t.dim);
        statusSteps.setLineSpacing(0, 1.15f);
        statusSteps.setPadding(0, dp(10), 0, dp(12));
        card.addView(statusSteps);
        statusBtn = new TextView(this);
        statusBtn.setText("Открыть специальные возможности");
        statusBtn.setTextColor(t.onAccent);
        statusBtn.setTextSize(15);
        statusBtn.setGravity(Gravity.CENTER);
        statusBtn.setBackground(t.button(dp(24)));
        statusBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        statusBtn.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        card.addView(statusBtn, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = dp(20);
        head.addView(card, cl);
        if (isXiaomi()) head.addView(xiaomiCard(), cl2());

        // Настройки
        if (Bio.available(this)) {
            Switch sw = new Switch(this);
            sw.setText("Отпечаток или лицо");
            sw.setTextSize(16);
            t.tint(sw);
            sw.setChecked(prefs.biometricEnabled());
            sw.setOnCheckedChangeListener((x, on) -> prefs.setBiometricEnabled(on));
            sw.setPadding(dp(4), dp(18), dp(4), dp(10));
            head.addView(sw);
        }
        guardSwitch = new Switch(this);
        guardSwitch.setText("Защита от удаления");
        guardSwitch.setTextSize(16);
        t.tint(guardSwitch);
        guardSwitch.setChecked(prefs.guardEnabled());
        guardSwitch.setPadding(dp(4), dp(14), dp(4), dp(2));
        guardSwitch.setOnCheckedChangeListener((x, on) -> setGuard(on));
        head.addView(guardSwitch);
        guardHint = new TextView(this);
        guardHint.setTextSize(13);
        guardHint.setTextColor(t.dim);
        guardHint.setPadding(dp(4), 0, dp(64), dp(6));
        head.addView(guardHint);

        TextView themeLabel = new TextView(this);
        themeLabel.setText("Тема");
        themeLabel.setTextSize(16);
        themeLabel.setTextColor(t.text);
        themeLabel.setPadding(dp(4), dp(16), dp(4), dp(6));
        head.addView(themeLabel);
        head.addView(Theme.picker(this, t, this::pickTheme));

        TextView change = new TextView(this);
        change.setText("Сменить PIN");
        change.setTextSize(16);
        change.setTextColor(t.accent);
        change.setPadding(dp(4), dp(14), dp(4), dp(14));
        change.setOnClickListener(v -> showSetup(true));
        head.addView(change);

        TextView section = new TextView(this);
        section.setText("ПРИЛОЖЕНИЯ");
        section.setTextSize(12);
        section.setLetterSpacing(0.12f);
        section.setTextColor(t.dim);
        section.setPadding(dp(4), dp(18), dp(4), dp(8));
        head.addView(section);

        list.addHeaderView(head, null, false);
        Theme.fitSystemBars(list);
        adapter = new AppAdapter();
        list.setAdapter(adapter);
        setContentView(list);
        refreshStatus();
        new Thread(this::loadApps).start();
    }

    // ---------- Xiaomi ----------

    private static boolean isXiaomi() {
        String m = android.os.Build.MANUFACTURER.toLowerCase(java.util.Locale.ROOT);
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco");
    }

    private LinearLayout.LayoutParams cl2() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(12);
        return p;
    }

    /**
     * На Xiaomi (MIUI / HyperOS) приложению по умолчанию запрещено показывать окна из фона
     * и запускаться само, поэтому экран PIN не появлялся бы. Даём кнопки прямо на нужные экраны.
     */
    private View xiaomiCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(t.rounded(t.surface, dp(18)));
        card.setPadding(dp(18), dp(16), dp(16), dp(16));
        TextView title = new TextView(this);
        title.setText("Настройки Xiaomi");
        title.setTextSize(16);
        title.setTextColor(t.text);
        card.addView(title);
        TextView body = new TextView(this);
        body.setText("Без этих разрешений экран PIN не появится. Включите «Всплывающие окна в фоне», "
                + "«Показ на экране блокировки» и «Автозапуск», а в «Контроле активности» выберите «Нет ограничений».");
        body.setTextSize(13);
        body.setTextColor(t.dim);
        body.setLineSpacing(0, 1.15f);
        body.setPadding(0, dp(8), 0, dp(12));
        card.addView(body);
        card.addView(xiaomiButton("Другие разрешения", new Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                .putExtra("extra_pkgname", getPackageName())), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        card.addView(xiaomiButton("Автозапуск", new Intent().setClassName("com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity")), lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
        lp2.topMargin = dp(8);
        card.addView(xiaomiButton("О приложении (батарея)", null), lp2);
        return card;
    }

    private TextView xiaomiButton(String label, Intent miui) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(15);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(t.accent);
        b.setBackground(t.rounded(Theme.withAlpha(t.accent, 0x1F), dp(24)));
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        b.setOnClickListener(v -> {
            Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName()));
            try {
                startActivity(miui != null ? miui : details);
            } catch (Exception e) {
                // Экран называется по-разному в разных версиях MIUI / HyperOS — открываем общие сведения.
                try { startActivity(details); } catch (Exception ignored) { }
            }
        });
        return b;
    }

    // ---------- Защита от удаления ----------

    private boolean adminActive() {
        android.app.admin.DevicePolicyManager dpm = getSystemService(android.app.admin.DevicePolicyManager.class);
        return dpm != null && dpm.isAdminActive(AdminReceiver.component(this));
    }

    private void setGuard(boolean on) {
        if (on == prefs.guardEnabled()) return;
        if (on && !adminActive()) {
            // Настройки закрываются только после экрана прав администратора, чтобы PIN не всплыл поверх него.
            Intent i = new Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(this))
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "Тогда «Замок» нельзя будет удалить без PIN-кода.");
            try { startActivityForResult(i, REQ_ADMIN); return; } catch (Exception ignored) { }
        }
        applyGuard(on);
    }

    private void applyGuard(boolean on) {
        prefs.setGuardEnabled(on);
        if (on) {
            PackageManager pm = getPackageManager();
            for (String store : STORES) {
                try { pm.getPackageInfo(store, 0); prefs.setLocked(store, true); } catch (Exception ignored) { }
            }
            if (adapter != null) adapter.notifyDataSetChanged();
        } else if (adminActive()) {
            getSystemService(android.app.admin.DevicePolicyManager.class).removeActiveAdmin(AdminReceiver.component(this));
        }
        refreshStatus();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_ADMIN) applyGuard(true);
    }

    private void refreshStatus() {
        if (statusText == null) return;
        if (guardHint != null) {
            boolean g = prefs.guardEnabled();
            if (guardSwitch.isChecked() != g) guardSwitch.setChecked(g);
            if (!g) {
                guardHint.setText("PIN при удалении и установке приложений и при входе в Настройки");
                guardHint.setTextColor(t.dim);
            } else if (adminActive()) {
                guardHint.setText("Включена: без PIN нельзя удалить приложения, установить новые и открыть Настройки");
                guardHint.setTextColor(t.dim);
            } else {
                guardHint.setText("Не до конца: разрешите «Замку» права администратора — выключите и включите снова");
                guardHint.setTextColor(t.error);
            }
        }
        boolean on = AppLockService.isEnabled(this);
        statusText.setText(on ? "Защита включена" : "Защита выключена");
        statusDot.setBackground(t.dot(on, dp(10), dp(1.5f)));
        statusSteps.setVisibility(on ? View.GONE : View.VISIBLE);
        statusBtn.setVisibility(on ? View.GONE : View.VISIBLE);
        // Без службы спецвозможностей «Замок» не видит открытые приложения, значит и защита от удаления не работает.
        if (guardHint != null && prefs.guardEnabled() && !on) {
            guardHint.setText("Заработает, когда защита выше будет включена");
            guardHint.setTextColor(t.error);
        }
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> res = pm.queryIntentActivities(i, 0);
        Set<String> seen = new HashSet<>();
        List<App> apps = new ArrayList<>();
        for (ResolveInfo r : res) {
            String p = r.activityInfo.packageName;
            if (p.equals(getPackageName()) || !seen.add(p)) continue;
            ApplicationInfo ai = r.activityInfo.applicationInfo;
            apps.add(new App(p, ai.loadLabel(pm).toString(), ai.loadIcon(pm)));
        }
        Collator col = Collator.getInstance(Locale.getDefault());
        Set<String> locked = prefs.lockedApps();
        apps.sort((a, b) -> {
            boolean la = locked.contains(a.pkg), lb = locked.contains(b.pkg);
            if (la != lb) return la ? -1 : 1;
            return col.compare(a.label, b.label);
        });
        runOnUiThread(() -> adapter.set(apps));
    }

    private static final class App {
        final String pkg, label; final Drawable icon;
        App(String p, String l, Drawable i) { pkg = p; label = l; icon = i; }
    }

    private final class AppAdapter extends BaseAdapter {
        private List<App> items = new ArrayList<>();
        void set(List<App> a) { items = a; notifyDataSetChanged(); }
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override public View getView(int pos, View v, ViewGroup parent) {
            Row r;
            if (v == null) { r = new Row(); v = r.root; v.setTag(r); } else r = (Row) v.getTag();
            App a = items.get(pos);
            r.icon.setImageDrawable(a.icon);
            r.label.setText(a.label);
            r.sw.setOnCheckedChangeListener(null);
            r.sw.setChecked(prefs.isLocked(a.pkg));
            r.sw.setOnCheckedChangeListener((x, on) -> prefs.setLocked(a.pkg, on));
            r.root.setOnClickListener(x -> r.sw.toggle());
            return v;
        }
    }

    private final class Row {
        final LinearLayout root = new LinearLayout(MainActivity.this);
        final ImageView icon = new ImageView(MainActivity.this);
        final TextView label = new TextView(MainActivity.this);
        final Switch sw = new Switch(MainActivity.this);
        Row() {
            root.setGravity(Gravity.CENTER_VERTICAL);
            root.setPadding(dp(4), dp(10), dp(4), dp(10));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(40), dp(40));
            il.rightMargin = dp(16);
            root.addView(icon, il);
            label.setTextSize(16);
            label.setTextColor(t.text);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            root.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            t.tint(sw);
            root.addView(sw);
        }
    }

    private void pickTheme(int i) {
        prefs.setTheme(i);
        t = Theme.current(this);
        t.applyWindow(this);
        showMain();
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
