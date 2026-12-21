package dev.rodrigo.hzmonitor.screen

import android.graphics.Point
import android.os.IBinder
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** Only instantiated in Shizuku's privileged process, where non-SDK calls are allowed.
 * The same WindowManager operations back Android's wm size/density commands.
 */
class WindowScreenAccess(private val userId: Int) : ScreenAccess {
    private val api = Class.forName("android.view.IWindowManager")
    private val manager = Class.forName("android.view.IWindowManager\$Stub")
        .getMethod("asInterface", IBinder::class.java).invoke(null,
            Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
                .invoke(null, "window"))
    private val integer = Int::class.javaPrimitiveType!!

    override fun read(): ScreenSnapshot {
        checkForegroundUser()
        val initial = Point()
        val base = Point()
        call("getInitialDisplaySize", arrayOf(integer, Point::class.java), 0, initial)
        call("getBaseDisplaySize", arrayOf(integer, Point::class.java), 0, base)
        val initialDensity = call("getInitialDisplayDensity", arrayOf(integer), 0) as Int
        val baseDensity = call("getBaseDisplayDensity", arrayOf(integer), 0) as Int
        check(initial.x > 0 && initial.y > 0 && base.x > 0 && base.y > 0 && initialDensity > 0 && baseDensity > 0) {
            "O sistema não informou os parâmetros da tela principal."
        }
        val natural = ScreenSize(initial.x, initial.y)
        val current = ScreenSize(base.x, base.y)
        // Preserve an explicitly stored override even when it equals the reported default.
        // OEMs may store overrides elsewhere; the WM getters remain the effective-value authority.
        val storedSize = ScreenOutput.setting(settings("global", "display_size_forced"))?.let(ScreenOutput::dimensions)
        val storedDensity = ScreenOutput.setting(settings("secure", "display_density_forced"))?.let(ScreenOutput::density)
        return ScreenSnapshot(natural,
            current.takeIf { it != natural || storedSize == current }, initialDensity,
            baseDensity.takeIf { it != initialDensity || storedDensity == baseDensity })
    }

    override fun writeSize(value: ScreenSize?) {
        checkForegroundUser()
        if (value == null) call("clearForcedDisplaySize", arrayOf(integer), 0)
        else call("setForcedDisplaySize", arrayOf(integer, integer, integer), 0, value.width, value.height)
    }
    override fun writeDensity(value: Int?) {
        // Always address the captured Android user, not USER_CURRENT or the Shizuku process UID.
        if (value == null) call("clearForcedDisplayDensityForUser", arrayOf(integer, integer), 0, userId)
        else call("setForcedDisplayDensityForUser", arrayOf(integer, integer, integer), 0, value, userId)
    }
    private fun call(name: String, types: Array<Class<*>>, vararg args: Any): Any? = try {
        api.getMethod(name, *types).invoke(manager, *args)
    } catch (error: InvocationTargetException) {
        throw IllegalStateException(error.targetException.message ?: "Operação de tela recusada pelo sistema.")
    }
    private fun checkForegroundUser() {
        val current = command(listOf("/system/bin/am", "get-current-user")).toIntOrNull()
        check(current == userId) { "Abra o app no usuário Android que está em primeiro plano." }
    }
    private fun settings(namespace: String, key: String) = command(
        listOf("/system/bin/settings", "--user", userId.toString(), "get", namespace, key))

    private fun command(args: List<String>): String {
        val process = ProcessBuilder(args).redirectErrorStream(true).start()
        val read = FutureTask { process.inputStream.bufferedReader().use { it.readText() } }
        Thread(read, "screen-configuration-read").apply { isDaemon = true; start() }
        try {
            check(process.waitFor(3, TimeUnit.SECONDS)) { "A consulta da tela excedeu o tempo limite." }
            val output = read.get(1, TimeUnit.SECONDS).trim()
            check(process.exitValue() == 0 && output.length <= 2048) { "O sistema recusou a consulta da tela." }
            return output
        } finally {
            if (process.isAlive) process.destroyForcibly()
            read.cancel(true)
        }
    }
}
