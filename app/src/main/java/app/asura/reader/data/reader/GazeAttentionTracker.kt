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
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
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
import kotlin.math.atan2
import kotlin.math.sqrt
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

/** Live gaze telemetry snapshot emitted alongside [GazeAttentionStatus] for optional Eye-Height & Sleep-Drift modules. */
data class GazeTelemetry(
    val status: GazeAttentionStatus = GazeAttentionStatus.Off,
    val facePresent: Boolean = false,
    val eyesClosed: Boolean = false,
    val eyesBlinking: Boolean = false,
    val verticalGaze: Float = 0f, // -1 (looking up) .. +1 (looking down), MediaPipe only
    val hasVerticalGaze: Boolean = false,
    val sampleTimestampMs: Long = 0L,
)

/** Pure-JVM snapshot of one front-camera frame for deterministic unit testing. */
data class GazeFrameSample(
    val facePresent: Boolean,
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val leftEyeOpen: Float? = null,
    val rightEyeOpen: Float? = null,
    val eyeGazeOffCenter: Float = 0f, // 0..1 eye-gaze deflection from MediaPipe blendshapes (0 for ML Kit)
    val verticalGaze: Float = 0f,     // -1 (up) .. +1 (down), MediaPipe only
    val hasVerticalGaze: Boolean = false,
    val avgLuma: Float = 128f,
    val nowMs: Long = 0L,
)

/**
 * Pure-JVM geometry & blendshape helpers for MediaPipe Face Landmarker results.
 */
object MediaPipeGazeMath {
    private const val RAD_TO_DEG = 57.2957795f

    /**
     * Extracts (yawDeg, pitchDeg) in degrees from MediaPipe's 4x4 facial transformation matrix.
     * Auto-detects column-major vs row-major storage using translation entries.
     */
    fun extractYawPitchDeg(matrix: FloatArray): Pair<Float, Float> {
        if (matrix.size < 16) return 0f to 0f
        val colMajor = abs(matrix[14]) > abs(matrix[11])
        fun r(row: Int, col: Int): Float = if (colMajor) matrix[col * 4 + row] else matrix[row * 4 + col]
        val r20 = r(2, 0)
        val r21 = r(2, 1)
        val r22 = r(2, 2)
        val pitchDeg = atan2(r21.toDouble(), r22.toDouble()).toFloat() * RAD_TO_DEG
        val yawDeg = atan2(-r20.toDouble(), sqrt((r21 * r21 + r22 * r22).toDouble())).toFloat() * RAD_TO_DEG
        return yawDeg to pitchDeg
    }

    /**
     * Computes a 0..1 off-center eye-gaze score from MediaPipe ARKit-style blendshapes.
     * Averages paired left/right eye movements to suppress noise and gently relaxes downward
     * glances since readers naturally look toward the lower half of the phone screen.
     */
    fun computeEyeGazeOffCenter(blendshapes: Map<String, Float>): Float {
        if (blendshapes.isEmpty()) return 0f
        fun avg(a: String, b: String): Float =
            ((blendshapes[a] ?: 0f) + (blendshapes[b] ?: 0f)) * 0.5f

        val lookLeft = avg("eyeLookOutLeft", "eyeLookInRight")
        val lookRight = avg("eyeLookInLeft", "eyeLookOutRight")
        val lookUp = avg("eyeLookUpLeft", "eyeLookUpRight")
        val lookDown = avg("eyeLookDownLeft", "eyeLookDownRight") * DOWNWARD_READING_DISCOUNT
        return maxOf(lookLeft, lookRight, lookUp, lookDown).coerceIn(0f, 1f)
    }

    /** Converts MediaPipe eyeBlink scores (0=open, 1=closed) into eye-open probabilities (1=open, 0=closed). */
    fun extractEyeOpenProbabilities(blendshapes: Map<String, Float>): Pair<Float?, Float?> {
        val leftBlink = blendshapes["eyeBlinkLeft"]
        val rightBlink = blendshapes["eyeBlinkRight"]
        val leftOpen = leftBlink?.let { (1f - it).coerceIn(0f, 1f) }
        val rightOpen = rightBlink?.let { (1f - it).coerceIn(0f, 1f) }
        return leftOpen to rightOpen
    }

    private const val DOWNWARD_READING_DISCOUNT = 0.72f
}

/**
 * Pure-JVM debounced attention evaluator shared by both ML Kit Face Detection and MediaPipe Face Landmarker.
 * Handles head yaw/pitch tolerance, MediaPipe eye-gaze deflection, eyes-closed pause, blink debouncing,
 * and dark-room fallback.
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
            val eyesOnScreen = sample.eyeGazeOffCenter <= cfg.gazeEyeThreshold
            val eyesClosed = cfg.gazePauseEyesClosed &&
                sample.leftEyeOpen != null &&
                sample.rightEyeOpen != null &&
                sample.leftEyeOpen < EYE_CLOSED_THRESHOLD &&
                sample.rightEyeOpen < EYE_CLOSED_THRESHOLD

            if (headFacing && eyesOnScreen && !eyesClosed) {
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
 * Lifecycle-aware CameraX controller supporting two switchable on-device gaze backends:
 * - [GazeEngine.MlKit]: ML Kit Face Detection (fast head pose + eyes closed)
 * - [GazeEngine.MediaPipe]: MediaPipe Face Landmarker (iris/eye-gaze blendshapes + 3D head pose + blink)
 *
 * Only binds the front camera while actively auto-scrolling, camera permission is granted,
 * and battery is above the configured low-battery shutoff threshold (or charging).
 */
