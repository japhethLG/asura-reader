package app.asura.reader.data.work

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.DailyTokenStatus
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class DailyTokenTrigger {
    CHAPTER_READ,
    APP_RESUME,
    BACKGROUND,
    MANUAL,
}

/** Pure UTC-day & account-eligibility claiming policy (JVM-testable). */
object DailyTokenPolicy {
    private val UTC_DAY = DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC)

    /** Failed auto attempts back off so a daily 403 can't loop on every resume. */
    const val AUTO_RETRY_COOLDOWN_MS = 30 * 60 * 1000L

    fun utcDayKey(now: Instant = Instant.now()): String = UTC_DAY.format(now)

    fun shouldAttemptClaim(
        signedIn: Boolean,
        autoClaimEnabled: Boolean,
        onlyOnRead: Boolean = true,
        hasPremium: Boolean = false,
        emailVerified: Boolean = true,
        lastClaimUtcDay: String,
        lastAttemptAt: Long = 0L,
        todayUtcDay: String = utcDayKey(),
        trigger: DailyTokenTrigger = DailyTokenTrigger.CHAPTER_READ,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!signedIn) return false
        val isManual = trigger == DailyTokenTrigger.MANUAL
        if (hasPremium && !isManual) return false
        if (!emailVerified) return false
        if (!isManual && !autoClaimEnabled) return false
        if (!isManual && onlyOnRead && trigger != DailyTokenTrigger.CHAPTER_READ) return false
        if (!isManual && lastClaimUtcDay == todayUtcDay) return false
        if (!isManual && nowMillis - lastAttemptAt < AUTO_RETRY_COOLDOWN_MS) return false
        // `token_features_disabled` no longer blocks: the claim endpoint is not gated by it
        // and background claims replay a chapter read before POSTing.
        return true
    }

    fun isDisabledError(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val m = message.lowercase()
        return "disabled" in m || "unavailable" in m || "403" in m
    }
}

class DailyTokenWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        (applicationContext as? Application)?.let(Graph::init)
        val result = DailyTokenClaimer.claimIfEligible(
            context = applicationContext,
            trigger = DailyTokenTrigger.BACKGROUND,
            notifyIfClaimed = true,
        )
        return if (result?.error != null && !result.claimedToday && !DailyTokenPolicy.isDisabledError(result.error)) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}

object DailyTokenClaimer {
    private const val WORK_NAME = "asura-daily-token-claim"
    private val mutex = Mutex()

    fun syncSchedule(context: Context) {
        val manager = WorkManager.getInstance(context)
        val session = Graph.accountPrefs.current
        val settings = Graph.appPrefs.current
        val shouldScheduleBackground = session != null &&
            settings.autoClaimDailyToken &&
            !settings.dailyTokenOnlyOnRead &&
            !session.hasPremium &&
            session.emailVerified

        if (!shouldScheduleBackground) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<DailyTokenWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        manager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    /**
     * Claims today's free Asura token when the daily gate allows it. Before POSTing, it
     * replays the same chapter-read registration the website sends (`views/session` with a
     * device fingerprint, `views/chapter`, cloud read marker) for the latest chapter, then
     * refreshes the session flags so changes to `token_features_disabled` are picked up.
     *
     * The claim endpoint is attempted even when `token_features_disabled` is set: that flag
     * hides the website UI and blocks balance/status, but the server still accepts a claim.
     */
    suspend fun claimIfEligible(
        context: Context,
        trigger: DailyTokenTrigger = DailyTokenTrigger.APP_RESUME,
        notifyIfClaimed: Boolean = false,
    ): DailyTokenStatus? = mutex.withLock {
        val settings = Graph.appPrefs.current
        var session = Graph.accountPrefs.current ?: return@withLock null
        val today = DailyTokenPolicy.utcDayKey()
        val now = System.currentTimeMillis()

        if (!DailyTokenPolicy.shouldAttemptClaim(
                signedIn = true,
                autoClaimEnabled = settings.autoClaimDailyToken,
                onlyOnRead = settings.dailyTokenOnlyOnRead,
                hasPremium = session.hasPremium,
                emailVerified = session.emailVerified,
                lastClaimUtcDay = settings.lastTokenClaimUtcDay,
                lastAttemptAt = settings.lastTokenAttemptAt,
                todayUtcDay = today,
                trigger = trigger,
                nowMillis = now,
            )
        ) {
            return@withLock null
        }

        return@withLock withContext(Dispatchers.IO) {
            // Stamp the attempt before any network call so failures share one cooldown.
            Graph.appPrefs.update { it.copy(lastTokenAttemptAt = now) }

            // Replay the website's read registration for the latest chapter so the claim is
            // always preceded by the same chapter-read signals, even when the app was in
            // the background or opened from a cold start.
            runCatching { Graph.repo.simulateChapterRead() }
            session = Graph.repo.refreshSessionFlags() ?: session

            if (!session.emailVerified) {
                return@withContext DailyTokenStatus(
                    claimedToday = false,
                    balance = Graph.appPrefs.current.lastKnownTokenBalance.coerceAtLeast(0),
                    justClaimed = false,
                    error = "Verify your email on asurascans.com to claim daily tokens.",
                )
            }
            if (session.hasPremium && trigger != DailyTokenTrigger.MANUAL) {
                return@withContext null
            }

            runCatching { Graph.repo.claimDailyTokenIfNeeded() }
                .fold(
                    onSuccess = { status ->
                        if (status.justClaimed) {
                            Graph.appPrefs.update {
                                it.copy(
                                    lastTokenClaimUtcDay = today,
                                    lastTokenClaimAt = System.currentTimeMillis(),
                                    lastKnownTokenBalance = status.balance,
                                )
                            }
                            if (notifyIfClaimed && Graph.appPrefs.current.notifyDailyToken) {
                                AppNotifications.notifyDailyTokenClaimed(context, status.balance)
                            }
                        } else {
                            Graph.appPrefs.update { it.copy(lastKnownTokenBalance = status.balance) }
                        }
                        status
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "Could not claim daily token."
                        DailyTokenStatus(
                            claimedToday = false,
                            balance = Graph.appPrefs.current.lastKnownTokenBalance.coerceAtLeast(0),
                            justClaimed = false,
                            error = if (DailyTokenPolicy.isDisabledError(msg)) {
                                "No daily token available right now — already claimed today or token features are paused."
                            } else {
                                msg
                            },
                        )
                    },
                )
        }
    }

    fun clearLocalClaimState() {
        Graph.appPrefs.update {
            it.copy(
                lastTokenClaimUtcDay = "",
                lastTokenClaimAt = 0L,
                lastTokenAttemptAt = 0L,
                lastKnownTokenBalance = -1,
            )
        }
    }
}
