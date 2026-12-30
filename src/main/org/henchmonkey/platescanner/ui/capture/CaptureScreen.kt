package org.henchmonkey.platescanner.ui.capture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.henchmonkey.platescanner.ui.accessibility.ScreenTitle
import org.henchmonkey.platescanner.ui.accessibility.announce
import org.henchmonkey.platescanner.ui.frame.drawPlateFrame
import org.henchmonkey.platescanner.ui.menu.AppMenu

enum class ShutterState { Ready, Taking, Failed }

/**
 * The first screen, where the user points the camera at a plate, or chooses another way to
 * enter it.
 *
 * @param camera null if the app does not have permission to use it
 * @param shutter whether a photo is being taken
 * @param recognizesAutomatically whether to use a plate as soon as the camera sees it, or null
 *   while that is not known yet
 * @param onTakePhoto gets the size of the preview on the screen
 * @param onZoom gets how much larger to make what the camera sees, compared to now
 * @param preview shows what the camera sees
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(
    camera: PlateCameraState?,
    shutter: ShutterState,
    recognizesAutomatically: Boolean?,
    preview: @Composable (Modifier) -> Unit,
    onAllowCamera: () -> Unit,
    onTakePhoto: (preview: Size) -> Unit,
    onTorchChange: (Boolean) -> Unit,
    onZoom: (factor: Float) -> Unit,
    onRecognizesAutomaticallyChange: (Boolean) -> Unit,
    onPickPhoto: () -> Unit,
    onTypePlate: () -> Unit,
    onOpenAdmin: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle(stringResource(R.string.capture_title)) },
                actions = { AppMenu(onOpenAdmin) },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (camera) {
                    null -> Message(R.string.capture_no_permission) {
                        Button(onClick = onAllowCamera) {
                            Text(stringResource(R.string.capture_allow_camera))
                        }
                    }
                    PlateCameraState.Failed -> Message(R.string.capture_camera_failed)
                    PlateCameraState.Starting -> {}
                    is PlateCameraState.Running -> Viewfinder(
                        camera,
                        isTakingPhoto = shutter == ShutterState.Taking,
                        preview,
                        onTakePhoto,
                        onTorchChange,
                        onZoom,
                    )
                }
            }
            if (shutter == ShutterState.Failed) {
                val message = stringResource(R.string.capture_photo_failed)
                Text(
                    message,
                    modifier = Modifier
                        .padding(start = 16.dp, top = 16.dp, end = 16.dp)
                        .announce(message),
                )
            }
            val canUseCamera = camera != null && camera != PlateCameraState.Failed
            if (canUseCamera && recognizesAutomatically != null) {
                RecognizeCheckbox(recognizesAutomatically, onRecognizesAutomaticallyChange)
            }
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedButton(onClick = onPickPhoto, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.capture_pick_photo))
                }
                OutlinedButton(onClick = onTypePlate, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.capture_type_plate))
                }
            }
        }
    }
}

@Composable
private fun RecognizeCheckbox(isOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(isOn, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The whole row can be tapped.
        Checkbox(checked = isOn, onCheckedChange = null)
        Text(stringResource(R.string.capture_recognize))
    }
}

@Composable
private fun Message(text: Int, action: @Composable () -> Unit = {}) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(text))
        action()
    }
}

@Composable
private fun Viewfinder(
    camera: PlateCameraState.Running,
    isTakingPhoto: Boolean,
    preview: @Composable (Modifier) -> Unit,
    onTakePhoto: (preview: Size) -> Unit,
    onTorchChange: (Boolean) -> Unit,
    onZoom: (factor: Float) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val size = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        preview(Modifier.fillMaxSize())
        val description = stringResource(R.string.capture_preview)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = description }
                .then(if (camera.zoom == null) Modifier else Modifier.zoomable(camera.zoom.ratio, onZoom)),
        ) {
            drawPlateFrame()
        }
        FilledIconButton(
            onClick = { onTakePhoto(size) },
            modifier = Modifier
                // Keep it outside the frame, which leaves space at the sides of a wide preview.
                .align(if (size.width > size.height) Alignment.CenterEnd else Alignment.BottomCenter)
                .padding(16.dp)
                .size(64.dp),
            enabled = !isTakingPhoto,
        ) {
            if (isTakingPhoto) {
                val taking = stringResource(R.string.capture_taking_photo)
                CircularProgressIndicator(Modifier.semantics { contentDescription = taking })
            } else {
                Icon(
                    painter = painterResource(R.drawable.capture_shutter),
                    contentDescription = stringResource(R.string.capture_take_photo),
                )
            }
        }
        camera.zoom?.let { zoom ->
            ZoomButton(zoom, onZoom, Modifier.align(Alignment.BottomStart).padding(16.dp))
        }
        camera.isTorchOn?.let { isOn ->
            FilledTonalIconButton(
                onClick = { onTorchChange(!isOn) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (isOn) R.drawable.capture_torch_off else R.drawable.capture_torch_on,
                    ),
                    contentDescription = stringResource(
                        if (isOn) R.string.capture_torch_off else R.string.capture_torch_on,
                    ),
                )
            }
        }
    }
}

/** Shows the zoom, and changes it with one tap, for people who hold the phone in one hand. */
@Composable
private fun ZoomButton(zoom: CameraZoom, onZoom: (factor: Float) -> Unit, modifier: Modifier) {
    val description = stringResource(R.string.capture_zoom_to, zoomText(zoom.next))
    FilledTonalButton(
        onClick = { onZoom(zoom.next / zoom.ratio) },
        modifier = modifier.semantics { contentDescription = description },
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Text(stringResource(R.string.capture_zoom_short, zoomText(zoom.ratio)))
    }
}

/** With one decimal, but only if it is not zero. */
private fun zoomText(ratio: Float): String {
    val tenths = (ratio * 10).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}" else "%.1f".format(ratio)
}

/** Zooms by moving two fingers apart or together, or with the actions of a screen reader. */
@Composable
private fun Modifier.zoomable(zoom: Float, onZoom: (factor: Float) -> Unit): Modifier {
    val currentOnZoom by rememberUpdatedState(onZoom)
    val position = stringResource(R.string.capture_zoom, "%.1f".format(zoom))
    val zoomIn = stringResource(R.string.capture_zoom_in)
    val zoomOut = stringResource(R.string.capture_zoom_out)
    return this
        .semantics {
            stateDescription = position
            customActions = listOf(zoomIn to ZOOM_STEP, zoomOut to 1 / ZOOM_STEP)
                .map { (label, factor) ->
                    CustomAccessibilityAction(label) {
                        currentOnZoom(factor)
                        true
                    }
                }
        }
        .pointerInput(Unit) {
            detectTransformGestures { _, _, factor, _ ->
                // Moving one finger does not zoom.
                if (factor != 1f) currentOnZoom(factor)
            }
        }
}

private const val ZOOM_STEP = 1.5f
