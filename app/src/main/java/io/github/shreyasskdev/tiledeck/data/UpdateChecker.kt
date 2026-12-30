package io.github.shreyasskdev.tiledeck.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object UpdateChecker {

    private const val TAG = "UpdateChecker"
    private const val WEBSITE = "https://github.com/shreyasskdev/tiledeck-widgets"

    // Throttle config
    private const val PREFS = "update_check_prefs"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_FOUND = "found_update"
    private const val MIN_INTERVAL_MS = 60 * 60 * 1000L   // 1 hour

    /** When GitHub last answered, or null if it never did. */
    fun lastCheckedAt(context: Context): Long? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_CHECK, 0L).takeIf { it > 0 }

    @Volatile
    private var postponedAt: Long? = null

    /** The student chose "Later". Not saved, so a fresh start reminds them again. */
    fun postpone() {
        postponedAt = SystemClock.elapsedRealtime()
    }

    /** False for an hour after "Later", so switching between apps doesn't bring the dialog straight back. */
    fun shouldRemind(): Boolean =
        postponedAt?.let { SystemClock.elapsedRealtime() - it >= MIN_INTERVAL_MS } ?: true

    /**
     * Public entry point. GitHub allows 60 requests an hour from one address, which a whole campus
     * may share, so within an hour of the last check its answer is repeated instead.
     * Pass `force = true` to ask GitHub anyway.
     */
    suspend fun check(context: Context, force: Boolean = false): UpdateStatus {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = sp.getLong(KEY_LAST_CHECK, 0L)

        if (!force && System.currentTimeMillis() - last in 0 until MIN_INTERVAL_MS) {
            Log.d(TAG, "Skipping check — last check was ${(System.currentTimeMillis() - last) / 1000}s ago")
            val found = sp.getString(KEY_FOUND, null)
                ?.let { runCatching { Gson().fromJson(it, UpdateStatus.Available::class.java) }.getOrNull() }
            return found?.takeIf { isNewer(it.version, currentVersionName(context)) } ?: UpdateStatus.UpToDate
        }

        val result = performCheck(context)
        // A failed check says nothing, so the next start tries again.
        if (result !is UpdateStatus.Error) {
            sp.edit()
                .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
                .putString(KEY_FOUND, (result as? UpdateStatus.Available)?.let { Gson().toJson(it) })
                .apply()
        }
        return result
    }

    /** Asks GitHub's API, and its website when the API turns us down. */
    private suspend fun performCheck(context: Context): UpdateStatus {
        val answer = askApi(context)
        if (answer !is UpdateStatus.Error) return answer
        return withContext(Dispatchers.IO) { runCatching { askWebsite(context) }.getOrNull() } ?: answer
    }

    /**
     * Mobile networks put thousands of phones behind one address, which together use up the API's 60
     * requests an hour. The website has no such limit: "latest" leads to the newest release's page,
     * whose address ends in the version.
     */
    private fun askWebsite(context: Context): UpdateStatus? {
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        fun head(url: String) = client.newCall(Request.Builder().url(url).head().build()).execute().use {
            it.code to it.header("Location")
        }

        val tag = head("$WEBSITE/releases/latest").second?.let(::tagFromLocation) ?: return null
        val version = tag.removePrefix("v")
        if (!isNewer(version, currentVersionName(context))) return UpdateStatus.UpToDate
        val url = Build.SUPPORTED_ABIS.filter { it in KNOWN_ABIS }
            .map { "$WEBSITE/releases/download/$tag/app-$it-release.apk" }
            .firstOrNull { head(it).first in 200..399 }
            ?: return null
        return UpdateStatus.Available(version, releaseNotes = null, downloadUrl = url)
    }

    internal fun tagFromLocation(location: String): String? =
        location.substringAfter("/releases/tag/", "").takeIf { it.removePrefix("v").firstOrNull()?.isDigit() == true }

    private suspend fun askApi(context: Context): UpdateStatus = withContext(Dispatchers.IO) {
        try {
            val api = UpdateApi.create()

            Log.d(TAG, "Fetching pointer: ${UpdateApi.pointerUrl()}")
            val pointer = api.fetchPointer(UpdateApi.pointerUrl())
            Log.d(TAG, "Pointer resolved to: ${pointer.releasesUrl}")

            val releaseUrl = "${pointer.releasesUrl.trimEnd('/')}/releases/latest"
            val release = api.fetchLatestRelease(releaseUrl)

            val remoteVersion = release.tagName.removePrefix("v").trim()
            val currentVersion = currentVersionName(context)

            Log.d(TAG, "current=$currentVersion remote=$remoteVersion")

            if (!isNewer(remoteVersion, currentVersion)) {
                return@withContext UpdateStatus.UpToDate
            }

            val apk = pickApkAsset(release.assets, pointer.apkAssetName, Build.SUPPORTED_ABIS.toList())
                ?: return@withContext UpdateStatus.Error(
                    "Release ${release.tagName} has no APK for this phone."
                )

            // Prefer the release body (markdown) but fall back to the release
            // name if the body is empty. Then convert markdown → plain text
            // so the UI doesn't have to deal with ** ** and ## ## and - dashes.
            val rawNotes = release.body?.takeIf { it.isNotBlank() }
                ?: release.name?.takeIf { it.isNotBlank() }

            UpdateStatus.Available(
                version = remoteVersion,
                releaseNotes = rawNotes?.let { stripMarkdown(it) },
                downloadUrl = apk.downloadUrl,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Update check failed", e)
            UpdateStatus.Error(e.message ?: "Unknown error")
        }
    }

    private fun currentVersionName(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L),
                ).versionName
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0).versionName
            }
        }.getOrNull() ?: "0.0.0"
    }

    fun isNewer(remote: String, current: String): Boolean {
        val r = remote.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        val c = current.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }

        val len = maxOf(r.size, c.size)
        for (i in 0 until len) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv > cv) return true
            if (rv < cv) return false
        }
        return false
    }

    /** [abis] is what the phone can run, best first, as in [Build.SUPPORTED_ABIS]. */
    internal fun pickApkAsset(
        assets: List<GitHubAsset>,
        preferredName: String?,
        abis: List<String>,
    ): GitHubAsset? {
        if (assets.isEmpty()) return null

        if (!preferredName.isNullOrBlank()) {
            assets.firstOrNull { it.name.equals(preferredName, ignoreCase = true) }
                ?.let { return it }
        }

        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null

        // The dash keeps "x86" from matching "x86_64".
        return abis.firstNotNullOfOrNull { abi -> apks.firstOrNull { it.name.contains("$abi-", ignoreCase = true) } }
            // Otherwise only an APK that isn't built for some other kind of phone.
            ?: apks.firstOrNull { apk -> KNOWN_ABIS.none { apk.name.contains(it, ignoreCase = true) } }
    }

    private val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    // ─────────────────────────────────────────────────────────────────────────
    //  Markdown → plain text
    //
    //  GitHub release bodies are markdown. The UI just wants clean text.
    //  We do a lightweight pass that handles the constructs you're actually
    //  likely to see in release notes:
    //    ## Header         → Header
    //    **bold** / *ital* → bold / ital
    //    `code`            → code
    //    - bullet          → • bullet
    //    1. numbered       → • numbered
    //    [text](url)       → text
    //    ![alt](img)       → (removed)
    //    > quote           → quote
    //    ``` blocks ```    → (removed)
    //    ---               → (removed)
    // ─────────────────────────────────────────────────────────────────────────

    private val CODE_BLOCK = Regex("```[\\s\\S]*?```")
    private val INLINE_CODE = Regex("`([^`]*)`")
    private val IMAGE = Regex("!\\[[^\\]]*]\\([^)]*\\)")
    private val LINK = Regex("\\[([^\\]]+)]\\([^)]*\\)")
    private val BOLD = Regex("(\\*\\*|__)(.*?)\\1")
    private val ITALIC = Regex("(\\*|_)(.*?)\\1")
    private val STRIKE = Regex("~~(.*?)~~")
    private val HEADER = Regex("(?m)^#{1,6}\\s*")
    private val BULLET = Regex("(?m)^\\s*[-*+]\\s+")
    private val NUMBERED = Regex("(?m)^\\s*\\d+\\.\\s+")
    private val QUOTE = Regex("(?m)^>\\s*")
    private val HR = Regex("(?m)^-{3,}$")
    private val MULTI_BLANK = Regex("\n{3,}")

    private fun stripMarkdown(md: String): String {
        return md
            .replace(CODE_BLOCK, "")
            .replace(INLINE_CODE, "$1")
            .replace(IMAGE, "")
            .replace(LINK, "$1")
            .replace(BOLD, "$2")
            .replace(ITALIC, "$2")
            .replace(STRIKE, "$1")
            .replace(HEADER, "")
            .replace(BULLET, "• ")
            .replace(NUMBERED, "• ")
            .replace(QUOTE, "")
            .replace(HR, "")
            .replace(MULTI_BLANK, "\n\n")
            .trim()
    }
}