package org.henchmonkey.platescanner.ui.capture

import android.content.Context
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.TorchState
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Uses the camera with CameraX. Call it only from the main thread. */
class CameraXPlateCamera(private val context: Context) : PlateCamera {
    private val mutableState = MutableStateFlow<PlateCameraState>(PlateCameraState.Starting)
    override val state: StateFlow<PlateCameraState> = mutableState.asStateFlow()

    private var surfaceRequest by mutableStateOf<SurfaceRequest?>(null)
    private var camera: Camera? = null

    /** When the phone is turned, the new screen has to wait until the old one is finished. */
    private val mutex = Mutex()

    override suspend fun run(owner: LifecycleOwner) = mutex.withLock {
        mutableState.value = PlateCameraState.Starting
        val preview = Preview.Builder().build().apply { setSurfaceProvider { surfaceRequest = it } }
        var provider: ProcessCameraProvider? = null
        try {
            provider = ProcessCameraProvider.awaitInstance(context)
            val camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            this.camera = camera
            showStateOf(camera, owner)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // CameraX does not say what it can throw. Without a camera, the user can still
            // pick a photo or type the plate.
            mutableState.value = PlateCameraState.Failed
        } finally {
            provider?.unbind(preview)
            camera = null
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
                    )
                }
        }
        info.cameraState.observe(owner, update)
        info.torchState.observe(owner, update)
        try {
            awaitCancellation()
        } finally {
            info.cameraState.removeObserver(update)
            info.torchState.removeObserver(update)
        }
    }

    override fun setTorch(isOn: Boolean) {
        camera?.cameraControl?.enableTorch(isOn)
    }

    @Composable
    override fun Preview(modifier: Modifier) {
        surfaceRequest?.let {
            CameraXViewfinder(it, modifier, contentScale = ContentScale.Crop)
        }
    }
}
