package com.betermux.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.termux.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * In-app updater. Ported from Bannerlator's UpdateManager (same author), simplified for BeTermux:
 * the GitHub releases API is the only source (no manifest branch, no small-update patches).
 *
 * Stable channel = `releases/latest` (GitHub's "Latest" release; prereleases never show up there).
 * Prerelease channel = the newest published release of any kind. Versions are compared as semver
 * on the tag (`v1.6.3`, `v1.6.3-pre.1`) against [BuildConfig.VERSION_NAME]; build metadata after
 * `+` (CI builds: `1.6.2+3541ee1`) is ignored, so dev builds are not offered their own release.
 */
object UpdateManager {
    private const val TAG = "NT_UPDATE"
    private const val REPO = "kurixutian/BeTermux"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases"
    private const val API_LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private const val API_LIST = "https://api.github.com/repos/$REPO/releases?per_page=20"
    /** Automatic checks (app start/resume) reuse the last answer this long; "Check now" forces. */
    private const val CHECK_COOLDOWN_MS = 6L * 60 * 60 * 1000

    private const val PREFS = "betermux_update"
    private const val PREF_NOTIFY = "update_notify_enabled"
    private const val PREF_SKIP = "update_skip_version"
    private const val PREF_LAST_CHECK = "update_last_check"
    private const val PREF_INCLUDE_PRE = "update_include_prereleases"
    private const val PREF_PRETEND_OLD = "update_test_pretend_old"
    private const val CACHE_NAME = "betermux_update_latest.json"
    private const val CACHE_PRE_NAME = "betermux_update_latest_pre.json"
    private const val FILE_PROVIDER_SUFFIX = ".updates"
    private const val DOWNLOAD_DIR = "updates"
    internal const val DEFAULT_APK_NAME = "BeTermux-update.apk"
    internal const val MAX_JSON_BYTES = 2L * 1024 * 1024      // 2 MB
    internal const val MAX_APK_BYTES = 250L * 1024 * 1024     // 250 MB
    private val UNSAFE_FILE_NAME_CHARS = Regex("""[^A-Za-z0-9._+-]""")

    internal data class ReleaseAsset(
        val name: String,
        val downloadUrl: String?,
        val size: Long,
        val digest: String,
    )

    data class Highlight(val title: String, val text: String)

    data class UpdateInfo(
        val versionName: String,
        val tag: String,
        val notes: String,
        val highlights: List<Highlight>,
        val apkName: String?,
        val apkUrl: String?,
        val apkSize: Long,
        val apkSha256: String?,
        val publishedAt: String,
        val prerelease: Boolean,
        val pageUrl: String,
        /** Newer than the installed build (computed when parsed, honours the test switch). */
        val isNewer: Boolean,
        /** True when upstream supplied a `sha256:` digest that was malformed (fails closed). */
        val hasMalformedDigest: Boolean = false,
    )

    sealed class DownloadState {
        object Idle : DownloadState()
        data class Downloading(val info: UpdateInfo, val bytes: Long, val total: Long, val bytesPerSec: Long) : DownloadState()
        data class Failed(val info: UpdateInfo, val reason: String) : DownloadState()
        data class Installing(val info: UpdateInfo) : DownloadState()
    }

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> get() = _download.asStateFlow()

    private val _lastCheckError = MutableStateFlow<String?>(null)
    val lastCheckError: StateFlow<String?> get() = _lastCheckError.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val interrupt = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)
    private val activeRunId = AtomicLong(0L)
    @Volatile private var downloadJob: Job? = null

    /** The pill was dismissed; stays quiet until the process restarts. */
    @JvmStatic var dismissedThisSession = false

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isNotifyEnabled(ctx: Context) = prefs(ctx).getBoolean(PREF_NOTIFY, true)
    fun setNotifyEnabled(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(PREF_NOTIFY, on).apply()
    fun isIncludePrereleases(ctx: Context) = prefs(ctx).getBoolean(PREF_INCLUDE_PRE, false)
    fun setIncludePrereleases(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(PREF_INCLUDE_PRE, on).apply()
    fun skippedVersion(ctx: Context): String = prefs(ctx).getString(PREF_SKIP, "") ?: ""
    fun skipVersion(ctx: Context, versionName: String) = prefs(ctx).edit().putString(PREF_SKIP, versionName).apply()
    fun clearSkippedVersion(ctx: Context) = prefs(ctx).edit().remove(PREF_SKIP).apply()
    fun lastCheck(ctx: Context) = prefs(ctx).getLong(PREF_LAST_CHECK, 0L)

    /** Test builds only (CI versionName contains "+"): treat the installed version as 0.0.0. */
    fun isTestBuild() = BuildConfig.VERSION_NAME.contains('+')
    fun isPretendOld(ctx: Context) = isTestBuild() && prefs(ctx).getBoolean(PREF_PRETEND_OLD, false)
    fun setPretendOld(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(PREF_PRETEND_OLD, on).apply()

    fun installedVersionName(): String = BuildConfig.VERSION_NAME
    private fun installedVersionForCompare(ctx: Context) = if (isPretendOld(ctx)) "0.0.0" else BuildConfig.VERSION_NAME

    /** Whether the pill should appear for [info]. */
    fun shouldNotify(ctx: Context, info: UpdateInfo): Boolean =
        info.isNewer && isNotifyEnabled(ctx) && !dismissedThisSession && skippedVersion(ctx) != info.versionName

    // ── Check ────────────────────────────────────────────────────────────

    /**
     * Fetches the newest release off the main thread; [onResult] runs on the main thread with
     * the parsed release (newer or not), or null when GitHub could not be reached and nothing is
     * cached. Automatic checks ([force] = false) answer from the cache during the cooldown.
     */
    fun check(ctx: Context, force: Boolean = false, onResult: (UpdateInfo?) -> Unit) {
        val app = ctx.applicationContext
        scope.launch {
            val pre = isIncludePrereleases(app)
            var result: UpdateInfo? = null
            var errorMessage: String? = null
            val age = System.currentTimeMillis() - lastCheck(app)
            if (!force && age in 0 until CHECK_COOLDOWN_MS) result = loadCached(app, pre)
            if (result == null) {
                val httpResult = httpGet(if (pre) API_LIST else API_LATEST)
                val body = when (httpResult) {
                    is HttpResult.Ok -> if (pre) pickNewest(httpResult.body) else httpResult.body
                    is HttpResult.Error -> {
                        errorMessage = httpResult.message
                        null
                    }
                }
                val info = body?.let { parseRelease(app, it) }
                if (body != null && info != null) {
                    cache(app, body, pre)
                    prefs(app).edit().putLong(PREF_LAST_CHECK, System.currentTimeMillis()).apply()
                    result = info
                } else {
                    result = loadCached(app, pre)
                }
            }
            _lastCheckError.value = errorMessage
            Log.i(TAG, "check (force=$force, pre=$pre): " +
                (result?.let { "latest ${it.tag}, newer=${it.isNewer}, apk=${it.apkName}" }
                    ?: "no answer${errorMessage?.let { " ($it)" }.orEmpty()}"))
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    private sealed class HttpResult {
        data class Ok(val body: String) : HttpResult()
        data class Error(val statusCode: Int?, val message: String) : HttpResult()
    }

    private fun httpGet(url: String): HttpResult = try {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "BeTermux/${BuildConfig.VERSION_NAME}")
            val code = c.responseCode
            when (code) {
                200 -> {
                    val contentLength = c.getHeaderField("Content-Length")?.toLongOrNull()
                    if (contentLength != null && contentLength > MAX_JSON_BYTES) {
                        Log.w(TAG, "GET $url exceeded JSON cap: $contentLength bytes")
                        HttpResult.Error(code, "Release metadata exceeded the size limit.")
                    } else {
                        val text = c.inputStream.use { readBoundedText(it, MAX_JSON_BYTES) }
                        if (text == null) {
                            Log.w(TAG, "GET $url stream exceeded JSON cap ($MAX_JSON_BYTES bytes)")
                            HttpResult.Error(code, "Release metadata exceeded the size limit.")
                        } else {
                            HttpResult.Ok(text)
                        }
                    }
                }
                403 -> {
                    val msg = formatRateLimitMessage(
                        remaining = c.getHeaderField("X-RateLimit-Remaining"),
                        resetEpochSec = c.getHeaderField("X-RateLimit-Reset")?.toLongOrNull(),
                        nowEpochSec = System.currentTimeMillis() / 1000L,
                    )
                    Log.w(TAG, "GET $url -> HTTP 403: $msg")
                    HttpResult.Error(code, msg)
                }
                else -> {
                    Log.w(TAG, "GET $url -> HTTP $code")
                    HttpResult.Error(code, "GitHub answered HTTP $code.")
                }
            }
        } finally {
            c.disconnect()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "GET $url failed: $e")
        HttpResult.Error(null, "Couldn't reach GitHub. Check the connection and try again.")
    }

    internal fun formatRateLimitMessage(
        remaining: String?,
        resetEpochSec: Long?,
        nowEpochSec: Long,
    ): String {
        val isRateLimited = remaining == "0" || resetEpochSec != null
        if (!isRateLimited) return "GitHub refused the request (HTTP 403)."
        if (resetEpochSec != null && resetEpochSec > nowEpochSec) {
            val waitMinutes = ((resetEpochSec - nowEpochSec) + 59L) / 60L
            return "GitHub API rate limit reached. Try again in about $waitMinutes min."
        }
        return "GitHub API rate limit reached. Please try again later."
    }

    internal fun readBoundedText(input: InputStream, maxBytes: Long = MAX_JSON_BYTES): String? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    internal fun sanitizeApkFileName(rawName: String?): String {
        val stripped = rawName
            ?.replace('\u0000', '_')
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            .orEmpty()
        if (stripped.isEmpty() || stripped == "." || stripped == ".." || stripped.contains("..")) {
            return DEFAULT_APK_NAME
        }
        val safe = stripped.replace(UNSAFE_FILE_NAME_CHARS, "_").trim('.', ' ')
        return when {
            safe.isEmpty() -> DEFAULT_APK_NAME
            !safe.endsWith(".apk", ignoreCase = true) -> "$safe.apk"
            else -> safe
        }
    }

    internal fun parseSha256Digest(rawDigest: String?): String? {
        if (rawDigest.isNullOrBlank()) return null
        val trimmed = rawDigest.trim()
        if (!trimmed.startsWith("sha256:", ignoreCase = true)) return null
        val hex = trimmed.substring(7).lowercase(Locale.ROOT)
        return hex.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
    }

    /** Newest published, non-draft release from the list (by publish date, not by tag). */
    private fun pickNewest(listBody: String): String? = try {
        val arr = JSONArray(listBody)
        var best: JSONObject? = null
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            if (r.optBoolean("draft")) continue
            if (best == null || r.optString("published_at") > best.optString("published_at")) best = r
        }
        best?.toString()
    } catch (_: Exception) {
        null
    }

    /**
     * Picks the best APK asset for [supportedAbis], preferring an exact ABI match (in priority
     * order) over a universal APK. Returns null if no compatible APK is present rather than
     * blindly falling back to an incompatible ABI APK.
     */
    internal fun pickAssetForAbis(
        assets: List<ReleaseAsset>,
        supportedAbis: List<String>,
        packageVariant: String = BuildConfig.TERMUX_PACKAGE_VARIANT,
    ): ReleaseAsset? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkAssets.isEmpty()) return null

        val prefixes = listOf(
            "BeTermux-v",
            "BeTermux-",
            "termux-app_${packageVariant}-debug_",
            "termux-app_${packageVariant}-release_",
        )

        // 1. Prefer exact ABI match in device ABI priority order.
        for (rawAbi in supportedAbis) {
            val abi = rawAbi.trim()
            if (abi.isEmpty()) continue
            for (prefix in prefixes) {
                val exact = "$prefix$abi.apk"
                apkAssets.firstOrNull { it.name == exact }?.let { return it }
            }
            apkAssets.firstOrNull { asset ->
                val isOtherVariantTermux = asset.name.startsWith("termux-app_") &&
                    !asset.name.startsWith("termux-app_${packageVariant}-")
                !isOtherVariantTermux && (
                    asset.name.endsWith("_$abi.apk", ignoreCase = true) ||
                        asset.name.endsWith("-$abi.apk", ignoreCase = true)
                    )
            }?.let { return it }
        }

        // 2. Fall back to universal APK only.
        for (prefix in prefixes) {
            for (suffix in listOf("universal.apk", "upgrade_universal.apk", "release_universal.apk")) {
                val exact = "$prefix$suffix"
                apkAssets.firstOrNull { it.name == exact }?.let { return it }
            }
        }
        apkAssets.firstOrNull { asset ->
            val isOtherVariantTermux = asset.name.startsWith("termux-app_") &&
                !asset.name.startsWith("termux-app_${packageVariant}-")
            !isOtherVariantTermux && (
                asset.name.endsWith("_universal.apk", ignoreCase = true) ||
                    asset.name.endsWith("-universal.apk", ignoreCase = true) ||
                    asset.name.equals("universal.apk", ignoreCase = true)
                )
        }?.let { return it }

        // 3. No compatible ABI or universal APK found.
        return null
    }

    /** Release asset name for this build: package variant (or demo) + the device's preferred ABI. */
    private fun pickAsset(assets: JSONArray?): ReleaseAsset? {
        if (assets == null) return null
        val list = ArrayList<ReleaseAsset>(assets.length())
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            if (name.isBlank()) continue
            list.add(
                ReleaseAsset(
                    name = name,
                    downloadUrl = a.optString("browser_download_url").takeIf { it.isNotBlank() },
                    size = a.optLong("size", -1L),
                    digest = a.optString("digest", ""),
                )
            )
        }
        return pickAssetForAbis(list, Build.SUPPORTED_ABIS.toList(), BuildConfig.TERMUX_PACKAGE_VARIANT)
    }

    private fun parseRelease(ctx: Context, body: String): UpdateInfo? = try {
        val o = JSONObject(body)
        val tag = o.getString("tag_name")
        val version = Version.clean(tag)
        val notes = o.optString("body", "")
        val asset = pickAsset(o.optJSONArray("assets"))
        val rawDigest = asset?.digest?.trim().orEmpty()
        val parsedSha = parseSha256Digest(rawDigest)
        val malformed = rawDigest.startsWith("sha256:", ignoreCase = true) && parsedSha == null
        UpdateInfo(
            versionName = version,
            tag = tag,
            notes = plainNotes(notes),
            highlights = highlights(notes),
            apkName = asset?.name,
            apkUrl = asset?.downloadUrl,
            apkSize = asset?.size ?: -1L,
            apkSha256 = parsedSha,
            publishedAt = o.optString("published_at", "").take(10),
            prerelease = o.optBoolean("prerelease"),
            pageUrl = o.optString("html_url", RELEASES_PAGE),
            isNewer = Version.compare(version, installedVersionForCompare(ctx)) > 0,
            hasMalformedDigest = malformed,
        )
    } catch (e: Exception) {
        Log.w(TAG, "release parse failed: $e")
        null
    }

    /** "- **Title.** sentence" bullets from the release notes, five at most. */
    private fun highlights(body: String): List<Highlight> {
        val re = Regex("""^\s*[-*]\s+\*\*(.+?)\*\*\s*(.*)$""")
        val out = ArrayList<Highlight>()
        for (line in body.lines()) {
            val m = re.find(line) ?: continue
            val title = m.groupValues[1].replace("`", "").trim().trimEnd('.', ':')
            val text = m.groupValues[2].trim().replace("**", "").replace("`", "")
            if (title.isNotEmpty()) out.add(Highlight(title, text))
            if (out.size == 5) break
        }
        return out
    }

    private fun plainNotes(body: String): String =
        body.lines().filterNot { it.trimStart().startsWith("#") }
            .joinToString("\n").replace("**", "").replace("`", "").trim().take(800)

    private fun cacheFile(ctx: Context, pre: Boolean) = File(ctx.cacheDir, if (pre) CACHE_PRE_NAME else CACHE_NAME)

    private fun cache(ctx: Context, body: String, pre: Boolean) {
        try { cacheFile(ctx, pre).writeText(body) } catch (_: Exception) { }
    }

    private fun loadCached(ctx: Context, pre: Boolean): UpdateInfo? = try {
        val f = cacheFile(ctx, pre)
        if (f.isFile && f.length() <= MAX_JSON_BYTES) {
            f.inputStream().use { readBoundedText(it, MAX_JSON_BYTES) }?.let { parseRelease(ctx, it) }
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }

    // ── Download + install ───────────────────────────────────────────────

    fun canInstallPackages(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    private fun requestInstallPermission(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName)))
            } catch (_: Exception) { }
        }
    }

    fun cancelDownload() {
        interrupt.set(true)
        activeRunId.incrementAndGet()
        downloadJob?.cancel()
        downloadJob = null
        busy.set(false)
        _download.value = DownloadState.Idle
    }

    fun clearDownloadState() {
        _download.value = DownloadState.Idle
    }

    /** Clears [DownloadState.Installing] when the host resumes after user cancelled or exited installer. */
    fun onHostResume() {
        if (_download.value is DownloadState.Installing) {
            _download.value = DownloadState.Idle
        }
    }

    internal fun isBusy(): Boolean = busy.get()

    /**
     * Downloads the matching APK (progress on [download]), checks its size and sha256, then opens
     * Android's package installer. Without the "install unknown apps" grant it opens that settings
     * screen first and returns.
     */
    fun downloadAndInstall(activity: Activity, info: UpdateInfo) {
        val url = info.apkUrl
        if (url == null) {
            Toast.makeText(activity, "No download for this build in that release — opening the release page", Toast.LENGTH_LONG).show()
            openReleasePage(activity, info.pageUrl)
            return
        }
        if (info.hasMalformedDigest) {
            _download.value = DownloadState.Failed(info, "The release provided an invalid SHA-256 checksum; refusing to install.")
            return
        }
        if (!canInstallPackages(activity)) {
            Toast.makeText(activity, "Allow BeTermux to install apps, then tap Update again", Toast.LENGTH_LONG).show()
            requestInstallPermission(activity)
            return
        }
        if (!busy.compareAndSet(false, true)) return

        val app = activity.applicationContext
        val activityRef = WeakReference(activity)
        val runId = activeRunId.incrementAndGet()
        interrupt.set(false)
        _download.value = DownloadState.Downloading(info, 0L, info.apkSize, 0L)

        downloadJob = scope.launch {
            var partFile: File? = null
            try {
                val dir = File(app.cacheDir, DOWNLOAD_DIR).apply { mkdirs() }
                val canonicalDir = dir.canonicalFile
                dir.listFiles()?.forEach { runCatching { it.delete() } }

                val safeName = sanitizeApkFileName(info.apkName)
                val finalApk = File(canonicalDir, safeName).canonicalFile
                if (!finalApk.path.startsWith(canonicalDir.path + File.separator)) {
                    Log.w(TAG, "Refusing unsafe APK destination: ${finalApk.path}")
                    if (activeRunId.get() == runId) {
                        _download.value = DownloadState.Failed(info, "Invalid update file name.")
                    }
                    return@launch
                }
                val tempApk = File(canonicalDir, "$safeName.$runId.part").canonicalFile
                if (!tempApk.path.startsWith(canonicalDir.path + File.separator)) {
                    if (activeRunId.get() == runId) {
                        _download.value = DownloadState.Failed(info, "Invalid update file name.")
                    }
                    return@launch
                }
                partFile = tempApk

                val error = fetch(info, url, tempApk) { interrupt.get() || !isActive || activeRunId.get() != runId }
                if (interrupt.get() || !isActive || activeRunId.get() != runId) {
                    runCatching { tempApk.delete() }
                    if (activeRunId.get() == runId) _download.value = DownloadState.Idle
                    return@launch
                }

                if (error != null) {
                    runCatching { tempApk.delete() }
                    _download.value = DownloadState.Failed(info, error)
                    return@launch
                }

                if (finalApk.exists()) runCatching { finalApk.delete() }
                if (!tempApk.renameTo(finalApk)) {
                    runCatching { tempApk.delete() }
                    _download.value = DownloadState.Failed(info, "Could not finalize the downloaded update file.")
                    return@launch
                }
                partFile = null

                withContext(Dispatchers.Main) {
                    if (activeRunId.get() != runId) return@withContext
                    val host = activityRef.get()
                    if (host == null || host.isFinishing || host.isDestroyed) {
                        _download.value = DownloadState.Idle
                        return@withContext
                    }
                    _download.value = DownloadState.Installing(info)
                    install(host, finalApk)
                }
            } catch (_: CancellationException) {
                partFile?.let { runCatching { it.delete() } }
                if (activeRunId.get() == runId) _download.value = DownloadState.Idle
            } finally {
                if (activeRunId.get() == runId) {
                    busy.set(false)
                    downloadJob = null
                }
            }
        }
    }

    /** Returns null on success, else a short reason for the failed card. */
    private fun fetch(info: UpdateInfo, url: String, dest: File, isCancelled: () -> Boolean): String? {
        if (info.hasMalformedDigest) {
            return "The release provided an invalid SHA-256 checksum; refusing to install."
        }
        if (info.apkSize > MAX_APK_BYTES) {
            return "The update APK exceeds the ${MAX_APK_BYTES / (1024 * 1024)} MB safety limit."
        }
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.setRequestProperty("User-Agent", "BeTermux/${BuildConfig.VERSION_NAME}")
                val code = c.responseCode
                if (code == 403) {
                    return formatRateLimitMessage(
                        remaining = c.getHeaderField("X-RateLimit-Remaining"),
                        resetEpochSec = c.getHeaderField("X-RateLimit-Reset")?.toLongOrNull(),
                        nowEpochSec = System.currentTimeMillis() / 1000L,
                    )
                }
                if (code != 200) return "The server answered HTTP $code."
                // getContentLengthLong() is API 24+; minSdk is 21
                val contentLength = c.getHeaderField("Content-Length")?.toLongOrNull()?.takeIf { it > 0 }
                if (contentLength != null && contentLength > MAX_APK_BYTES) {
                    return "The update APK exceeds the ${MAX_APK_BYTES / (1024 * 1024)} MB safety limit."
                }
                val total = contentLength ?: info.apkSize
                val digest = MessageDigest.getInstance("SHA-256")
                var bytes = 0L
                var lastAt = System.currentTimeMillis()
                var lastBytes = 0L
                var rate = 0L
                c.inputStream.use { input ->
                    dest.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            if (isCancelled()) return "Cancelled."
                            val n = input.read(buf)
                            if (n < 0) break
                            bytes += n
                            if (bytes > MAX_APK_BYTES) {
                                return "The update APK exceeds the ${MAX_APK_BYTES / (1024 * 1024)} MB safety limit."
                            }
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            val now = System.currentTimeMillis()
                            if (now - lastAt >= 500) {
                                val inst = (bytes - lastBytes) * 1000 / (now - lastAt)
                                rate = if (rate == 0L) inst else (rate * 3 + inst) / 4
                                lastAt = now
                                lastBytes = bytes
                                if (_download.value is DownloadState.Downloading && !isCancelled()) {
                                    _download.value = DownloadState.Downloading(info, bytes, total, rate)
                                }
                            }
                        }
                    }
                }
                if (info.apkSize > 0 && bytes != info.apkSize) {
                    return "The download was incomplete ($bytes of ${info.apkSize} bytes)."
                }
                val sha = digest.digest().joinToString("") { "%02x".format(it) }
                if (info.apkSha256 != null) {
                    if (!sha.equals(info.apkSha256, ignoreCase = true)) {
                        Log.w(TAG, "sha256 mismatch: got $sha, release says ${info.apkSha256}")
                        return "The downloaded file did not match the release checksum."
                    }
                    Log.i(TAG, "downloaded ${info.apkName} ($bytes bytes, sha256 verified: $sha)")
                } else {
                    Log.w(TAG, "downloaded ${info.apkName} ($bytes bytes) WITHOUT release checksum (local sha256 $sha)")
                }
                return null
            } finally {
                c.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "download failed: $e")
            return "The download did not finish. Check the connection and try again."
        }
    }

    private fun install(activity: Activity, apk: File) {
        try {
            val uri = FileProvider.getUriForFile(activity, activity.packageName + FILE_PROVIDER_SUFFIX, apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "installer failed: $e")
            _download.value = DownloadState.Idle
            Toast.makeText(activity, "Could not open the installer", Toast.LENGTH_LONG).show()
            openReleasePage(activity, RELEASES_PAGE)
        }
    }

    fun openReleasePage(activity: Activity, url: String = RELEASES_PAGE) {
        try { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { }
    }
}

/** Semver precedence (build metadata ignored); "v" prefix allowed. */
internal object Version {
    fun clean(v: String): String = v.trim().removePrefix("v").removePrefix("V").substringBefore('+')

    fun compare(a: String, b: String): Int {
        val x = clean(a)
        val y = clean(b)
        val xn = x.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val yn = y.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(xn.size, yn.size)) {
            val d = xn.getOrElse(i) { 0 }.compareTo(yn.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        val xp = if ('-' in x) x.substringAfter('-') else ""
        val yp = if ('-' in y) y.substringAfter('-') else ""
        if (xp.isEmpty() && yp.isEmpty()) return 0
        if (xp.isEmpty()) return 1
        if (yp.isEmpty()) return -1
        val xi = xp.split('.')
        val yi = yp.split('.')
        for (i in 0 until maxOf(xi.size, yi.size)) {
            if (i >= xi.size) return -1
            if (i >= yi.size) return 1
            val xa = xi[i].toIntOrNull()
            val ya = yi[i].toIntOrNull()
            val d = when {
                xa != null && ya != null -> xa.compareTo(ya)
                xa != null -> -1
                ya != null -> 1
                else -> xi[i].compareTo(yi[i])
            }
            if (d != 0) return d
        }
        return 0
    }
}
