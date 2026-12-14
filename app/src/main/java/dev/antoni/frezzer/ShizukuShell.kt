package dev.antoni.frezzer

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess

/**
 * Ejecuta comandos de shell con los permisos de adb a través de Shizuku.
 *
 * Shizuku corre en el móvil como si fuera "adb shell", así que comandos como
 * `pm disable-user` funcionan sin root y sin Device Owner.
 */
object ShizukuShell {

    const val PERMISSION_REQUEST_CODE = 1001

    /** ¿Está Shizuku instalado y en marcha? */
    fun isRunning(): Boolean =
        try {
            Shizuku.pingBinder()
        } catch (e: Throwable) {
            false
        }

    /** ¿Nos ha dado Shizuku permiso? */
    fun hasPermission(): Boolean =
        isRunning() && !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    fun requestPermission() = Shizuku.requestPermission(PERMISSION_REQUEST_CODE)

    /** Resultado de un comando: código de salida y texto que imprimió. */
    data class Result(val exitCode: Int, val output: String) {
        val ok get() = exitCode == 0
    }

    fun run(vararg command: String): Result {
        // Shizuku 13 dejó newProcess() como privado; lo llamamos por reflexión,
        // que es lo que hacen la mayoría de apps que usan Shizuku para comandos sencillos.
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        method.isAccessible = true
        val process = method.invoke(null, arrayOf(*command), null, null) as ShizukuRemoteProcess
        val out = process.inputStream.bufferedReader().readText()
        val err = process.errorStream.bufferedReader().readText()
        val code = process.waitFor()
        return Result(code, (out + err).trim())
    }
}
