package app.asura.reader.data.reader

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt

/** Saved position dropped right before the user dozed off so they can rewind cleanly on wake. */
data class SleepDriftBookmark(
    val seriesId: Long,
    val chapterNumber: Double,
    val scrollPx: Int,
    val savedAtMs: Long,
)

/** Lightweight SharedPreferences store for the latest Sleep-Drift rewind bookmark. */
class SleepDriftBookmarkStore(context: Context) {
    private val prefs = context.getSharedPreferences("sleep_drift_bookmark", Context.MODE_PRIVATE)

    fun save(bookmark: SleepDriftBookmark) {
        prefs.edit()
            .putLong("series_id", bookmark.seriesId)
            .putString("chapter", bookmark.chapterNumber.toString())
            .putInt("scroll_px", bookmark.scrollPx.coerceAtLeast(0))
            .putLong("saved_at", bookmark.savedAtMs)
            .apply()
    }

    fun forChapter(seriesId: Long, chapterNumber: Double, maxAgeMs: Long = 24L * 3600L * 1000L): SleepDriftBookmark? {
        val sid = prefs.getLong("series_id", -1L)
        if (sid != seriesId) return null
        val ch = prefs.getString("chapter", null)?.toDoubleOrNull() ?: return null
        if (ch != chapterNumber) return null
        val savedAt = prefs.getLong("saved_at", 0L)
        if (savedAt <= 0L || System.currentTimeMillis() - savedAt > maxAgeMs) {
            clear()
            return null
        }
        return SleepDriftBookmark(
            seriesId = sid,
            chapterNumber = ch,
            scrollPx = prefs.getInt("scroll_px", 0).coerceAtLeast(0),
            savedAtMs = savedAt,
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}

/**
 * Pure-JVM state machine for Sleep-Drift Protection ("Doze-Off Bookmark").
 *
 * Triggers only when BOTH:
 * 1. The user has eyes closed or has been Away for at least [timeoutSec] seconds, AND
 * 2. The phone has remained physically motionless for at least [timeoutSec] seconds.
 *
 * Continuously snapshots `lastAttentiveScrollPx` while awake so rewinding lands right where
 * you stopped reading, never chapters ahead.
 */
class SleepDriftEvaluator {
    private var lastAttentiveScrollPx: Int = 0
    private var hasAttentivePos: Boolean = false
    private var drowsySinceMs: Long = -1L
    private var triggered: Boolean = false

    fun reset(currentScrollPx: Int = 0) {
        lastAttentiveScrollPx = currentScrollPx.coerceAtLeast(0)
        hasAttentivePos = currentScrollPx > 0
        drowsySinceMs = -1L
        triggered = false
    }

    /** Call on any manual touch/scroll to confirm user is awake. */
    fun onUserActivity(currentScrollPx: Int) {
        lastAttentiveScrollPx = currentScrollPx.coerceAtLeast(0)
        hasAttentivePos = true
        drowsySinceMs = -1L
        triggered = false
    }

    /**
     * Evaluates one periodic tick and returns the rewind pixel offset when Sleep-Drift trips,
     * or `null` while awake or still waiting for the timeout.
     */
    fun onTick(
        telemetry: GazeTelemetry,
        phoneStillMs: Long,
        currentScrollPx: Int,
        timeoutSec: Int,
        nowMs: Long,
    ): Int? {
        if (triggered) return null
        val thresholdMs = timeoutSec.coerceIn(10, 120) * 1_000L

        val awakeAndLooking = telemetry.status == GazeAttentionStatus.Attentive && !telemetry.eyesClosed
        if (awakeAndLooking) {
            lastAttentiveScrollPx = currentScrollPx.coerceAtLeast(0)
            hasAttentivePos = true
            drowsySinceMs = -1L
            return null
        }

        val drowsy = telemetry.eyesClosed || telemetry.status == GazeAttentionStatus.Away
        if (!drowsy || phoneStillMs < STILL_MIN_MS) {
            drowsySinceMs = -1L
            return null
        }

        if (drowsySinceMs < 0L) {
            drowsySinceMs = nowMs
            if (!hasAttentivePos) {
                lastAttentiveScrollPx = currentScrollPx.coerceAtLeast(0)
                hasAttentivePos = true
            }
            return null
        }

        val drowsyElapsed = (nowMs - drowsySinceMs).coerceAtLeast(0L)
        if (drowsyElapsed >= thresholdMs && phoneStillMs >= thresholdMs) {
            triggered = true
            return lastAttentiveScrollPx
        }
        return null
    }

    companion object {
        /** Require at least 2s of stillness before starting the drowsy timer. */
        const val STILL_MIN_MS = 2_000L
        /** Accelerometer delta threshold (m/s^2) below which the phone is considered motionless. */
        const val MOTION_DELTA_THRESHOLD = 0.35f
    }
}

/**
 * Low-power accelerometer monitor that tracks how long the device has been physically still.
 * Registers `SENSOR_DELAY_NORMAL` only when enabled and unregisters immediately on stop/dispose.
 */
class DeviceStillnessMonitor(context: Context) : SensorEventListener {
    private val sensorManager = context.applicationContext.getSystemService(SensorManager::class.java)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile private var registered = false
    @Volatile private var lastMotionElapsedMs = SystemClock.elapsedRealtime()
    private var prevX = 0f
    private var prevY = 0f
    private var prevZ = 0f
    private var hasPrev = false

    fun setActive(active: Boolean) {
        if (active == registered) return
        if (active) {
            val acc = accelerometer ?: return
            hasPrev = false
            lastMotionElapsedMs = SystemClock.elapsedRealtime()
            registered = runCatching {
                sensorManager?.registerListener(this, acc, SensorManager.SENSOR_DELAY_NORMAL) == true
            }.getOrDefault(false)
        } else {
            registered = false
            runCatching { sensorManager?.unregisterListener(this) }
        }
    }

    fun noteMotion() {
        lastMotionElapsedMs = SystemClock.elapsedRealtime()
    }

    fun stillDurationMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        if (!registered || accelerometer == null) return 0L
        return (nowElapsedMs - lastMotionElapsedMs).coerceAtLeast(0L)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val v = event?.values ?: return
        if (v.size < 3) return
        val x = v[0]
        val y = v[1]
        val z = v[2]
        if (hasPrev) {
            val dx = x - prevX
            val dy = y - prevY
            val dz = z - prevZ
            val delta = sqrt(dx * dx + dy * dy + dz * dz)
            if (delta > SleepDriftEvaluator.MOTION_DELTA_THRESHOLD) {
                lastMotionElapsedMs = SystemClock.elapsedRealtime()
            }
        }
        prevX = x
        prevY = y
        prevZ = z
        hasPrev = true
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun release() {
        setActive(false)
    }
}
