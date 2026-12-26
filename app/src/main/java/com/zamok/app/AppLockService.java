package com.zamok.app;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.util.HashSet;
import java.util.Set;

/**
 * Следит, какое приложение открыто на переднем плане. Если оно в списке защищённых —
 * показывает поверх него экран PIN-кода. Содержимое экрана не читается.
 */
public class AppLockService extends AccessibilityService {

    /** Приложение, которое уже разблокировано (до выхода из него или выключения экрана). */
    static volatile String unlockedPkg;

    private final Set<String> ignored = new HashSet<>();
    /** Установщик/удаление приложений и Настройки — закрыты, когда включена защита от удаления. */
    private final Set<String> guarded = new HashSet<>();
    private String currentPkg;
    private Prefs prefs;

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                unlockedPkg = null;
            } else if (currentPkg != null && mustLock(currentPkg)) {
                showLock(currentPkg);
            }
        }
    };

    @Override protected void onServiceConnected() {
        prefs = new Prefs(this);
        ignored.add("android");
        ignored.add("com.android.systemui");
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) {
            for (InputMethodInfo i : imm.getInputMethodList()) ignored.add(i.getPackageName());
        }
        findGuarded();
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(screen, f, RECEIVER_NOT_EXPORTED);
        else registerReceiver(screen, f);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        if (ignored.contains(pkg)) return;
        // Сам экран блокировки не считается сменой приложения, иначе после разблокировки он появлялся бы снова.
        if (pkg.equals(getPackageName()) && e.getClassName() != null
                && e.getClassName().toString().equals(LockActivity.class.getName())) return;

        if (!pkg.equals(currentPkg)) {
            currentPkg = pkg;
            if (!pkg.equals(unlockedPkg)) unlockedPkg = null;
        }
        if (!pkg.equals(getPackageName()) && mustLock(pkg) && !pkg.equals(unlockedPkg)) showLock(pkg);
    }

    private boolean mustLock(String pkg) {
        return prefs.isLocked(pkg) || (prefs.guardEnabled() && guarded.contains(pkg));
    }

    private void findGuarded() {
        guarded.add("com.android.settings");
        guarded.add("com.android.packageinstaller");
        guarded.add("com.google.android.packageinstaller");
        guarded.add("com.samsung.android.packageinstaller");
        // Xiaomi: свой установщик и «Безопасность» (там тоже можно удалять приложения и снимать разрешения).
        guarded.add("com.miui.packageinstaller");
        guarded.add("com.miui.securitycenter");
        Intent[] probes = {
                new Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:" + getPackageName())),
                new Intent(Intent.ACTION_VIEW).setDataAndType(
                        android.net.Uri.parse("content://x/a.apk"), "application/vnd.android.package-archive"),
                new Intent(android.provider.Settings.ACTION_SETTINGS),
                new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName())),
        };
        android.content.pm.PackageManager pm = getPackageManager();
        for (Intent i : probes) {
            for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(i, 0)) {
                guarded.add(r.activityInfo.packageName);
            }
        }
        guarded.removeAll(ignored);
        guarded.remove(getPackageName());
    }

    private void showLock(String pkg) {
        Intent i = new Intent(this, LockActivity.class)
                .putExtra(LockActivity.EXTRA_PKG, pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                        | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        startActivity(i);
    }

    @Override public void onInterrupt() { }

    @Override public void onDestroy() {
        try { unregisterReceiver(screen); } catch (Exception ignored) { }
        super.onDestroy();
    }

    static boolean isEnabled(Context c) {
        String s = android.provider.Settings.Secure.getString(c.getContentResolver(),
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (s == null) return false;
        String me = c.getPackageName() + "/" + AppLockService.class.getName();
        String meShort = c.getPackageName() + "/." + AppLockService.class.getSimpleName();
        for (String part : s.split(":")) {
            if (part.equalsIgnoreCase(me) || part.equalsIgnoreCase(meShort)) return true;
        }
        return false;
    }
}
