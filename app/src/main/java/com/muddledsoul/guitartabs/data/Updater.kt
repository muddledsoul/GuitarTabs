package com.muddledsoul.guitartabs.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks GitHub for a newer build and installs it. This is the only code in the app that
 * uses the network, and it only runs when the user presses "Check for updates".
 */
object Updater {
    private const val RELEASES = "https://api.github.com/repos/muddledsoul/GuitarTabs/releases?per_page=20"
    private val BUILD = Regex("build(\\d+)")

    data class Release(val build: Int, val name: String, val apkUrl: String, val sizeBytes: Long)

    fun installedBuild(context: Context): Int =
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()

    fun installedVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""

    /** The newest published build, or null when there are no builds. Throws when offline. */
    fun latest(): Release? {
        val connection = open(RELEASES)
        try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            if (connection.responseCode != 200) throw IllegalStateException("GitHub answered ${connection.responseCode}")
            val releases = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            var best: Release? = null
            for (i in 0 until releases.length()) {
                val release = releases.getJSONObject(i)
                if (release.optBoolean("draft")) continue
                val build = BUILD.find(release.getString("tag_name"))?.groupValues?.get(1)?.toIntOrNull() ?: continue
                val assets = release.getJSONArray("assets")
                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    if (!asset.getString("name").endsWith(".apk")) continue
                    if (best == null || build > best.build) {
                        best = Release(build, release.optString("name", release.getString("tag_name")), asset.getString("browser_download_url"), asset.optLong("size"))
                    }
                }
            }
            return best
        } finally {
            connection.disconnect()
        }
    }

    /** Downloads the APK into the app's cache and returns it. [onProgress] gets a value from 0 to 1. */
    fun download(context: Context, release: Release, onProgress: (Float) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "GuitarTabs-build${release.build}.apk")
        val connection = open(release.apkUrl)
        try {
            if (connection.responseCode != 200) throw IllegalStateException("Download answered ${connection.responseCode}")
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        return target
    }

    /** Hands the downloaded APK to Android's installer, which asks the user to confirm. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "GuitarTabs-Android")
    }
}
