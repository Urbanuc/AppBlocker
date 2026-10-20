package com.lockin.app.session

import android.content.Context
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Binds CameraX (preview + analysis) to the service's lifecycle, so the camera keeps running
 * while the app is in the background or the screen is dimmed.
 *
 * Analysis frames arrive at camera speed; [shouldCapture] decides which ones are kept
 * (one every 2 seconds of active time) and [onFrame] receives the upright, cropped pixels.
 */
class CaptureEngine(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val processor: FrameProcessor,
    private val shouldCapture: () -> Boolean,
    private val onFrame: (IntArray) -> Unit,
) {
    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var analysis: ImageAnalysis? = null
    private var executor: ExecutorService? = null

    @Volatile
    private var stopped = false

    fun start(front: Boolean, onError: (Throwable) -> Unit) {
        stopped = false
        val exec = Executors.newSingleThreadExecutor().also { executor = it }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!stopped) {
                try {
                    provider = future.get()

                    // 16:9 around 720p: plenty for a 720x1280 timelapse and easy on the battery.
                    val resolution = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(1280, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            ),
                        )
                        .build()

                    val newPreview = Preview.Builder().setResolutionSelector(resolution).build()
                    val newAnalysis = ImageAnalysis.Builder()
                        .setResolutionSelector(resolution)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setTargetRotation(Surface.ROTATION_0) // the app is portrait-only
                        .build()
                    newAnalysis.setAnalyzer(exec) { image -> analyze(image) }

                    preview = newPreview
                    analysis = newAnalysis
                    LiveSession.preview.value = newPreview
                    bind(front)
                } catch (t: Throwable) {
                    onError(t)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /** Must run on the main thread. */
    fun switchCamera(front: Boolean) {
        try {
            bind(front)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not switch camera", t)
        }
    }

    private fun bind(front: Boolean) {
        val cameraProvider = provider ?: return
        val usePreview = preview ?: return
        val useAnalysis = analysis ?: return
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(owner, selector, usePreview, useAnalysis)
    }

    /** Releases the camera. Must run on the main thread. */
    fun stop() {
        stopped = true
        analysis?.clearAnalyzer()
        provider?.unbindAll()
        LiveSession.preview.value = null
        preview = null
        analysis = null
    }

    /** Blocks until a frame that was mid-processing has finished. Call off the main thread, after [stop]. */
    fun awaitIdle() {
        executor?.shutdown()
        executor?.awaitTermination(10, TimeUnit.SECONDS)
        executor = null
    }

    private fun analyze(image: ImageProxy) {
        try {
            if (stopped || !shouldCapture()) return
            val bitmap = image.toBitmap()
            val pixels = processor.process(bitmap, image.imageInfo.rotationDegrees)
            bitmap.recycle()
            onFrame(pixels)
        } catch (t: Throwable) {
            Log.w(TAG, "Frame skipped", t)
        } finally {
            image.close()
        }
    }

    private companion object {
        const val TAG = "CaptureEngine"
    }
}
