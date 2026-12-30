package org.henchmonkey.platescanner.ui.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.display.DisplayManager
import android.util.Log
import android.util.Size
import android.view.Display
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.TorchState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import kotlin.math.max
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Uses the camera with CameraX. Call it only from the main thread. */
class CameraXPlateCamera(private val context: Context) : PlateCamera {
    private val mutableState = MutableStateFlow<PlateCameraState>(PlateCameraState.Starting)
    override val state: StateFlow<PlateCameraState> = mutableState.asStateFlow()

    private var surfaceRequest by mutableStateOf<SurfaceRequest?>(null)
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null

    /** What the user chose. CameraX forgets it whenever the camera stops. */
    private var zoom = 1f

    /** When the phone is turned, the new screen has to wait until the old one is finished. */
    private val mutex = Mutex()

    override suspend fun run(owner: LifecycleOwner) = mutex.withLock {
        mutableState.value = PlateCameraState.Starting
        val preview = Preview.Builder()
            .setResolutionSelector(resolution(null))
            .build()
            .apply { setSurfaceProvider { surfaceRequest = it } }
        val imageCapture = ImageCapture.Builder()
            .setResolutionSelector(
                resolution(
                    ResolutionStrategy(
                        PHOTO_SIZE,
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                    ),
                ),
            )
            .build()
        var provider: ProcessCameraProvider? = null
        try {
            provider = ProcessCameraProvider.awaitInstance(context)
            val camera = provider.bindToLifecycle(
                owner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture,
            )
            this.camera = camera
            this.imageCapture = imageCapture
            showStateOf(camera, owner)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // CameraX does not say what it can throw. Without a camera, the user can still
            // pick a photo or type the plate.
            mutableState.value = PlateCameraState.Failed
        } finally {
            provider?.unbind(preview, imageCapture)
            camera = null
            this.imageCapture = null
            surfaceRequest = null
        }
    }

    /** Updates [state] until this is cancelled. */
    private suspend fun showStateOf(camera: Camera, owner: LifecycleOwner): Nothing {
        val info = camera.cameraInfo
        val update = Observer<Any> {
            mutableState.value =
                if (info.cameraState.value?.error?.type == CameraState.ErrorType.CRITICAL) {
                    PlateCameraState.Failed
                } else {
                    PlateCameraState.Running(
                        isTorchOn = if (info.hasFlashUnit()) {
                            info.torchState.value == TorchState.ON
                        } else {
                            null
                        },
                        zoom = CameraZoom(zoom, camera.maxZoom).takeIf { it.max > 1 },
                    )
                }
        }
        // CameraX ignores the zoom until the camera is open.
        val restoreZoom = Observer<CameraState> {
            if (it.type == CameraState.Type.OPEN) zoomBy(1f)
        }
        info.cameraState.observe(owner, update)
        info.cameraState.observe(owner, restoreZoom)
        info.torchState.observe(owner, update)
        info.zoomState.observe(owner, update)
        try {
            awaitCancellation()
        } finally {
            info.cameraState.removeObserver(update)
            info.cameraState.removeObserver(restoreZoom)
            info.torchState.removeObserver(update)
            info.zoomState.removeObserver(update)
        }
    }

    override suspend fun takePhoto(): Bitmap {
        val imageCapture = imageCapture ?: throw CaptureException(null)
        // Turning the phone from one side to the other does not start the screen again.
        imageCapture.targetRotation = context.getSystemService(DisplayManager::class.java)
            .getDisplay(Display.DEFAULT_DISPLAY).rotation
        val zoomState = camera?.cameraInfo?.zoomState
        val start = TimeSource.Monotonic.markNow()
        val image = try {
            imageCapture.takePicture()
        } catch (e: ImageCaptureException) {
            throw CaptureException(e)
        }
        // What the camera did, and not only what the app asked for.
        val zoom = zoomState?.value?.zoomRatio
        return withContext(Dispatchers.Default) {
            image.use { it.toBitmap().rotate(it.imageInfo.rotationDegrees) }
        }.also { photo ->
            val time = start.elapsedNow().inWholeMilliseconds
            Log.i(TAG, "Took a photo of ${photo.width} x ${photo.height}, zoom $zoom, in $time ms")
        }
    }

    override fun setTorch(isOn: Boolean) {
        camera?.cameraControl?.enableTorch(isOn)
    }

    override fun zoomBy(factor: Float) {
        val camera = camera ?: return
        // Some cameras can also zoom out, to a wider view, but that makes plates harder to read.
        zoom = (zoom * factor).coerceIn(1f, camera.maxZoom)
        camera.cameraControl.setZoomRatio(zoom)
    }

    private val Camera.maxZoom get() = max(1f, cameraInfo.zoomState.value?.maxZoomRatio ?: 1f)

    @Composable
    override fun Preview(modifier: Modifier) {
        surfaceRequest?.let {
            CameraXViewfinder(it, modifier, contentScale = ContentScale.Crop)
        }
    }
}

private const val TAG = "PlateScanner"

/** Enough to read a plate that is a small part of the photo, without using too much memory. */
private val PHOTO_SIZE = Size(3072, 2304)

/** The preview and the photo need the same shape, so that the frame is in the same place. */
private fun resolution(strategy: ResolutionStrategy?) = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .apply { if (strategy != null) setResolutionStrategy(strategy) }
    .build()

private fun Bitmap.rotate(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}
