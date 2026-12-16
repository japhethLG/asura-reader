package app.asura.reader.data.reader

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Runtime status of on-device Gaze / Attention Pause. */
enum class GazeAttentionStatus {
    Off,
    Starting,
    Attentive,
    Away,
    DarkFallback,
    LowBattery,
    Unavailable,
}

/** Pure-JVM snapshot of one front-camera frame for deterministic unit testing. */
data class GazeFrameSample(
    val facePresent: Boolean,
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val leftEyeOpen: Float? = null,
    val rightEyeOpen: Float? = null,
    val avgLuma: Float = 128f,
    val nowMs: Long = 0L,
)

/**
 * Pure-JVM debounced attention evaluator for ML Kit Face Detection samples.
 * Handles head yaw/pitch tolerance, eyes-closed pause, blink debouncing, and dark-room fallback.
 */
class GazeAttentionEvaluator {
    private var status: GazeAttentionStatus = GazeAttentionStatus.Starting
    private var awaySinceMs: Long = -1L
    private var darkStreak: Int = 0

    fun reset(initialStatus: GazeAttentionStatus = GazeAttentionStatus.Starting) {
        status = initialStatus
        awaySinceMs = -1L
        darkStreak = 0
    }

    fun onSample(sample: GazeFrameSample, config: SmartScrollConfig): GazeAttentionStatus {
        val cfg = config.coerced()
        if (sample.facePresent) {
            darkStreak = 0
            val yawLimit = cfg.gazeAngleThresholdDeg.toFloat()
            val pitchLimit = yawLimit + PITCH_EXTRA_TOLERANCE_DEG
            val headFacing = abs(sample.yawDeg) <= yawLimit && abs(sample.pitchDeg) <= pitchLimit
            val eyesClosed = cfg.gazePauseEyesClosed &&
                sample.leftEyeOpen != null &&
                sample.rightEyeOpen != null &&
                sample.leftEyeOpen < EYE_CLOSED_THRESHOLD &&
                sample.rightEyeOpen < EYE_CLOSED_THRESHOLD

            if (headFacing && !eyesClosed) {
                awaySinceMs = -1L
                status = GazeAttentionStatus.Attentive
                return status
            }
            return markAway(sample.nowMs, cfg.gazeAwayDelayMs)
        }

        // No face detected: distinguish pitch-dark rooms from genuinely looking/stepping away.
        if (cfg.gazeDarkRoomFallback && sample.avgLuma < DARK_LUMA_THRESHOLD) {
            darkStreak++
            if (sample.avgLuma < PITCH_BLACK_LUMA_THRESHOLD || darkStreak >= DARK_STREAK_REQUIRED) {
                awaySinceMs = -1L
                status = GazeAttentionStatus.DarkFallback
                return status
            }
            // Wait one more frame before deciding dark vs. brief occlusion; don't start away timer yet.
            return status
        }

        darkStreak = 0
        return markAway(sample.nowMs, cfg.gazeAwayDelayMs)
    }

    private fun markAway(nowMs: Long, awayDelayMs: Int): GazeAttentionStatus {
        if (awaySinceMs < 0L) {
            awaySinceMs = nowMs
        }
        val elapsed = (nowMs - awaySinceMs).coerceAtLeast(0L)
        if (elapsed >= awayDelayMs.toLong()) {
            status = GazeAttentionStatus.Away
        } else if (status == GazeAttentionStatus.DarkFallback || status == GazeAttentionStatus.LowBattery) {
            status = GazeAttentionStatus.Attentive
        }
        return status
    }

    companion object {
        const val DARK_LUMA_THRESHOLD = 24f
        const val PITCH_BLACK_LUMA_THRESHOLD = 14f
        const val DARK_STREAK_REQUIRED = 2
        const val EYE_CLOSED_THRESHOLD = 0.35f
        const val PITCH_EXTRA_TOLERANCE_DEG = 8f

        fun isLowBatteryShutoff(
            batteryPercent: Int,
            isCharging: Boolean,
            thresholdPercent: Int,
        ): Boolean {
            if (thresholdPercent <= 0 || isCharging) return false
            return batteryPercent in 0..thresholdPercent
        }
    }
}

/**
 * Lifecycle-aware CameraX + ML Kit Face Detection tracker for Gaze Pause.
 * Only binds the front camera while actively auto-scrolling, camera permission is granted,
 * and battery is above the configured low-battery shutoff threshold (or charging).
 */
