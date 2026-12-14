package dev.antoni.frezzer

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context

/**
 * Receptor de administración del dispositivo.
 *
 * Cuando ejecutas `adb shell dpm set-device-owner dev.antoni.frezzer/.AdminReceiver`,
 * Android registra esta clase como "Device Owner" y la app gana permiso para
 * ocultar (congelar) otras apps con DevicePolicyManager.setApplicationHidden().
 */
class AdminReceiver : DeviceAdminReceiver() {
    companion object {
        fun component(context: Context): ComponentName =
            ComponentName(context.applicationContext, AdminReceiver::class.java)
    }
}
