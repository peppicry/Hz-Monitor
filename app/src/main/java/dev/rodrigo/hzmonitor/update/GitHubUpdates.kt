package dev.rodrigo.hzmonitor.update

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.content.pm.PackageInfoCompat
import dev.rodrigo.hzmonitor.BuildConfig
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal object GitHubUpdates {
    private val hosts = setOf("api.github.com", "github.com", "release-assets.githubusercontent.com",
        "objects.githubusercontent.com", "github-releases.githubusercontent.com")

    private fun <T> read(address: String, block: (InputStream) -> T): T {
        var url = URL(address)
        repeat(5) {
            if (url.protocol != "https" || url.host !in hosts || url.userInfo != null ||
                url.port !in setOf(-1, 443)) throw InvalidRelease()
            val connection = url.openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 12_000
                connection.readTimeout = 20_000
                connection.useCaches = false
                connection.setRequestProperty("User-Agent", "Hz-Monitor/" + BuildConfig.VERSION_NAME)
                when (connection.responseCode) {
                    200 -> return connection.inputStream.use(block)
                    301, 302, 303, 307, 308 -> url = URL(url,
                        connection.getHeaderField("Location") ?: throw IOException())
                    else -> throw IOException("Update server returned HTTP " + connection.responseCode)
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    fun latest(): Release? = read(LATEST) { input ->
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (bytes.size() + count > 512 * 1024) throw InvalidRelease()
            bytes.write(buffer, 0, count)
        }
        parse(bytes.toString("UTF-8"), BuildConfig.VERSION_NAME)
    }

    internal fun parse(json: String, current: String): Release? {
        try {
            val data = JSONObject(json)
            if (data.getBoolean("draft") || data.getBoolean("prerelease")) return null
            val tag = data.getString("tag_name")
            if (!tag.startsWith("v")) throw InvalidRelease()
            val version = tag.drop(1)
            if (!isNewer(version, "0.0.0")) throw InvalidRelease()
            if (!isNewer(version, current)) return null
            val assets = data.getJSONArray("assets")
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                if (asset.getString("name") != "Hz-Monitor-$version.apk" || asset.optString("state") != "uploaded") continue
                val digest = asset.getString("digest")
                if (!digest.startsWith("sha256:")) throw InvalidRelease()
                val release = Release(version, asset.getLong("size"), digest.removePrefix("sha256:")).validate(current)
                if (release.url != asset.getString("browser_download_url")) throw InvalidRelease()
                return release
            }
            throw InvalidRelease()
        } catch (_: JSONException) {
            throw InvalidRelease()
        }
    }

    fun file(context: Context, release: Release) = File(context.cacheDir, "updates/" + release.sha + ".apk")

    fun download(context: Context, release: Release, progress: (Int) -> Unit): File {
        release.validate(BuildConfig.VERSION_NAME)
        val apk = file(context, release)
        val folder = requireNotNull(apk.parentFile)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Update cache unavailable")
        val temp = File.createTempFile("update-", ".apk", folder)
        try {
            read(release.url) { source ->
                temp.outputStream().use { release.copyVerified(source, it, progress) }
            }
            verifyPackage(context, temp, release)
            if (!temp.renameTo(apk)) throw IOException("Update could not be saved")
            return apk
        } finally {
            temp.delete()
        }
    }

    fun verifiedFile(context: Context, release: Release): File {
        release.validate(BuildConfig.VERSION_NAME)
        val apk = file(context, release)
        if (apk.length() != release.size) throw IntegrityFailure()
        apk.inputStream().use { source ->
            release.copyVerified(source, null) {}
        }
        verifyPackage(context, apk, release)
        return apk
    }

    @Suppress("DEPRECATION")
    @SuppressLint("NewApi")
    internal fun verifyPackage(context: Context, file: File, release: Release) {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        fun PackageInfo.signers(): Set<String> {
            val current = try { signingInfo?.apkContentsSigners } catch (_: LinkageError) { null }
            return (current ?: signatures).orEmpty().map { it.toCharsString() }.toSet()
        }
        val installed = pm.getPackageInfo(context.packageName, flags)
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: throw IncompatiblePackage()
        checkPackage(context.packageName, PackageInfoCompat.getLongVersionCode(installed), installed.signers(),
            release.version, archive.packageName, PackageInfoCompat.getLongVersionCode(archive),
            archive.signers(), archive.versionName)
    }
}
