package com.zamok.app;

import android.app.admin.DeviceAdminReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/**
 * Пока «Замок» — администратор устройства, Android не даёт его удалить.
 * Снять права можно только в Настройках, а они закрыты PIN-кодом.
 */
public class AdminReceiver extends DeviceAdminReceiver {
    static ComponentName component(Context c) { return new ComponentName(c, AdminReceiver.class); }

    @Override public CharSequence onDisableRequested(Context c, Intent i) {
        return "Защита от удаления будет выключена, и «Замок» можно будет удалить.";
    }
}
