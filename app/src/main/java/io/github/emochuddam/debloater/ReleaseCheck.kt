package io.github.emochuddam.debloater

import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal const val REPOSITORY = "emochuddam/Moji"
internal const val REPO = "https://github.com/$REPOSITORY"

internal data class ReleaseStatus(val message: String, val newer: Boolean = false)

internal class ReleaseCheck {
    private val endpoint = "https://api.github.com/repos/$REPOSITORY/releases/latest"
    private var etag: String? = null
    private var saved: JSONObject? = null

    fun check(): ReleaseStatus {
        val release = try {
            val response = fetch(endpoint, etag)
            when (response.status) {
                200 -> JSONObject(response.body).also { saved = it; etag = response.etag }
                304 -> saved ?: return ReleaseStatus("Cached release information is unavailable.")
                404 -> return ReleaseStatus("No public stable release is available.")
                403, 429 -> return ReleaseStatus("GitHub is limiting requests. Try again later.")
                else -> return ReleaseStatus("GitHub returned an error. Try again later.")
            }
        } catch (_: Exception) {
            return ReleaseStatus("Could not reach GitHub. Check your internet connection.")
        }
        return runCatching {
            require(!release.getBoolean("draft") && !release.getBoolean("prerelease"))
            val tag = release.getString("tag_name")
            require(Regex("v[0-9]+\\.[0-9]+\\.[0-9]+").matches(tag))
            val assets = release.getJSONArray("assets")
            val metadata = (0 until assets.length()).map { assets.getJSONObject(it) }
                .first { it.optString("name") == "release-metadata.json" }
            require(metadata.getString("browser_download_url") == "$REPO/releases/download/$tag/release-metadata.json")
            // GitHub’s API can redirect asset downloads to a short-lived HTTPS signed URL.
            val assetId = metadata.getLong("id")
            require(assetId > 0)
            val result = fetch("https://api.github.com/repos/$REPOSITORY/releases/assets/$assetId", null, asset = true)
            require(result.status == 200)
            val info = JSONObject(result.body)
            val version = info.getString("version")
            val code = info.getInt("versionCode")
            require(code > 0 && "v$version" == tag && info.getString("channel") == "stable")
            require(info.getString("package") == BuildConfig.APPLICATION_ID)
            require(info.getString("sha256").matches(Regex("[a-fA-F0-9]{64}")))
            require(info.getString("signerSha256").matches(Regex("[a-fA-F0-9]{64}")))
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.first {
                it.optString("name") == info.getString("asset")
                    && it.optString("browser_download_url") == "$REPO/releases/download/$tag/moji-$version.apk"
            }
            require(apk.getLong("size") > 0)
            if (code > BuildConfig.VERSION_CODE) ReleaseStatus("Stable version $version is available on GitHub.", true)
            else ReleaseStatus("Up to date with the latest stable release.")
        }.getOrElse { ReleaseStatus("GitHub release details could not be verified.") }
    }

    private data class Response(val status: Int, val body: String, val etag: String?)

    private fun fetch(address: String, etag: String?, asset: Boolean = false): Response {
        fun open(url: URL) = (url.openConnection() as HttpsURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("Accept", if (asset) "application/octet-stream" else "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "Moji-Android")
            etag?.let { setRequestProperty("If-None-Match", it) }
        }
        fun read(connection: HttpsURLConnection): Response {
            val status = connection.responseCode
            val body = if (status == 200) connection.inputStream.use {
                val limit = 256_001
                val buffer = ByteArray(limit)
                var position = 0
                while (position < limit) {
                    val count = it.read(buffer, position, limit - position)
                    if (count == -1) break
                    position += count
                }
                require(position < limit)
                String(buffer, 0, position, Charsets.UTF_8)
            } else ""
            return Response(status, body, connection.getHeaderField("ETag"))
        }

        val connection = open(URL(address))
        try {
            if (asset && connection.responseCode in setOf(301, 302, 307, 308)) {
                val target = URL(connection.getHeaderField("Location"))
                require(target.protocol == "https" && target.host == "release-assets.githubusercontent.com" && target.userInfo == null)
                val redirected = open(target)
                try { return read(redirected) } finally { redirected.disconnect() }
            }
            return read(connection)
        } finally { connection.disconnect() }
    }
}
