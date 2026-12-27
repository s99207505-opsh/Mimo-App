package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.voice.LiveCamController
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal fun scaleBitmapForLiveFrame(bitmap: Bitmap, rotation: Int): Bitmap {
    val width = if (rotation % 180 == 0) bitmap.width else bitmap.height
    val scale = minOf(1f, 720f / width)
    val transform = Matrix().apply {
        postRotate(rotation.toFloat())
        postScale(scale, scale)
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
}

private fun encodeImageProxyToLiveJpeg(image: ImageProxy): ByteArray {
    val source = image.toBitmap()
    try {
        val scaled = scaleBitmapForLiveFrame(source, image.imageInfo.rotationDegrees)
        try {
            val output = ByteArrayOutputStream()
            check(scaled.compress(Bitmap.CompressFormat.JPEG, 72, output))
            return output.toByteArray()
        } finally {
            if (scaled !== source) scaled.recycle()
        }
    } finally {
        source.recycle()
    }
}

@Composable
internal fun LiveCamPreview(front: Boolean, controller: LiveCamController, onFailure: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
    DisposableEffect(owner, front, controller) {
        val main = ContextCompat.getMainExecutor(context)
        val executor = Executors.newSingleThreadExecutor()
        val active = AtomicBoolean(true)
        val future = ProcessCameraProvider.getInstance(context)
        val preview = Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 720),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var provider: ProcessCameraProvider? = null
        var nextFrame = 0L
        analysis.setAnalyzer(executor) { image ->
            try {
                val now = SystemClock.elapsedRealtime()
                if (active.get() && now >= nextFrame) {
                    nextFrame = now + 1000
                    val jpeg = encodeImageProxyToLiveJpeg(image)
                    if (active.get()) controller.video(jpeg)
                }
            } catch (_: Exception) {
                main.execute { if (active.get()) onFailure() }
            } finally {
                image.close()
            }
        }
        future.addListener({
            if (active.get()) {
                try {
                    val camera = future.get()
                    provider = camera
                    val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    camera.bindToLifecycle(owner, selector, preview, analysis)
                } catch (_: Exception) {
                    onFailure()
                }
            }
        }, main)
        onDispose {
            active.set(false)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            executor.shutdown()
        }
    }
}
