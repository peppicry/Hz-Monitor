package dev.rodrigo.hzmonitor.update

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal const val REPOSITORY = "https://github.com/peppicry/Hz-Monitor"
internal const val LATEST = "https://api.github.com/repos/peppicry/Hz-Monitor/releases/latest"
internal const val MAX_APK = 64L * 1024 * 1024
internal const val DAY = 24 * 60 * 60 * 1000L

internal class InvalidRelease : Exception()
internal class IntegrityFailure : Exception()
internal class IncompatiblePackage : Exception()

internal fun isNewer(candidate: String, current: String): Boolean {
    fun parts(value: String): List<Int>? {
        if (!value.matches(Regex("""(?:0|[1-9]\d{0,8})(?:\.(?:0|[1-9]\d{0,8})){2}"""))) return null
        return value.split('.').map { it.toInt() }
    }
    val version = parts(candidate) ?: return false
    val installed = parts(current) ?: return false
    for (i in version.indices) if (version[i] != installed[i]) return version[i] > installed[i]
    return false
}

internal data class Release(val version: String, val size: Long, val sha: String) {
    val page get() = "$REPOSITORY/releases/tag/v$version"
    val url get() = "$REPOSITORY/releases/download/v$version/Hz-Monitor-$version.apk"

    fun validate(current: String): Release {
        if (!isNewer(version, current) || size !in 1..MAX_APK || !sha.matches(Regex("[a-f0-9]{64}"))) {
            throw InvalidRelease()
        }
        return this
    }

    fun copyVerified(input: InputStream, output: OutputStream?, progress: (Int) -> Unit) {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32 * 1024)
        var read = 0L
        var last = -1
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            read += count
            if (read > size) throw IntegrityFailure()
            hash.update(buffer, 0, count)
            output?.write(buffer, 0, count)
            val percent = (read * 100 / size).toInt()
            if (percent != last) {
                progress(percent)
                last = percent
            }
        }
        val actual = hash.digest().joinToString("") { "%02x".format(it) }
        if (read != size || actual != sha) throw IntegrityFailure()
    }
}

internal fun checkPackage(
    expectedPackage: String, installedCode: Long, installedSigners: Set<String>, expectedVersion: String,
    name: String, code: Long, signers: Set<String>, version: String?,
) {
    if (expectedPackage != name || code <= installedCode || version != expectedVersion ||
        installedSigners.isEmpty() || installedSigners != signers) throw IncompatiblePackage()
}
