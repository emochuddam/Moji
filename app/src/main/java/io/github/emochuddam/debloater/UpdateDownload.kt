package io.github.emochuddam.debloater

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val MAX_APK_BYTES = 250L * 1024 * 1024

internal sealed interface UpdateDownload {
    data object Idle : UpdateDownload
    data class Downloading(val copied: Long, val total: Long) : UpdateDownload
    data class Ready(val file: File) : UpdateDownload
    data class Failed(val message: String) : UpdateDownload
}

internal suspend fun downloadUpdate(
    context: Context, update: ReleaseUpdate, progress: (Long) -> Unit
): File {
    require(update.size in 1..MAX_APK_BYTES)
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    val temporary = File.createTempFile("moji-", ".part", dir)
    val digest = MessageDigest.getInstance("SHA-256")
    try {
        var url = URL(update.apkUrl)
        var downloaded = false
        for (attempt in 0..2) {
            require(url.protocol == "https" && url.port == -1 && url.userInfo == null &&
                url.host in setOf("github.com", "release-assets.githubusercontent.com"))
            val connection = (url.openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 15_000
            }
            try {
                when (connection.responseCode) {
                    301, 302, 307, 308 -> {
                        url = URL(url, checkNotNull(connection.getHeaderField("Location")))
                        continue
                    }
                    200 -> Unit
                    else -> error("Download failed")
                }
                var copied = 0L
                var lastReported = 0L
                connection.inputStream.use { input ->
                    temporary.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            require(copied <= update.size)
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            if (copied - lastReported >= 256 * 1024 || copied == update.size) {
                                lastReported = copied
                                progress(copied)
                            }
                        }
                    }
                }
                require(copied == update.size)
                downloaded = true
                break
            } finally {
                connection.disconnect()
            }
        }
        require(downloaded && digest.digest().hex().equals(update.sha256, true))
        verifyUpdate(context, temporary, update)
        currentCoroutineContext().ensureActive()
        return File(dir, "moji-update.apk").also { require(temporary.renameTo(it)) }
    } finally {
        temporary.delete()
    }
}

@Suppress("DEPRECATION")
private fun verifyUpdate(context: Context, file: File, update: ReleaseUpdate) {
    val manager = context.packageManager
    val flags = PackageManager.GET_SIGNING_CERTIFICATES
    val installed = manager.getPackageInfo(context.packageName, flags)
    val incoming = requireNotNull(manager.getPackageArchiveInfo(file.path, flags))
    require(incoming.packageName == context.packageName &&
        incoming.longVersionCode == update.versionCode.toLong() &&
        incoming.longVersionCode > installed.longVersionCode)
    val expected = requireNotNull(installed.signingInfo).apkContentsSigners.single()
    val actual = requireNotNull(incoming.signingInfo).apkContentsSigners.single()
    require(actual == expected && MessageDigest.getInstance("SHA-256")
        .digest(actual.toByteArray()).hex().equals(update.signerSha256, true))
}

private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