class GazeAttentionController(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "asura-gaze-engine").apply { isDaemon = true }
    }

    @Volatile private var mlKitDetector: FaceDetector? = null
    @Volatile private var mediaPipeLandmarker: FaceLandmarker? = null
    @Volatile private var mediaPipeInitFailed: Boolean = false

    private val evaluator = GazeAttentionEvaluator()
    private val _status = MutableStateFlow(GazeAttentionStatus.Off)
    val status: StateFlow<GazeAttentionStatus> = _status.asStateFlow()
    private val _telemetry = MutableStateFlow(GazeTelemetry())
    val telemetry: StateFlow<GazeTelemetry> = _telemetry.asStateFlow()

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
        val prevEngine = activeConfig.gazeEngine
        activeConfig = coerced
        lifecycleOwner = owner
        wantsActive = active && coerced.gazePauseEnabled

        if (!wantsActive) {
            unregisterBatteryReceiver()
            unbindCamera()
            evaluator.reset(GazeAttentionStatus.Off)
            _status.value = GazeAttentionStatus.Off
            _telemetry.value = GazeTelemetry(status = GazeAttentionStatus.Off)
            return
        }

        registerBatteryReceiver()
        if (!prevEnabled || prevEngine != coerced.gazeEngine) {
            if (prevEngine != coerced.gazeEngine && cameraBound) {
                // Rebind camera so MediaPipe uses higher iris-tracking resolution than ML Kit.
                unbindCamera()
            }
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
        _telemetry.value = GazeTelemetry(status = GazeAttentionStatus.Off)
        runCatching { mlKitDetector?.close() }
        mlKitDetector = null
        runCatching { mediaPipeLandmarker?.close() }
        mediaPipeLandmarker = null
        analysisExecutor.shutdown()
    }

    private fun getOrCreateMlKit(): FaceDetector {
        mlKitDetector?.let { return it }
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.18f)
            .build()
        return FaceDetection.getClient(opts).also { mlKitDetector = it }
    }

    private fun getOrCreateMediaPipe(): FaceLandmarker? {
        mediaPipeLandmarker?.let { return it }
        if (mediaPipeInitFailed) return null
        return runCatching {
            val base = BaseOptions.builder()
                .setModelAssetPath(MEDIAPIPE_MODEL_ASSET)
                .build()
            val opts = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.IMAGE)
                .setNumFaces(1)
                .setMinFaceDetectionConfidence(0.45f)
                .setMinFacePresenceConfidence(0.45f)
                .setOutputFaceBlendshapes(true)
                .setOutputFacialTransformationMatrixes(true)
                .build()
            FaceLandmarker.createFromOptions(appContext, opts).also { mediaPipeLandmarker = it }
        }.onFailure { err ->
            Log.w(TAG, "MediaPipe FaceLandmarker init failed, falling back to ML Kit: ${err.message}")
            mediaPipeInitFailed = true
        }.getOrNull()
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
                val targetSize = if (activeConfig.gazeEngine == GazeEngine.MediaPipe) {
                    Size(640, 480)
                } else {
                    Size(320, 240)
                }
                val selector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            targetSize,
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

        val avgLuma = computeYPlaneLuma(imageProxy)
        if (cfg.gazeEngine == GazeEngine.MediaPipe) {
            val landmarker = getOrCreateMediaPipe()
            if (landmarker != null) {
                analyzeWithMediaPipe(imageProxy, landmarker, avgLuma, nowMs)
                return
            }
        }
        analyzeWithMlKit(imageProxy, avgLuma, nowMs)
    }

    private fun analyzeWithMediaPipe(
        imageProxy: ImageProxy,
        landmarker: FaceLandmarker,
        avgLuma: Float,
        nowMs: Long,
    ) {
        var bitmap: android.graphics.Bitmap? = null
        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            bitmap = imageProxy.toBitmap()
            val mpImage = BitmapImageBuilder(bitmap).build()
            val options = ImageProcessingOptions.builder()
                .setRotationDegrees(rotation)
                .build()
            val result = landmarker.detect(mpImage, options)
            if (!released && wantsActive) {
                val sample = mediaPipeResultToSample(
                    result = result,
                    imageWidth = bitmap.width,
                    imageHeight = bitmap.height,
                    avgLuma = avgLuma,
                    nowMs = nowMs,
                )
                val next = synchronized(evaluator) { evaluator.onSample(sample, activeConfig) }
                if (_status.value != next) _status.value = next
                publishTelemetry(next, sample)
            }
        } catch (err: Exception) {
            Log.w(TAG, "MediaPipe frame error: ${err.message}")
        } finally {
            bitmap?.let { if (!it.isRecycled) runCatching { it.recycle() } }
            processing.set(false)
            imageProxy.close()
        }
    }

    private fun mediaPipeResultToSample(
        result: FaceLandmarkerResult,
        imageWidth: Int,
        imageHeight: Int,
        avgLuma: Float,
        nowMs: Long,
    ): GazeFrameSample {
        val landmarks = result.faceLandmarks().firstOrNull()
        if (landmarks.isNullOrEmpty()) {
            return GazeFrameSample(facePresent = false, avgLuma = avgLuma, nowMs = nowMs)
        }
        val blendshapes = mutableMapOf<String, Float>()
        if (result.faceBlendshapes().isPresent) {
            result.faceBlendshapes().get().firstOrNull()?.forEach { cat ->
                blendshapes[cat.categoryName()] = cat.score()
            }
        }
        val (yawDeg, pitchDeg) = if (result.facialTransformationMatrixes().isPresent) {
            result.facialTransformationMatrixes().get().firstOrNull()
                ?.let { MediaPipeGazeMath.extractYawPitchDeg(it) }
                ?: (0f to 0f)
        } else {
            0f to 0f
        }
        val irisVerticalOffset = if (landmarks.size >= 478 && imageWidth > 0 && imageHeight > 0) {
            val w = imageWidth.toFloat()
            val h = imageHeight.toFloat()
            fun pt(idx: Int): Pair<Float, Float> {
                val lm = landmarks[idx]
                return (lm.x() * w) to (lm.y() * h)
            }
            EyeHeightPacer.extractIrisVerticalOffset(
                forehead = pt(10),
                chin = pt(152),
                leftOuter = pt(33),
                leftInner = pt(133),
                leftIris = pt(468),
                rightOuter = pt(263),
                rightInner = pt(362),
                rightIris = pt(473),
            )
        } else {
            null
        }
        val (leftOpen, rightOpen) = MediaPipeGazeMath.extractEyeOpenProbabilities(blendshapes)
        val eyeGazeOff = MediaPipeGazeMath.computeEyeGazeOffCenter(blendshapes)
        val vertGaze = EyeHeightPacer.fuseVerticalGaze(blendshapes, irisVerticalOffset)
        return GazeFrameSample(
            facePresent = true,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            leftEyeOpen = leftOpen,
            rightEyeOpen = rightOpen,
            eyeGazeOffCenter = eyeGazeOff,
            verticalGaze = vertGaze,
            hasVerticalGaze = blendshapes.isNotEmpty() || irisVerticalOffset != null,
            avgLuma = avgLuma,
            nowMs = nowMs,
        )
    }

    @SuppressLint("UnsafeOptInUsageError")
    private fun analyzeWithMlKit(
        imageProxy: ImageProxy,
        avgLuma: Float,
        nowMs: Long,
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            processing.set(false)
            imageProxy.close()
            return
        }

        val inputImage = runCatching {
            InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        }.getOrElse {
            processing.set(false)
            imageProxy.close()
            return
        }

        getOrCreateMlKit().process(inputImage)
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
                            eyeGazeOffCenter = 0f,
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
                    publishTelemetry(next, sample)
                }
            }
            .addOnFailureListener(analysisExecutor) { err ->
                Log.w(TAG, "ML Kit face detection frame error: ${err.message}")
            }
            .addOnCompleteListener(analysisExecutor) {
                processing.set(false)
                imageProxy.close()
            }
    }

    private fun publishTelemetry(status: GazeAttentionStatus, sample: GazeFrameSample) {
        val eyesClosed = sample.facePresent &&
            sample.leftEyeOpen != null &&
            sample.rightEyeOpen != null &&
            sample.leftEyeOpen < GazeAttentionEvaluator.EYE_CLOSED_THRESHOLD &&
            sample.rightEyeOpen < GazeAttentionEvaluator.EYE_CLOSED_THRESHOLD
        val eyesBlinking = sample.facePresent &&
            ((sample.leftEyeOpen != null && sample.leftEyeOpen < BLINK_SUPPRESS_EYE_OPEN) ||
                (sample.rightEyeOpen != null && sample.rightEyeOpen < BLINK_SUPPRESS_EYE_OPEN))
        _telemetry.value = GazeTelemetry(
            status = status,
            facePresent = sample.facePresent,
            eyesClosed = eyesClosed,
            eyesBlinking = eyesBlinking,
            verticalGaze = sample.verticalGaze,
            hasVerticalGaze = sample.hasVerticalGaze,
            sampleTimestampMs = sample.nowMs,
        )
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
        private const val MEDIAPIPE_MODEL_ASSET = "face_landmarker.task"
        private const val BLINK_SUPPRESS_EYE_OPEN = 0.50f

        fun hasFrontCamera(context: Context): Boolean {
            val pm = context.packageManager
            return pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT) ||
                pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        }
    }
}