class GazeAttentionController(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "asura-gaze-mlkit").apply { isDaemon = true }
    }

    private val detector: FaceDetector by lazy {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.18f)
            .build()
        FaceDetection.getClient(opts)
    }

    private val evaluator = GazeAttentionEvaluator()
    private val _status = MutableStateFlow(GazeAttentionStatus.Off)
    val status: StateFlow<GazeAttentionStatus> = _status.asStateFlow()

    private val processing = AtomicBoolean(false)
    private val lastAnalyzedMs = AtomicLong(0L)

    @Volatile private var activeConfig: SmartScrollConfig = SmartScrollConfig()
    @Volatile private var wantsActive: Boolean = false
    @Volatile private var released: Boolean = false

    private var lifecycleOwner: LifecycleOwner? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraBound: Boolean = false
    private var batteryReceiverRegistered: Boolean = false
    private var batteryPercent: Int = 100
    private var batteryCharging: Boolean = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent == null) return
            updateBatteryFromIntent(intent)
            reconcileCameraState()
        }
    }

    /** Updates whether gaze tracking should be running and applies the latest SmartScrollConfig. */
    fun setState(
        active: Boolean,
        owner: LifecycleOwner,
        config: SmartScrollConfig,
    ) {
        if (released) return
        val coerced = config.coerced()
        val prevEnabled = wantsActive
        val prevDarkFallback = activeConfig.gazeDarkRoomFallback
        activeConfig = coerced
        lifecycleOwner = owner
        wantsActive = active && coerced.gazePauseEnabled

        if (!wantsActive) {
            unregisterBatteryReceiver()
            unbindCamera()
            evaluator.reset(GazeAttentionStatus.Off)
            _status.value = GazeAttentionStatus.Off
            return
        }

        registerBatteryReceiver()
        if (!prevEnabled) {
            evaluator.reset(GazeAttentionStatus.Starting)
            lastAnalyzedMs.set(0L)
        } else if (!coerced.gazeDarkRoomFallback && prevDarkFallback && _status.value == GazeAttentionStatus.DarkFallback) {
            evaluator.reset(GazeAttentionStatus.Attentive)
            _status.value = GazeAttentionStatus.Attentive
        }
        reconcileCameraState()
    }

    fun release() {
        released = true
        wantsActive = false
        unregisterBatteryReceiver()
        unbindCamera()
        _status.value = GazeAttentionStatus.Off
        runCatching { detector.close() }
        analysisExecutor.shutdown()
    }

    private fun reconcileCameraState() {
        if (released || !wantsActive) return

        val cfg = activeConfig
        if (GazeAttentionEvaluator.isLowBatteryShutoff(batteryPercent, batteryCharging, cfg.gazeLowBatteryPercent)) {
            unbindCamera()
            evaluator.reset(GazeAttentionStatus.LowBattery)
            _status.value = GazeAttentionStatus.LowBattery
            return
        }

        val hasPerm = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            unbindCamera()
            evaluator.reset(GazeAttentionStatus.Unavailable)
            _status.value = GazeAttentionStatus.Unavailable
            return
        }

        if (cameraBound) return
        _status.value = GazeAttentionStatus.Starting
        bindCamera()
    }

    private fun bindCamera() {
        val owner = lifecycleOwner ?: return
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener(
            {
                if (released || !wantsActive) return@addListener
                if (GazeAttentionEvaluator.isLowBatteryShutoff(batteryPercent, batteryCharging, activeConfig.gazeLowBatteryPercent)) {
                    _status.value = GazeAttentionStatus.LowBattery
                    return@addListener
                }
                val provider = runCatching { future.get() }.getOrElse { err ->
                    Log.w(TAG, "CameraProvider unavailable: ${err.message}")
                    _status.value = GazeAttentionStatus.Unavailable
                    return@addListener
                }
                cameraProvider = provider
                val hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                if (!hasFront) {
                    _status.value = GazeAttentionStatus.Unavailable
                    return@addListener
                }
                val selector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(320, 240),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(selector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { proxy ->
                    analyzeFrame(proxy)
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                    cameraBound = true
                    evaluator.reset(GazeAttentionStatus.Starting)
                }.onFailure { err ->
                    Log.w(TAG, "Front camera bind failed: ${err.message}")
                    cameraBound = false
                    _status.value = GazeAttentionStatus.Unavailable
                }
            },
            mainExecutor,
        )
    }

    private fun unbindCamera() {
        if (!cameraBound && cameraProvider == null) return
        cameraBound = false
        runCatching { cameraProvider?.unbindAll() }
    }

    @SuppressLint("UnsafeOptInUsageError")
    private fun analyzeFrame(imageProxy: ImageProxy) {
        if (released || !wantsActive) {
            imageProxy.close()
            return
        }
        val nowMs = SystemClock.elapsedRealtime()
        val cfg = activeConfig
        val interval = cfg.gazeScanRate.intervalMs
        if (nowMs - lastAnalyzedMs.get() < interval || !processing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        lastAnalyzedMs.set(nowMs)

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            processing.set(false)
            imageProxy.close()
            return
        }

        val avgLuma = computeYPlaneLuma(imageProxy)
        val inputImage = runCatching {
            InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        }.getOrElse {
            processing.set(false)
            imageProxy.close()
            return
        }

        detector.process(inputImage)
            .addOnSuccessListener(analysisExecutor) { faces ->
                if (!released && wantsActive) {
                    val primary = pickPrimaryFace(faces)
                    val sample = if (primary != null) {
                        GazeFrameSample(
                            facePresent = true,
                            yawDeg = primary.headEulerAngleY,
                            pitchDeg = primary.headEulerAngleX,
                            leftEyeOpen = primary.leftEyeOpenProbability,
                            rightEyeOpen = primary.rightEyeOpenProbability,
                            avgLuma = avgLuma,
                            nowMs = nowMs,
                        )
                    } else {
                        GazeFrameSample(
                            facePresent = false,
                            avgLuma = avgLuma,
                            nowMs = nowMs,
                        )
                    }
                    val next = synchronized(evaluator) { evaluator.onSample(sample, activeConfig) }
                    if (_status.value != next) _status.value = next
                }
            }
            .addOnFailureListener(analysisExecutor) { err ->
                Log.w(TAG, "Face detection frame error: ${err.message}")
            }
            .addOnCompleteListener(analysisExecutor) {
                processing.set(false)
                imageProxy.close()
            }
    }

    private fun pickPrimaryFace(faces: List<Face>): Face? =
        faces.maxByOrNull { f ->
            val b = f.boundingBox
            b.width().toLong() * b.height().toLong()
        }

    /** Fast strided (~192 sample) average Y-plane luminance (0..255) for dark-room detection. */
    private fun computeYPlaneLuma(imageProxy: ImageProxy): Float {
        return runCatching {
            val plane = imageProxy.planes.firstOrNull() ?: return 128f
            val buf = plane.buffer
            val w = imageProxy.width
            val h = imageProxy.height
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            if (w <= 0 || h <= 0) return 128f
            val limit = buf.limit()
            val xStep = (w / 16).coerceAtLeast(1)
            val yStep = (h / 12).coerceAtLeast(1)
            var sum = 0L
            var count = 0
            var y = yStep / 2
            while (y < h) {
                val rowBase = y * rowStride
                var x = xStep / 2
                while (x < w) {
                    val idx = rowBase + x * pixelStride
                    if (idx in 0 until limit) {
                        sum += (buf.get(idx).toInt() and 0xFF)
                        count++
                    }
                    x += xStep
                }
                y += yStep
            }
            if (count > 0) sum.toFloat() / count else 128f
        }.getOrDefault(128f)
    }

    private fun registerBatteryReceiver() {
        if (batteryReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                batteryReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.onFailure { err ->
            Log.w(TAG, "Battery receiver registration failed: ${err.message}")
        }.getOrNull()
        batteryReceiverRegistered = true
        if (sticky != null) updateBatteryFromIntent(sticky)
    }

    private fun unregisterBatteryReceiver() {
        if (!batteryReceiverRegistered) return
        batteryReceiverRegistered = false
        runCatching { appContext.unregisterReceiver(batteryReceiver) }
    }

    private fun updateBatteryFromIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level >= 0) {
            batteryPercent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
        }
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        batteryCharging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    companion object {
        private const val TAG = "GazeAttention"

        fun hasFrontCamera(context: Context): Boolean {
            val pm = context.packageManager
            return pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT) ||
                pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        }
    }
}
