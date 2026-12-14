package dev.antoni.frezzer

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

/** Una app instalada tal como la mostramos en la lista. */
data class AppEntry(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isSystem: Boolean,
    var frozen: Boolean,
    val isProtected: Boolean,
)

/**
 * Toda la lógica de congelar / descongelar.
 *
 * "Congelar" = DevicePolicyManager.setApplicationHidden(..., true):
 *  - la app desaparece del cajón de apps y de Ajustes,
 *  - su proceso se detiene y no puede ejecutarse, ni siquiera en segundo plano
 *    (no recibe alarmas, trabajos, notificaciones push ni broadcasts),
 *  - sus datos NO se borran: al descongelarla vuelve tal cual estaba.
 */
class Freezer(private val context: Context) {

    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val pm = context.packageManager
    private val admin = AdminReceiver.component(context)

    fun isDeviceOwner(): Boolean = dpm.isDeviceOwnerApp(context.packageName)

    fun isFrozen(packageName: String): Boolean =
        try {
            dpm.isApplicationHidden(admin, packageName)
        } catch (e: Exception) {
            false
        }

    /** Devuelve true si Android aceptó el cambio. */
    fun setFrozen(packageName: String, frozen: Boolean): Boolean {
        if (frozen && packageName in protectedPackages()) return false
        return try {
            dpm.setApplicationHidden(admin, packageName, frozen)
            isFrozen(packageName) == frozen
        } catch (e: Exception) {
            false
        }
    }

    /** Descongela todas las apps que estén congeladas. Devuelve cuántas. */
    fun unfreezeAll(): Int {
        var count = 0
        for (info in installedApps()) {
            if (isFrozen(info.packageName) && setFrozen(info.packageName, false)) count++
        }
        return count
    }

    /**
     * Quita a Frezzer como Device Owner. Primero descongela todo, porque si no
     * las apps congeladas se quedarían ocultas sin forma fácil de recuperarlas.
     */
    @Suppress("DEPRECATION")
    fun removeDeviceOwner() {
        unfreezeAll()
        dpm.clearDeviceOwnerApp(context.packageName)
    }

    /**
     * Apps que nunca dejamos congelar, porque el móvil dejaría de funcionar
     * o te quedarías sin forma de deshacerlo.
     */
    fun protectedPackages(): Set<String> {
        val set = mutableSetOf(
            context.packageName,            // esta misma app
            "android",                      // el sistema
            "com.android.systemui",         // barra de estado / navegación
            "com.android.settings",         // Ajustes
            "com.android.shell",            // adb shell
            "com.android.phone",            // llamadas y red móvil
            "com.android.providers.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.google.android.gms",       // Servicios de Google Play
            "com.google.android.gsf",
        )
        // El launcher (pantalla de inicio) que estés usando.
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.let { set.add(it) }
        // El teclado activo.
        android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
        )?.substringBefore('/')?.let { set.add(it) }
        return set
    }

    @Suppress("DEPRECATION")
    private fun installedApps(): List<ApplicationInfo> =
        // MATCH_UNINSTALLED_PACKAGES hace que también aparezcan las apps ocultas (congeladas).
        pm.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES)

    /** Carga la lista de apps. Es lenta: llámala fuera del hilo principal. */
    fun loadApps(includeSystem: Boolean): List<AppEntry> {
        val protected = protectedPackages()
        val result = mutableListOf<AppEntry>()
        for (info in installedApps()) {
            val pkg = info.packageName
            if (pkg == context.packageName) continue
            val frozen = isFrozen(pkg)
            val installed = (info.flags and ApplicationInfo.FLAG_INSTALLED) != 0
            // Paquetes desinstalados pero con datos guardados: no nos interesan.
            if (!installed && !frozen) continue

            val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val launchable = pm.getLaunchIntentForPackage(pkg) != null
            // Por defecto: apps tuyas, apps del sistema que tienen icono, y las congeladas.
            if (isSystem && !includeSystem && !launchable && !frozen) continue

            result += AppEntry(
                packageName = pkg,
                label = info.loadLabel(pm).toString(),
                icon = try { info.loadIcon(pm) } catch (e: Exception) { null },
                isSystem = isSystem,
                frozen = frozen,
                isProtected = pkg in protected,
            )
        }
        // Congeladas primero, luego por nombre.
        return result.sortedWith(compareBy<AppEntry>({ !it.frozen }, { it.label.lowercase() }))
    }
}
