package com.betermux.features

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import com.termux.R
import com.termux.app.TermuxActivity
import com.termux.shared.notification.NotificationUtils
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

data class AgyBucket(
    val id: String,
    val name: String,
    val description: String,
    val window: String,
    val remainingFraction: Double,
    val resetTimeIso: String?,
    val disabled: Boolean
)

data class AgyModelGroup(
    val name: String,
    val description: String,
    val buckets: List<AgyBucket>
)

data class AgyDailyBudget(
    val targetDays: Int,
    val selectedBucketId: String,
    val groupName: String,
    val weeklyRemainingFraction: Double,
    val dailyBudgetFraction: Double,
    val usedTodayFraction: Double,
    val remainingTodayFraction: Double,
    val isDailyLimitReached: Boolean,
    val resetTimeIso: String?
)

data class AntigravityQuotaState(
    val isLoading: Boolean = false,
    val isCliInstalled: Boolean = false,
    val isLoggedIn: Boolean = false,
    val groups: List<AgyModelGroup> = emptyList(),
    val budget: AgyDailyBudget? = null,
    val targetDays: Int = 6,
    val selectedBucketId: String = "gemini-weekly",
    val notificationsEnabled: Boolean = true,
    val lastUpdatedMs: Long? = null,
    val errorMessage: String? = null
)

internal data class BudgetComputationResult(
    val budget: AgyDailyBudget,
    val dayStartRemaining: Double,
    val baselineUpdated: Boolean
)

private fun finiteFractionOrZero(raw: Double): Double =
    if (raw.isFinite()) raw.coerceIn(0.0, 1.0) else 0.0

