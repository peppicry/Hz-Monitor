package dev.rodrigo.hzmonitor.advanced

import android.content.Context
import android.os.Binder
import androidx.annotation.Keep
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

@Keep
class HzControlUserService() : IHzControlService.Stub() {
    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : this()

    override fun destroy() {
        System.exit(0)
    }

    override fun getSamsungRefreshMode(): String =
        runSettings("get", "secure", "refresh_rate_mode")

    // Fixed, read-only command. Never accepts a requested size or a reset argument.
    override fun getDisplaySize(): String =
        runCommand(listOf("/system/bin/wm", "size", "-d", "0"), "Display size")

    override fun getSystemSetting(key: String): String {
        validateKey(key)
        val output = runSettings("get", "system", key)
        val value = RefreshRateRules.cleanSetting(output)
        check(value == null || value.toFloatOrNull()?.isNaN() == false) {
            "Unexpected settings response for $key"
        }
        return output
    }

    override fun putSystemSetting(key: String, value: String): String {
        validateKey(key)
        val parsed = value.toFloatOrNull()
        // OEM numeric sentinels (including Infinity) must remain restorable.
        // New requests are separately constrained by RefreshRateRules.validRange.
        require(parsed != null && !parsed.isNaN()) { "Valor inválido para $key" }
        runSettings("put", "system", key, value)
        return getSystemSetting(key)
    }

    override fun deleteSystemSetting(key: String): String {
        validateKey(key)
        runSettings("delete", "system", key)
        return getSystemSetting(key)
    }

    private fun validateKey(key: String) {
        require(key == MIN_REFRESH_RATE || key == PEAK_REFRESH_RATE) { "Chave não permitida: $key" }
    }

    private fun runSettings(vararg args: String): String {
        // AOSP UserHandle.PER_USER_RANGE; UserHandle.getIdentifier is not an SDK API.
        // Bind the settings operation to the calling app's Android user, not system user 0.
        val userId = Binder.getCallingUid() / 100_000
        return runCommand(listOf("/system/bin/settings", "--user", userId.toString()) + args, "Settings")
    }

    private fun runCommand(command: List<String>, label: String): String {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        val outputTask = FutureTask {
            process.inputStream.bufferedReader().use { reader ->
                val output = StringBuilder()
                val buffer = CharArray(512)
                while (true) {
                    val size = reader.read(buffer)
                    if (size < 0) break
                    if (output.length < 2048) output.append(buffer, 0, minOf(size, 2048 - output.length))
                }
                output.toString().trim()
            }
        }
        Thread(outputTask, "hz-settings-output").apply { isDaemon = true; start() }
        try {
            check(process.waitFor(8, TimeUnit.SECONDS)) { "$label command timed out" }
            val output = outputTask.get(1, TimeUnit.SECONDS)
            check(process.exitValue() == 0) { "$label command failed: ${output.take(180)}" }
            return output
        } finally {
            if (process.isAlive) process.destroyForcibly()
            outputTask.cancel(true)
        }
    }

    private companion object {
        const val MIN_REFRESH_RATE = "min_refresh_rate"
        const val PEAK_REFRESH_RATE = "peak_refresh_rate"
    }
}
