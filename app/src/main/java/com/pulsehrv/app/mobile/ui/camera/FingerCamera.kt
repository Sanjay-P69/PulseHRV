package com.pulsehrv.app.mobile.ui.camera

import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Opens the back camera with the flash on and hands the average brightness and redness of each
 * frame to [onFrame]. Nothing is shown, recorded or saved: each frame is reduced to two numbers.
 * Follows the CameraX ImageAnalysis guide (developer.android.com/media/camera/camerax/analyze).
 */
class FingerCamera(private val context: Context) {

    private var provider: ProcessCameraProvider? = null
    private var executor: ExecutorService? = null

    @OptIn(ExperimentalCamera2Interop::class)
    fun start(owner: LifecycleOwner, onFrame: (timeMs: Long, meanY: Double, meanV: Double) -> Unit, onError: (String) -> Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val exec = Executors.newSingleThreadExecutor().also { executor = it }
                val builder = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                // A steady 30 frames a second: beat timing is refined between frames to a few ms
                Camera2Interop.Extender(builder)
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(30, 30))
                val analysis = builder.build()
                analysis.setAnalyzer(exec) { image ->
                    try {
                        val (y, v) = means(image)
                        // Sensor timestamp of the frame: steadier than the clock when the frame arrives
                        onFrame(image.imageInfo.timestamp / 1_000_000L, y, v)
                    } finally {
                        image.close()
                    }
                }
                p.unbindAll()
                val camera = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, analysis)
                if (camera.cameraInfo.hasFlashUnit()) camera.cameraControl.enableTorch(true)
                else onError("This phone's back camera has no flash, so it can't take a camera reading.")
            } catch (e: Exception) {
                onError("Camera couldn't start: ${e.message}")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /** Turns the flash off and releases the camera. */
    fun stop() {
        provider?.unbindAll()
        provider = null
        executor?.shutdown()
        executor = null
    }

    /** Average Y (brightness) and V (red difference) over the centre of the frame, every 4th pixel. */
    private fun means(image: ImageProxy): Pair<Double, Double> {
        val w = image.width; val h = image.height
        val yPlane = image.planes[0]; val vPlane = image.planes[2]
        val yBuf = yPlane.buffer; val vBuf = vPlane.buffer
        var ySum = 0L; var vSum = 0L; var n = 0
        val x0 = w / 4; val x1 = w * 3 / 4; val y0 = h / 4; val y1 = h * 3 / 4
        var row = y0
        while (row < y1) {
            var col = x0
            while (col < x1) {
                ySum += yBuf.get(row * yPlane.rowStride + col * yPlane.pixelStride).toInt() and 0xFF
                vSum += vBuf.get((row / 2) * vPlane.rowStride + (col / 2) * vPlane.pixelStride).toInt() and 0xFF
                n++
                col += 4
            }
            row += 4
        }
        return if (n == 0) 0.0 to 128.0 else ySum.toDouble() / n to vSum.toDouble() / n
    }
}
