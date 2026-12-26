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
    private String currentPkg;
    private Prefs prefs;

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                unlockedPkg = null;
            } else if (currentPkg != null && prefs.isLocked(currentPkg)) {
                showLock(currentPkg);
            }
        }
    };

    @Override protected void onServiceConnected() {
        prefs = new Prefs(this);
        ignored.add(getPackageName());
        ignored.add("android");
        ignored.add("com.android.systemui");
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) {
            for (InputMethodInfo i : imm.getInputMethodList()) ignored.add(i.getPackageName());
        }
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screen, f);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        if (ignored.contains(pkg)) return;

        if (!pkg.equals(currentPkg)) {
            currentPkg = pkg;
            if (!pkg.equals(unlockedPkg)) unlockedPkg = null;
        }
        if (prefs.isLocked(pkg) && !pkg.equals(unlockedPkg)) showLock(pkg);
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
