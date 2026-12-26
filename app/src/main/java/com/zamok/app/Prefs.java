package com.zamok.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.HashSet;
import java.util.Set;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Все данные хранятся только на устройстве. PIN хранится в виде хеша (PBKDF2). */
final class Prefs {
    static final int MAX_ATTEMPTS = 5;
    static final long LOCKOUT_MS = 30_000;
    static final long MAX_LOCKOUT_MS = 15 * 60_000;

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("zamok", Context.MODE_PRIVATE);
    }

    boolean hasPin() { return sp.contains("pin_hash"); }

    void setPin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        sp.edit()
                .putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("pin_hash", hash(pin, salt))
                .putInt("fails", 0)
                .apply();
    }

    /** Проверяет PIN с учётом ограничения попыток. */
    boolean checkPin(String pin) {
        if (lockoutLeftMs() > 0) return false;
        byte[] salt = Base64.decode(sp.getString("pin_salt", ""), Base64.NO_WRAP);
        boolean ok = hash(pin, salt).equals(sp.getString("pin_hash", null));
        if (ok) {
            sp.edit().putInt("fails", 0).putInt("lockouts", 0).apply();
        } else {
            int fails = sp.getInt("fails", 0) + 1;
            SharedPreferences.Editor e = sp.edit().putInt("fails", fails);
            if (fails >= MAX_ATTEMPTS) {
                // Каждая следующая пауза вдвое длиннее: 30 с, 1 мин, 2 мин … до 15 мин.
                int n = sp.getInt("lockouts", 0);
                long wait = Math.min(MAX_LOCKOUT_MS, LOCKOUT_MS << Math.min(n, 10));
                e.putInt("fails", 0).putInt("lockouts", n + 1)
                        .putLong("lock_until", System.currentTimeMillis() + wait);
            }
            e.apply();
        }
        return ok;
    }

    void resetFails() { sp.edit().putInt("fails", 0).putInt("lockouts", 0).apply(); }

    long lockoutLeftMs() {
        return Math.max(0, sp.getLong("lock_until", 0) - System.currentTimeMillis());
    }

    boolean biometricEnabled() { return sp.getBoolean("bio", true); }
    void setBiometricEnabled(boolean on) { sp.edit().putBoolean("bio", on).apply(); }

    /** Защита от удаления: PIN на удаление/установку приложений и на Настройки. */
    boolean guardEnabled() { return sp.getBoolean("guard", false); }
    void setGuardEnabled(boolean on) { sp.edit().putBoolean("guard", on).apply(); }

    int theme() { return sp.getInt("theme", 0); }
    void setTheme(int i) { sp.edit().putInt("theme", i).apply(); }

    Set<String> lockedApps() { return new HashSet<>(sp.getStringSet("locked", new HashSet<>())); }

    boolean isLocked(String pkg) { return sp.getStringSet("locked", java.util.Collections.emptySet()).contains(pkg); }

    void setLocked(String pkg, boolean locked) {
        Set<String> s = lockedApps();
        if (locked) s.add(pkg); else s.remove(pkg);
        sp.edit().putStringSet("locked", s).apply();
    }

    private static String hash(String pin, byte[] salt) {
        try {
            KeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, 20_000, 256);
            byte[] h = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return Base64.encodeToString(h, Base64.NO_WRAP);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
