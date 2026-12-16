package app.asura.reader.data.work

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

/** Pure UTC-day claiming gate so JVM tests can verify daily rollover logic cleanly. */
object DailyTokenPolicy {
    private val UTC_DAY = DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC)

    fun utcDayKey(now: Instant = Instant.now()): String = UTC_DAY.format(now)

    fun shouldAttemptClaim(
        signedIn: Boolean,
        autoClaimEnabled: Boolean,
        lastClaimUtcDay: String,
        todayUtcDay: String = utcDayKey(),
        force: Boolean = false,
    ): Boolean {
        if (!signedIn) return false
        if (!force && !autoClaimEnabled) return false
        if (!force && lastClaimUtcDay == todayUtcDay) return false
        return true
    }
}

class DailyTokenWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        (applicationContext as? android.app.Application)?.let(Graph::init)
        val result = DailyTokenClaimer.claimIfEligible(
            context = applicationContext,
            force = false,
            notifyIfClaimed = true,
        )
        return if (result?.error != null && !result.claimedToday) {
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
        val signedIn = Graph.accountPrefs.current != null
        val enabled = Graph.appPrefs.current.autoClaimDailyToken
        if (!signedIn || !enabled) {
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
     * Checks whether today's free Asura token is still unclaimed and claims it automatically.
     * Safe to call on every app resume, sign-in, or background tick: skips network traffic
     * immediately once already claimed for the current UTC day unless [force] is true.
     */
    suspend fun claimIfEligible(
        context: Context,
        force: Boolean = false,
        notifyIfClaimed: Boolean = false,
    ): DailyTokenStatus? = mutex.withLock {
        val settings = Graph.appPrefs.current
        val signedIn = Graph.accountPrefs.current != null
        val today = DailyTokenPolicy.utcDayKey()

        if (!DailyTokenPolicy.shouldAttemptClaim(
                signedIn = signedIn,
                autoClaimEnabled = settings.autoClaimDailyToken,
                lastClaimUtcDay = settings.lastTokenClaimUtcDay,
                todayUtcDay = today,
                force = force,
            )
        ) {
            return@withLock null
        }

        return@withLock withContext(Dispatchers.IO) {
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
                        DailyTokenStatus(
                            claimedToday = false,
                            balance = settings.lastKnownTokenBalance.coerceAtLeast(0),
                            justClaimed = false,
                            error = err.message ?: "Could not claim daily token.",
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
