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

    fun utcDayKey(now: Instant = Instant.now()): String = UTC_DAY.format(now)

    fun shouldAttemptClaim(
        signedIn: Boolean,
        autoClaimEnabled: Boolean,
        onlyOnRead: Boolean = true,
        hasPremium: Boolean = false,
        emailVerified: Boolean = true,
        tokenFeaturesDisabled: Boolean = false,
        lastClaimUtcDay: String,
        todayUtcDay: String = utcDayKey(),
        trigger: DailyTokenTrigger = DailyTokenTrigger.CHAPTER_READ,
    ): Boolean {
        if (!signedIn) return false
        val isManual = trigger == DailyTokenTrigger.MANUAL
        if (hasPremium && !isManual) return false
        if (!emailVerified) return false
        if (!isManual && !autoClaimEnabled) return false
        if (!isManual && onlyOnRead && trigger != DailyTokenTrigger.CHAPTER_READ) return false
        if (!isManual && lastClaimUtcDay == todayUtcDay) return false
        // When token_features_disabled is set, NEVER call /api/tokens/* in background/app-resume.
        // Only allow a fresh session re-check right after the user actually reads a chapter (or manual tap).
        if (tokenFeaturesDisabled && trigger != DailyTokenTrigger.CHAPTER_READ && !isManual) {
            return false
        }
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
            session.emailVerified &&
            !session.tokenFeaturesDisabled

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
     * Checks account eligibility (including `token_features_disabled` and `email_verified`)
     * and claims today's free Asura token when permitted.
     *
     * On [DailyTokenTrigger.CHAPTER_READ] (or [DailyTokenTrigger.MANUAL]), if the account was
     * previously flagged `token_features_disabled`, refreshes `/api/auth/refresh` first so
     * newly unlocked token features after reading a chapter are picked up immediately.
     */
    suspend fun claimIfEligible(
        context: Context,
        trigger: DailyTokenTrigger = DailyTokenTrigger.APP_RESUME,
        notifyIfClaimed: Boolean = false,
    ): DailyTokenStatus? = mutex.withLock {
        val settings = Graph.appPrefs.current
        var session = Graph.accountPrefs.current ?: return@withLock null
        val today = DailyTokenPolicy.utcDayKey()

        if (!DailyTokenPolicy.shouldAttemptClaim(
                signedIn = true,
                autoClaimEnabled = settings.autoClaimDailyToken,
                onlyOnRead = settings.dailyTokenOnlyOnRead,
                hasPremium = session.hasPremium,
                emailVerified = session.emailVerified,
                tokenFeaturesDisabled = session.tokenFeaturesDisabled,
                lastClaimUtcDay = settings.lastTokenClaimUtcDay,
                todayUtcDay = today,
                trigger = trigger,
            )
        ) {
            return@withLock null
        }

        return@withLock withContext(Dispatchers.IO) {
            // If previously flagged token_features_disabled, refresh session right after chapter read
            // (or manual tap) to check whether the server has re-enabled token features.
            if (session.tokenFeaturesDisabled || trigger == DailyTokenTrigger.MANUAL) {
                session = Graph.repo.refreshSessionFlags() ?: session
            }

            if (session.tokenFeaturesDisabled) {
                syncSchedule(context)
                return@withContext DailyTokenStatus(
                    claimedToday = false,
                    balance = settings.lastKnownTokenBalance.coerceAtLeast(0),
                    justClaimed = false,
                    error = "Token features are currently paused on this account. Keep reading chapters to unlock.",
                )
            }
            if (!session.emailVerified) {
                return@withContext DailyTokenStatus(
                    claimedToday = false,
                    balance = settings.lastKnownTokenBalance.coerceAtLeast(0),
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
                        if (status.claimedToday) {
                            Graph.appPrefs.update {
                                it.copy(
                                    lastTokenClaimUtcDay = today,
                                    lastTokenClaimAt = if (status.justClaimed || it.lastTokenClaimAt == 0L) {
                                        System.currentTimeMillis()
                                    } else {
                                        it.lastTokenClaimAt
                                    },
                                    lastKnownTokenBalance = status.balance,
                                )
                            }
                            if (status.justClaimed && notifyIfClaimed && Graph.appPrefs.current.notifyDailyToken) {
                                AppNotifications.notifyDailyTokenClaimed(context, status.balance)
                            }
                        } else {
                            Graph.appPrefs.update { it.copy(lastKnownTokenBalance = status.balance) }
                        }
                        status
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "Could not claim daily token."
                        if (DailyTokenPolicy.isDisabledError(msg)) {
                            Graph.accountPrefs.save(session.copy(tokenFeaturesDisabled = true))
                            syncSchedule(context)
                        }
                        DailyTokenStatus(
                            claimedToday = false,
                            balance = settings.lastKnownTokenBalance.coerceAtLeast(0),
                            justClaimed = false,
                            error = msg,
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
                lastKnownTokenBalance = -1,
            )
        }
    }
}
