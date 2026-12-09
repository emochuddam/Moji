package io.github.emochuddam.debloater

import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal const val REPOSITORY = "emochuddam/Moji"
internal const val REPO = "https://github.com/$REPOSITORY"

internal data class ReleaseStatus(val message: String, val update: ReleaseUpdate? = null)
internal data class ReleaseUpdate(
    val version: String, val versionCode: Int, val apkUrl: String, val size: Long,
    val sha256: String, val signerSha256: String, val notes: String = ""
)

private const val API = "https://api.github.com/repos/$REPOSITORY"
internal fun releaseTagMatches(tag: String, version: String, preview: Boolean): Boolean =
    if (preview) {
        (version.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+")) && tag == version) ||
            (version.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+-beta[.][0-9]+")) && tag == "v$version")
    } else {
        version.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+")) && tag == "v$version"
    }

internal class ReleaseCheck {
    private val previewChannel = BuildConfig.PREVIEW_UPDATES
    private val endpoint = if (previewChannel) "$API/releases?per_page=10" else "$API/releases/latest"
    private var etag: String? = null
    private var saved: List<JSONObject>? = null

    fun check(): ReleaseStatus {
        val channel = if (previewChannel) "preview" else "stable"
        val releases = try {
            val response = fetch(endpoint, etag)
            when (response.status) {
                200 -> {
                    val parsed = if (previewChannel) {
                        val array = JSONArray(response.body)
                        List(array.length()) { array.getJSONObject(it) }
                    } else listOf(JSONObject(response.body))
                    parsed.also { saved = it; etag = response.etag }
                }
                304 -> saved ?: return ReleaseStatus("Cached release information is unavailable.")
                404 -> return ReleaseStatus("No public $channel release is available.")
                403, 429 -> return ReleaseStatus("GitHub is limiting requests. Try again later.")
                else -> return ReleaseStatus("GitHub returned an error. Try again later.")
            }
        } catch (_: Exception) {
            return ReleaseStatus("Could not reach GitHub. Check your internet connection.")
        }
        val release = releases.firstOrNull { listed ->
            !listed.optBoolean("draft", true) && listed.optBoolean("prerelease") == previewChannel &&
                listed.optJSONArray("assets")?.let { array ->
                    (0 until array.length()).any { array.optJSONObject(it)?.optString("name") == "release-metadata.json" }
                } == true
        } ?: return ReleaseStatus("No public $channel release with update metadata is available.")

        return runCatching {
            val tag = release.getString("tag_name")
            val assets = release.getJSONArray("assets")
            val entries = List(assets.length()) { assets.getJSONObject(it) }
            val metadata = entries.first { it.optString("name") == "release-metadata.json" }
            require(tag.matches(Regex("v?[0-9]+[.][0-9]+[.][0-9]+(-beta[.][0-9]+)?")))
            val metadataUrl = "$REPO/releases/download/$tag/release-metadata.json"
            require(metadata.getString("browser_download_url") == metadataUrl)
            val result = fetch(metadataUrl, null, asset = true)
            require(result.status == 200)
            val info = JSONObject(result.body)
            val version = info.getString("version")
            val code = info.getInt("versionCode")
            val metadataChannel = if (previewChannel && tag.startsWith("v")) "beta" else channel
            require(code > 0 && releaseTagMatches(tag, version, previewChannel) && info.getString("channel") == metadataChannel)
            require(info.getString("package") == BuildConfig.APPLICATION_ID)
            require(info.getString("sha256").matches(Regex("[a-fA-F0-9]{64}")))
            require(info.getString("signerSha256").matches(Regex("[a-fA-F0-9]{64}")))
            val apkName = if (previewChannel && !tag.startsWith("v")) "moji-$version-preview.apk" else "moji-$version.apk"
            require(info.getString("asset") == apkName)
            val apk = entries.first {
                it.optString("name") == apkName &&
                    it.optString("browser_download_url") == "$REPO/releases/download/$tag/$apkName" && it.optLong("size") > 0
            }
            if (code > BuildConfig.VERSION_CODE) {
                ReleaseStatus("Moji $version ($channel) is available.", ReleaseUpdate(
                    version, code, "$REPO/releases/download/$tag/$apkName", apk.getLong("size"),
                    info.getString("sha256"), info.getString("signerSha256"),
                    release.optString("body").trim().take(3000)
                ))
            } else ReleaseStatus("You’re up to date on the $channel channel.")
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
