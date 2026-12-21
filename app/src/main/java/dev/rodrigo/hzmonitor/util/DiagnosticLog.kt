package dev.rodrigo.hzmonitor.util

import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DiagnosticLog(context: Context) {
    private val directory = File(context.filesDir, "diagnostics").apply { mkdirs() }
    private val current = File(directory, "monitor.log")
    private val previous = File(directory, "monitor.previous.log")
    private val lock = Any()
    private val writer = Executors.newSingleThreadExecutor()
    private val session = UUID.randomUUID().toString().take(8)
    fun event(name: String, detail: String = "", error: Throwable? = null) {
        val entry = line(name, detail, error)
        if (error == null) Log.i(TAG, entry) else Log.e(TAG, entry, error)
        writer.execute { append(entry) }
    }
    private fun line(name: String, detail: String, error: Throwable?) = buildString {
        append("${Instant.now()} elapsed=${SystemClock.elapsedRealtime()} pid=${Process.myPid()} session=$session $name $detail")
        if (error != null) append("\n${Log.getStackTraceString(error)}")
        append('\n')
    }
    private fun append(entry: String) = synchronized(lock) {
        try {
            if (current.length() + entry.toByteArray().size > 256 * 1024) {
                previous.delete()
                current.renameTo(previous)
            }
            current.appendText(entry)
        } catch (error: Exception) { Log.e(TAG, "LOG_WRITE_FAILED", error) }
    }
    fun installCrashHandler() {
        val original = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            append(line("UNCAUGHT_EXCEPTION", "thread=${thread.name}", error))
            if (original != null) original.uncaughtException(thread, error)
            else { Process.killProcess(Process.myPid()); kotlin.system.exitProcess(10) }
        }
    }
    suspend fun export(): String = withContext(Dispatchers.IO) {
        writer.submit {}.get()
        synchronized(lock) {
            val all = listOf(previous, current).filter { it.exists() }.joinToString("\n") { it.readText() }
            // Stay comfortably below Binder's transaction limit for clipboard export.
            if (all.length > 180_000) "[Exportação limitada aos eventos mais recentes]\n" + all.takeLast(180_000) else all
        }
    }
    companion object { const val TAG = "HzMonitor" }
}
