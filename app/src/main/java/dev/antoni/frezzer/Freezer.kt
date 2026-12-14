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
 * Toda la lógica de congelar / descongelar. Hay dos formas de hacerlo:
 *
 * 1. Shizuku (la normal): `pm disable-user --user 0 <paquete>`.
 *    La app queda desactivada: desaparece del cajón de apps, su proceso se
 *    detiene y no puede ejecutarse ni en segundo plano. Se descongela con
 *    `pm enable`. Funciona sin quitar las cuentas del móvil.
 *
 *    Algunos fabricantes (Xiaomi/HyperOS, por ejemplo) no dejan desactivar
 *    sus apps del sistema así. En ese caso usamos el plan B:
 *    `pm uninstall -k --user 0 <paquete>`, que quita la app solo para tu
 *    usuario sin borrar el APK del sistema ni sus datos. Se recupera con
 *    `cmd package install-existing --user 0 <paquete>`.
 *
 * 2. Device Owner (si lo tienes activado): DevicePolicyManager.setApplicationHidden().
 *    Mismo efecto, sin necesitar Shizuku después de cada reinicio.
 *
 * En ambos casos los datos de la app NO se borran.
 */
class Freezer(private val context: Context) {

    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val pm = context.packageManager
    private val admin = AdminReceiver.component(context)
    private val prefs = context.getSharedPreferences("frezzer", Context.MODE_PRIVATE)

    /** Apps que congelamos con el plan B (quitándolas para el usuario). */
    private var removedPackages: Set<String>
        get() = prefs.getStringSet("removed", emptySet())!!.toSet()
        set(value) { prefs.edit().putStringSet("removed", value).apply() }

    enum class Mode { DEVICE_OWNER, SHIZUKU, NONE }

    fun isDeviceOwner(): Boolean = dpm.isDeviceOwnerApp(context.packageName)

    /** Qué método podemos usar ahora mismo. */
    fun mode(): Mode = when {
        isDeviceOwner() -> Mode.DEVICE_OWNER
        ShizukuShell.hasPermission() -> Mode.SHIZUKU
        else -> Mode.NONE
    }

    private fun isHidden(packageName: String): Boolean =
        isDeviceOwner() && try {
            dpm.isApplicationHidden(admin, packageName)
        } catch (e: Exception) {
            false
        }

    private fun isDisabled(info: ApplicationInfo): Boolean = !info.enabled

    private fun isDisabled(packageName: String): Boolean =
        try {
            when (pm.getApplicationEnabledSetting(packageName)) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER -> true
                else -> false
            }
        } catch (e: Exception) {
            false
        }

    @Suppress("DEPRECATION")
    private fun isInstalledForUser(packageName: String): Boolean =
        try {
            val info = pm.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
            (info.flags and ApplicationInfo.FLAG_INSTALLED) != 0
        } catch (e: Exception) {
            false
        }

    @Suppress("DEPRECATION")
    private fun isSystemApp(packageName: String): Boolean =
        try {
            val info = pm.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } catch (e: Exception) {
            false
        }

    private fun isRemoved(packageName: String): Boolean =
        packageName in removedPackages && !isInstalledForUser(packageName)

    fun isFrozen(packageName: String): Boolean =
        isHidden(packageName) || isDisabled(packageName) || isRemoved(packageName)

    /**
     * Congela o descongela. Devuelve null si salió bien, o el mensaje de error.
     */
    fun setFrozen(packageName: String, frozen: Boolean): String? {
        if (frozen && packageName in protectedPackages()) return "app protegida"
        return try {
            if (frozen) freeze(packageName) else unfreeze(packageName)
        } catch (e: Throwable) {
            e.message ?: e.toString()
        }
    }

    private fun freeze(pkg: String): String? = when (mode()) {
        Mode.DEVICE_OWNER -> {
            dpm.setApplicationHidden(admin, pkg, true)
            if (isHidden(pkg)) null else "Android no lo permitió"
        }
        Mode.SHIZUKU -> freezeWithShizuku(pkg)
        Mode.NONE -> "Shizuku no está activo"
    }

    private fun freezeWithShizuku(pkg: String): String? {
        // Plan A: desactivar.
        val a = ShizukuShell.run("pm", "disable-user", "--user", "0", pkg)
        if (isDisabled(pkg)) return null

        val failA = "pm disable-user: ${a.output.ifEmpty { "código ${a.exitCode}" }}"
        // El plan B solo es seguro con apps del sistema: su APK sigue en el móvil
        // y se puede restaurar. Con una app normal sería desinstalarla de verdad.
        if (!isSystemApp(pkg)) return "Android rechazó congelarla.\n\n$failA"

        // Plan B: quitarla solo para este usuario, conservando sus datos.
        removedPackages = removedPackages + pkg
        val b = ShizukuShell.run("pm", "uninstall", "-k", "--user", "0", pkg)
        if (!isInstalledForUser(pkg)) return null
        removedPackages = removedPackages - pkg

        return "Android rechazó congelarla.\n\n$failA\n\n" +
            "pm uninstall --user 0: ${b.output.ifEmpty { "código ${b.exitCode}" }}"
    }

    private fun unfreeze(pkg: String): String? {
        // Deshacemos lo que se haya usado para congelarla, sea cual sea.
        if (isHidden(pkg)) dpm.setApplicationHidden(admin, pkg, false)
        if (isRemoved(pkg)) {
            if (!ShizukuShell.hasPermission()) return "hace falta Shizuku para descongelar esta app"
            val r = ShizukuShell.run("cmd", "package", "install-existing", "--user", "0", pkg)
            if (!isInstalledForUser(pkg)) return r.output.ifEmpty { "código ${r.exitCode}" }
            removedPackages = removedPackages - pkg
        }
        if (isDisabled(pkg)) {
            if (!ShizukuShell.hasPermission()) return "hace falta Shizuku para descongelar esta app"
            val r = ShizukuShell.run("pm", "enable", "--user", "0", pkg)
            if (isDisabled(pkg)) return r.output.ifEmpty { "código ${r.exitCode}" }
        }
        return null
    }

    /** Descongela todas las apps que estén congeladas. Devuelve cuántas. */
    fun unfreezeAll(): Int {
        var count = 0
        for (info in installedApps()) {
            if (isFrozen(info.packageName) && setFrozen(info.packageName, false) == null) count++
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
            "com.android.packageinstaller", // instalar apps
            "com.google.android.packageinstaller",
            "moe.shizuku.privileged.api",   // Shizuku: sin él no podrías descongelar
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
        val removedSet = removedPackages
        val result = mutableListOf<AppEntry>()
        for (info in installedApps()) {
            val pkg = info.packageName
            if (pkg == context.packageName) continue
            val installed = (info.flags and ApplicationInfo.FLAG_INSTALLED) != 0
            val removed = !installed && pkg in removedSet
            val frozen = isHidden(pkg) || isDisabled(info) || removed
            // Paquetes desinstalados que no quitamos nosotros: no nos interesan.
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