internal fun parseIsoTimestampToEpochMillis(iso: String?): Long? {
    val trimmed = iso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return try {
        OffsetDateTime.parse(trimmed).toInstant().toEpochMilli()
    } catch (_: Exception) {
        try {
            Instant.parse(trimmed).toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }
}

internal fun isSameQuotaCycle(storedResetTime: String?, currentResetTime: String?): Boolean {
    val stored = storedResetTime?.trim()?.takeIf { it.isNotEmpty() } ?: return true
    val current = currentResetTime?.trim()?.takeIf { it.isNotEmpty() } ?: return true
    val storedMs = parseIsoTimestampToEpochMillis(stored)
    val currentMs = parseIsoTimestampToEpochMillis(current)
    return if (storedMs != null && currentMs != null) {
        Instant.ofEpochMilli(storedMs).epochSecond == Instant.ofEpochMilli(currentMs).epochSecond
    } else {
        stored == current
    }
}

internal fun parseAgyUsageJson(rawOutput: String): Result<List<AgyModelGroup>> {
    val jsonStart = rawOutput.indexOf('{')
    if (jsonStart < 0) {
        return Result.failure(IllegalStateException(rawOutput.trim().ifEmpty { "Empty output from agy usage" }))
    }
    return try {
        val root = JSONObject(rawOutput.substring(jsonStart))
        val status = root.optString("status", "")
        if (status.isNotEmpty() && !status.equals("SUCCESS", ignoreCase = true)) {
            val err = root.optString("error", root.optString("response", "Not signed in"))
            return Result.failure(IllegalStateException(err.ifBlank { "agy usage failed ($status)" }))
        }
        val command = root.optJSONObject("command")
            ?: return Result.failure(IllegalStateException("Missing command payload"))
        val data = command.optJSONObject("data")
            ?: return Result.failure(IllegalStateException("Missing usage data"))
        val groupsArr = data.optJSONArray("groups")
            ?: return Result.failure(IllegalStateException("Missing quota groups"))

        val groups = buildList {
            for (i in 0 until groupsArr.length()) {
                val g = groupsArr.optJSONObject(i) ?: continue
                val bucketsArr = g.optJSONArray("buckets")
                val buckets = buildList {
                    if (bucketsArr != null) {
                        for (j in 0 until bucketsArr.length()) {
                            val b = bucketsArr.optJSONObject(j) ?: continue
                            add(
                                AgyBucket(
                                    id = b.optString("id", ""),
                                    name = b.optString("name", ""),
                                    description = b.optString("description", ""),
                                    window = b.optString("window", ""),
                                    remainingFraction = finiteFractionOrZero(b.optDouble("remaining_fraction", 0.0)),
                                    resetTimeIso = b.optString("reset_time", "").takeIf { it.isNotBlank() },
                                    disabled = b.optBoolean("disabled", false)
                                )
                            )
                        }
                    }
                }
                add(
                    AgyModelGroup(
                        name = g.optString("name", "Models"),
                        description = g.optString("description", ""),
                        buckets = buckets
                    )
                )
            }
        }
        Result.success(groups)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

internal fun computeDailyBudget(
    bucket: AgyBucket,
    groupName: String,
    targetDays: Int,
    todayKey: String,
    storedDateKey: String?,
    storedCycleResetTime: String?,
    storedDayStartRemaining: Double?
): BudgetComputationResult {
    val clampedDays = targetDays.coerceIn(1, 7)
    val safeRemaining = finiteFractionOrZero(bucket.remainingFraction)
    val safeStoredBaseline = storedDayStartRemaining?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
    val sameDay = storedDateKey == todayKey
    val sameCycle = isSameQuotaCycle(storedCycleResetTime, bucket.resetTimeIso)
    val needsNewBaseline = !sameDay || !sameCycle || safeStoredBaseline == null || safeRemaining > safeStoredBaseline

    val dayStartRemaining = if (needsNewBaseline) safeRemaining else safeStoredBaseline!!
    val dailyBudgetFraction = 1.0 / clampedDays.toDouble()
    val usedTodayFraction = (dayStartRemaining - safeRemaining).coerceIn(0.0, 1.0)
    val remainingTodayFraction = (dailyBudgetFraction - usedTodayFraction).coerceIn(0.0, 1.0)
    val isDailyLimitReached = usedTodayFraction >= dailyBudgetFraction - 0.0005 || safeRemaining <= 0.0001

    return BudgetComputationResult(
        budget = AgyDailyBudget(
            targetDays = clampedDays,
            selectedBucketId = bucket.id,
            groupName = groupName,
            weeklyRemainingFraction = safeRemaining,
            dailyBudgetFraction = dailyBudgetFraction,
            usedTodayFraction = usedTodayFraction,
            remainingTodayFraction = remainingTodayFraction,
            isDailyLimitReached = isDailyLimitReached,
            resetTimeIso = bucket.resetTimeIso
        ),
        dayStartRemaining = dayStartRemaining,
        baselineUpdated = needsNewBaseline
    )
}

internal const val POLL_BASE_INTERVAL_MS = 120_000L
internal const val POLL_MAX_BACKOFF_MS = 1_800_000L

internal fun computePollDelayMs(
    consecutiveFailures: Int,
    baseIntervalMs: Long = POLL_BASE_INTERVAL_MS,
    maxIntervalMs: Long = POLL_MAX_BACKOFF_MS,
): Long {
    if (consecutiveFailures <= 0) return baseIntervalMs
    val shift = consecutiveFailures.coerceAtMost(20)
    val multiplier = 1L shl shift
    val scaled = if (baseIntervalMs > maxIntervalMs / multiplier) {
        maxIntervalMs
    } else {
        baseIntervalMs * multiplier
    }
    return scaled.coerceIn(baseIntervalMs, maxIntervalMs)
}

object AntigravityQuotaManager {
    private const val PREFS_NAME = "betermux_agy_quota"
    private const val KEY_TARGET_DAYS = "target_days"
    private const val KEY_SELECTED_BUCKET = "selected_bucket_id"
    private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
    private const val KEY_DAY_DATE = "day_date"
    private const val KEY_CYCLE_RESET_TIME = "cycle_reset_time"
    private const val KEY_DAY_START_REMAINING = "day_start_remaining" // legacy Float key
    private const val KEY_DAY_START_REMAINING_BITS = "day_start_remaining_bits" // exact Double IEEE-754 bits
    private const val KEY_NOTIFIED_DATE = "notified_day_date"

    private const val CHANNEL_ID = "betermux_agy_quota"
    private const val CHANNEL_NAME = "Antigravity Daily Quota"
    private const val NOTIFICATION_ID = 4208

    private val _state = MutableStateFlow(AntigravityQuotaState())
    val state: StateFlow<AntigravityQuotaState> = _state.asStateFlow()

    private val pollingLock = Any()
    private var pollingJob: Job? = null
    private var pollingScopeRef: WeakReference<CoroutineScope>? = null
    private var pollingAppContext: Context? = null
    private var pollingDesired = false
    private var pollingPaused = false
    private var pollingGeneration = 0L
    private var consecutiveFailures = 0

    @Volatile
    private var initialized = false
    private val refreshInFlight = AtomicBoolean(false)

    fun init(context: Context) {
        val prefs = prefs(context)
        val cliInstalled = findAgyBinary() != null
        if (!initialized) {
            initialized = true
            _state.value = _state.value.copy(
                isCliInstalled = cliInstalled,
                targetDays = prefs.getInt(KEY_TARGET_DAYS, 6).coerceIn(1, 7),
                selectedBucketId = prefs.getString(KEY_SELECTED_BUCKET, "gemini-weekly") ?: "gemini-weekly",
                notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
            )
        } else {
            _state.value = _state.value.copy(isCliInstalled = cliInstalled)
        }
    }

    fun startPolling(context: Context, scope: CoroutineScope) {
        init(context)
        val appContext = context.applicationContext
        val jobToStart: Job? = synchronized(pollingLock) {
            pollingAppContext = appContext
            pollingDesired = true
            val sameScope = pollingScopeRef?.get() === scope
            if (sameScope && pollingJob?.isActive == true && !pollingPaused) {
                return
            }
            pollingScopeRef = WeakReference(scope)
            if (pollingPaused) {
                cancelPollingJobLocked()
                return
            }
            preparePollingJobLocked(appContext, scope)
        }
        jobToStart?.start()
    }

    fun pausePolling() {
        synchronized(pollingLock) {
            pollingPaused = true
            cancelPollingJobLocked()
        }
    }

    fun resumePolling() {
        val jobToStart: Job? = synchronized(pollingLock) {
            pollingPaused = false
            if (!pollingDesired) return
            if (pollingJob?.isActive == true) return
            val ctx = pollingAppContext ?: return
            val scope = pollingScopeRef?.get() ?: return
            if (!scope.isActive) return
            preparePollingJobLocked(ctx, scope)
        }
        jobToStart?.start()
    }

    fun stopPolling() {
        synchronized(pollingLock) {
            pollingDesired = false
            pollingPaused = false
            cancelPollingJobLocked()
            pollingScopeRef = null
        }
    }

    private fun preparePollingJobLocked(appContext: Context, scope: CoroutineScope): Job {
        cancelPollingJobLocked()
        val gen = ++pollingGeneration
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                while (isActive) {
                    val active = synchronized(pollingLock) {
                        gen == pollingGeneration && pollingDesired && !pollingPaused
                    }
                    if (!active) break
                    refreshInternal(appContext, isManual = false)
                    val delayMs = synchronized(pollingLock) {
                        if (gen != pollingGeneration || !pollingDesired || pollingPaused) {
                            -1L
                        } else {
                            computePollDelayMs(consecutiveFailures)
                        }
                    }
                    if (delayMs < 0L) break
                    delay(delayMs)
                }
            } finally {
                synchronized(pollingLock) {
                    if (gen == pollingGeneration) {
                        pollingJob = null
                    }
                }
            }
        }
        pollingJob = job
        return job
    }

    private fun cancelPollingJobLocked() {
        pollingGeneration++
        val job = pollingJob
        pollingJob = null
        job?.cancel()
    }

    suspend fun refresh(context: Context) {
        refreshInternal(context, isManual = true)
    }

    private suspend fun refreshInternal(context: Context, isManual: Boolean): Boolean {
        init(context)
        if (isManual) {
            synchronized(pollingLock) {
                consecutiveFailures = 0
            }
        }
        if (!refreshInFlight.compareAndSet(false, true)) return false
        var succeeded = false
        var cancelled = false
        try {
            val agyBin = findAgyBinary()
            if (agyBin == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isCliInstalled = false,
                    isLoggedIn = false,
                    errorMessage = "agy CLI not found in ~/.local/bin or \$PREFIX/bin"
                )
                return false
            }

            _state.value = _state.value.copy(isLoading = true, isCliInstalled = true, errorMessage = null)

            val execResult = withContext(Dispatchers.IO) {
                runAgyCommand(agyBin, listOf("usage", "--json"))
            }

            execResult.fold(
                onSuccess = { output ->
                    val parsed = parseAgyUsageJson(output)
                    parsed.fold(
                        onSuccess = { groups ->
                            succeeded = true
                            val budget = recalculateAndPersist(context, groups)
                            _state.value = _state.value.copy(
                                isLoading = false,
                                isCliInstalled = true,
                                isLoggedIn = true,
                                groups = groups,
                                budget = budget,
                                lastUpdatedMs = System.currentTimeMillis(),
                                errorMessage = null
                            )
                            maybeNotifyDailyLimit(context, budget)
                        },
                        onFailure = { err ->
                            val msg = cleanAgyError(err.message ?: "Unable to parse usage")
                            val looksLoggedOut = looksLikeAuthError(msg)
                            _state.value = _state.value.copy(
                                isLoading = false,
                                isLoggedIn = !looksLoggedOut && _state.value.isLoggedIn,
                                errorMessage = msg
                            )
                        }
                    )
                },
                onFailure = { err ->
                    val msg = cleanAgyError(err.message ?: "Unable to fetch usage")
                    val looksLoggedOut = looksLikeAuthError(msg)
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isLoggedIn = !looksLoggedOut && _state.value.isLoggedIn,
                        errorMessage = msg
                    )
                }
            )
            return succeeded
        } catch (e: kotlinx.coroutines.CancellationException) {
            cancelled = true
            _state.value = _state.value.copy(isLoading = false)
            throw e
        } finally {
            if (!cancelled) {
                synchronized(pollingLock) {
                    consecutiveFailures = if (succeeded) 0 else (consecutiveFailures + 1).coerceAtMost(20)
                }
            }
            refreshInFlight.set(false)
        }
    }

    private fun looksLikeAuthError(msg: String): Boolean =
        msg.contains("login", ignoreCase = true) ||
            msg.contains("auth", ignoreCase = true) ||
            msg.contains("sign in", ignoreCase = true) ||
            msg.contains("token", ignoreCase = true)

    private fun cleanAgyErrorOrBlank(raw: String): String =
        raw.lines()
            .filterNot { it.contains("logging before google.Init", ignoreCase = true) }
            .joinToString("\n")
            .trim()

    private fun cleanAgyError(raw: String): String =
        cleanAgyErrorOrBlank(raw)
            .ifEmpty { "Unable to fetch usage; tap refresh to retry" }

    suspend fun logout(context: Context): Boolean {
        val agyBin = findAgyBinary() ?: return false
        val ok = withContext(Dispatchers.IO) {
            runAgyCommand(agyBin, listOf("logout")).isSuccess
        }
        if (ok) {
            prefs(context).edit()
                .remove(KEY_DAY_START_REMAINING_BITS)
                .remove(KEY_DAY_START_REMAINING)
                .remove(KEY_CYCLE_RESET_TIME)
                .remove(KEY_DAY_DATE)
                .remove(KEY_NOTIFIED_DATE)
                .apply()
            _state.value = _state.value.copy(
                isLoggedIn = false,
                groups = emptyList(),
                budget = null,
                lastUpdatedMs = null,
                errorMessage = "Signed out"
            )
        }
        return ok
    }

    fun setTargetDays(context: Context, days: Int) {
        val clamped = days.coerceIn(1, 7)
        prefs(context).edit().putInt(KEY_TARGET_DAYS, clamped).apply()
        val cur = _state.value
        _state.value = cur.copy(targetDays = clamped)
        if (cur.groups.isNotEmpty()) {
            val budget = recalculateAndPersist(context, cur.groups)
            _state.value = _state.value.copy(budget = budget)
            maybeNotifyDailyLimit(context, budget)
        }
    }

    fun setSelectedBucketId(context: Context, bucketId: String) {
        prefs(context).edit().putString(KEY_SELECTED_BUCKET, bucketId).apply()
        val cur = _state.value
        _state.value = cur.copy(selectedBucketId = bucketId)
        if (cur.groups.isNotEmpty()) {
            val budget = recalculateAndPersist(context, cur.groups)
            _state.value = _state.value.copy(budget = budget)
            maybeNotifyDailyLimit(context, budget)
        }
    }

    fun setNotificationsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
        _state.value = _state.value.copy(notificationsEnabled = enabled)
    }

    fun resetTodayBaseline(context: Context) {
        val cur = _state.value
        val match = findSelectedBucket(cur.groups, cur.selectedBucketId) ?: return
        val today = todayDateKey()
        val safeRemaining = finiteFractionOrZero(match.second.remainingFraction)
        prefs(context).edit()
            .putString(KEY_DAY_DATE, today)
            .putString(KEY_CYCLE_RESET_TIME, match.second.resetTimeIso ?: "")
            .putLong(KEY_DAY_START_REMAINING_BITS, java.lang.Double.doubleToRawLongBits(safeRemaining))
            .remove(KEY_DAY_START_REMAINING)
            .remove(KEY_NOTIFIED_DATE)
            .apply()
        val budget = recalculateAndPersist(context, cur.groups)
        _state.value = _state.value.copy(budget = budget)
    }

    internal fun readStoredBaseline(prefs: SharedPreferences): Double? {
        if (prefs.contains(KEY_DAY_START_REMAINING_BITS)) {
            val value = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_DAY_START_REMAINING_BITS, 0L))
            return value.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
        }
        if (prefs.contains(KEY_DAY_START_REMAINING)) {
            val value = prefs.getFloat(KEY_DAY_START_REMAINING, 1f).toDouble()
            return value.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
        }
        return null
    }

    private fun recalculateAndPersist(context: Context, groups: List<AgyModelGroup>): AgyDailyBudget? {
        val cur = _state.value
        val match = findSelectedBucket(groups, cur.selectedBucketId) ?: return null
        val (groupName, bucket) = match
        val prefs = prefs(context)
        val today = todayDateKey()
        val storedDate = prefs.getString(KEY_DAY_DATE, null)
        val storedCycle = prefs.getString(KEY_CYCLE_RESET_TIME, null)?.takeIf { it.isNotBlank() }
        val hadLegacyBaseline = !prefs.contains(KEY_DAY_START_REMAINING_BITS) && prefs.contains(KEY_DAY_START_REMAINING)
        val storedBaseline = readStoredBaseline(prefs)

        val computed = computeDailyBudget(
            bucket = bucket,
            groupName = groupName,
            targetDays = cur.targetDays,
            todayKey = today,
            storedDateKey = storedDate,
            storedCycleResetTime = storedCycle,
            storedDayStartRemaining = storedBaseline
        )

        if (computed.baselineUpdated || hadLegacyBaseline) {
            prefs.edit()
                .putString(KEY_DAY_DATE, today)
                .putString(KEY_CYCLE_RESET_TIME, bucket.resetTimeIso ?: "")
                .putLong(
                    KEY_DAY_START_REMAINING_BITS,
                    java.lang.Double.doubleToRawLongBits(computed.dayStartRemaining)
                )
                .remove(KEY_DAY_START_REMAINING)
                .apply()
        }
        return computed.budget
    }

    private fun findSelectedBucket(
        groups: List<AgyModelGroup>,
        selectedBucketId: String
    ): Pair<String, AgyBucket>? {
        for (g in groups) {
            val exact = g.buckets.firstOrNull { it.id == selectedBucketId }
            if (exact != null) return g.name to exact
        }
        for (g in groups) {
            val weekly = g.buckets.firstOrNull { it.window == "weekly" }
            if (weekly != null) return g.name to weekly
        }
        val firstGroup = groups.firstOrNull() ?: return null
        val firstBucket = firstGroup.buckets.firstOrNull() ?: return null
        return firstGroup.name to firstBucket
    }

    private fun maybeNotifyDailyLimit(context: Context, budget: AgyDailyBudget?) {
        if (budget == null || !_state.value.notificationsEnabled || !budget.isDailyLimitReached) return
        val prefs = prefs(context)
        val today = todayDateKey()
        if (prefs.getString(KEY_NOTIFIED_DATE, null) == today) return

        prefs.edit().putString(KEY_NOTIFIED_DATE, today).apply()
        postDailyLimitNotification(context, budget)
    }

    private fun postDailyLimitNotification(context: Context, budget: AgyDailyBudget) {
        try {
            NotificationUtils.setupNotificationChannel(
                context,
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val intent = Intent(context, TermuxActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val contentIntent = PendingIntent.getActivity(context, NOTIFICATION_ID, intent, flags)
            val usedPct = (budget.usedTodayFraction * 100.0).roundToInt()
            val dailyPct = (budget.dailyBudgetFraction * 100.0).roundToInt()
            val weeklyPct = (budget.weeklyRemainingFraction * 100.0).roundToInt()

            val builder = NotificationUtils.geNotificationBuilder(
                context,
                CHANNEL_ID,
                NotificationManager.IMPORTANCE_DEFAULT,
                "Antigravity daily quota reached",
                "Used $usedPct% today ($dailyPct%/day for ${budget.targetDays}-day plan). Weekly left: $weeklyPct%.",
                null,
                contentIntent,
                null,
                NotificationUtils.NOTIFICATION_MODE_SOUND_AND_VIBRATE
            ) ?: return

            builder.setSmallIcon(R.drawable.ic_service_notification)
            builder.setAutoCancel(true)
            NotificationUtils.getNotificationManager(context)?.notify(NOTIFICATION_ID, builder.build())
        } catch (_: Exception) {
            // Ignore notification failures on restricted devices
        }
    }

    private fun findAgyBinary(): File? {
        val homeBin = File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".local/bin/agy")
        if (homeBin.exists() && homeBin.canExecute()) return homeBin
        val usrBin = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "agy")
        if (usrBin.exists() && usrBin.canExecute()) return usrBin
        return null
    }

    private fun runAgyCommand(agyBin: File, args: List<String>): Result<String> {
        var process: Process? = null
        var stdoutThread: Thread? = null
        var stderrThread: Thread? = null
        val stdoutRef = AtomicReference("")
        val stderrRef = AtomicReference("")
        val stdoutError = AtomicReference<Throwable?>(null)

        return try {
            val pb = ProcessBuilder(listOf(agyBin.absolutePath) + args)
            val env = pb.environment()
            env["HOME"] = TermuxConstants.TERMUX_HOME_DIR_PATH
            env["PREFIX"] = TermuxConstants.TERMUX_PREFIX_DIR_PATH
            env["TMPDIR"] = TermuxConstants.TERMUX_TMP_PREFIX_DIR_PATH
            env["LD_LIBRARY_PATH"] = TermuxConstants.TERMUX_LIB_PREFIX_DIR_PATH
            env["PATH"] = "${TermuxConstants.TERMUX_HOME_DIR_PATH}/.local/bin:${TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH}:${env["PATH"] ?: ""}"
            val proc = pb.start()
            process = proc

            runCatching { proc.outputStream.close() }

            stdoutThread = Thread {
                try {
                    stdoutRef.set(proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                } catch (t: Throwable) {
                    stdoutError.set(t)
                }
            }.apply {
                name = "agy-stdout-reader"
                isDaemon = true
                start()
            }

            stderrThread = Thread {
                try {
                    stderrRef.set(proc.errorStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                } catch (_: Throwable) {
                    // Best-effort drain; ignore stream close errors on destroy/timeout.
                }
            }.apply {
                name = "agy-stderr-reader"
                isDaemon = true
                start()
            }

            val finished = proc.waitFor(20, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                runCatching { proc.inputStream.close() }
                runCatching { proc.errorStream.close() }
                runCatching { stdoutThread.join(1_000L) }
                runCatching { stderrThread.join(1_000L) }
                return Result.failure(IllegalStateException("Timed out waiting for agy after 20s"))
            }

            runCatching { stdoutThread.join(2_000L) }
            runCatching { stderrThread.join(2_000L) }

            val stdout = stdoutRef.get()
            val stderr = stderrRef.get()
            if (proc.exitValue() == 0) {
                stdoutError.get()?.let { return Result.failure(it) }
                Result.success(stdout)
            } else {
                val errMsg = cleanAgyErrorOrBlank(stderr)
                    .ifEmpty { cleanAgyErrorOrBlank(stdout) }
                    .ifEmpty { "agy exited with ${proc.exitValue()}" }
                Result.failure(IllegalStateException(errMsg))
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            process?.destroyForcibly()
            Result.failure(IllegalStateException("Interrupted while waiting for agy", e))
        } catch (e: Exception) {
            process?.destroyForcibly()
            Result.failure(e)
        } finally {
            process?.let { proc ->
                runCatching { proc.outputStream.close() }
                runCatching { proc.inputStream.close() }
                runCatching { proc.errorStream.close() }
                if (proc.isAlive) {
                    proc.destroyForcibly()
                }
            }
            stdoutThread?.takeIf { it.isAlive }?.let { runCatching { it.join(500L) } }
            stderrThread?.takeIf { it.isAlive }?.let { runCatching { it.join(500L) } }
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Always use UTC date boundaries so daily baselines stay stable across device timezone changes.
    internal fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        formatter.timeZone = TimeZone.getTimeZone("UTC")
        return formatter.format(Date(nowMs))
    }
}
