package com.zamok.app;

import android.app.Activity;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;

/** Отпечаток пальца / лицо через системный BiometricPrompt. */
final class Bio {
    interface Ok { void run(); }

    static boolean available(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricManager bm = a.getSystemService(BiometricManager.class);
            return bm != null && bm.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                            | BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            BiometricManager bm = a.getSystemService(BiometricManager.class);
            return bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
        }
        return a.getPackageManager().hasSystemFeature("android.hardware.fingerprint");
    }

    static CancellationSignal show(Activity a, String subtitle, Ok ok) {
        BiometricPrompt.Builder b = new BiometricPrompt.Builder(a)
                .setTitle("Подтвердите, что это вы")
                .setNegativeButton("Ввести PIN", a.getMainExecutor(), (d, w) -> { });
        if (subtitle != null) b.setSubtitle(subtitle);
        if (Build.VERSION.SDK_INT >= 30) {
            b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.BIOMETRIC_WEAK);
        }
        if (Build.VERSION.SDK_INT >= 29) b.setConfirmationRequired(false);
        CancellationSignal cancel = new CancellationSignal();
        try {
            b.build().authenticate(cancel, a.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { ok.run(); }
            });
        } catch (Exception ignored) { }
        return cancel;
    }

    private Bio() { }
}
