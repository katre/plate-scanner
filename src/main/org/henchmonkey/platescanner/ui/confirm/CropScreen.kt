package org.henchmonkey.platescanner.ui.confirm

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.roundToInt
import org.henchmonkey.platescanner.domain.TextBox
import org.henchmonkey.platescanner.ui.accessibility.ScreenTitle
import org.henchmonkey.platescanner.ui.frame.drawPlateFrame
import org.henchmonkey.platescanner.ui.frame.plateFrame
import org.henchmonkey.platescanner.ui.menu.BackButton

/**
 * Lets the user show where the plate is, by moving and zooming the photo behind a frame.
 *
 * @param start the part of the photo to start with
 * @param onCrop gets the part of the photo in the frame, which can reach past its edges
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropScreen(photo: Bitmap, start: TextBox, onCrop: (TextBox) -> Unit, onBack: () -> Unit) {
    var area by rememberSaveable(stateSaver = cropAreaSaver) {
        mutableStateOf(CropArea.around(start))
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle(stringResource(R.string.crop_title)) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.crop_instructions))
            val image = remember(photo) { photo.asImageBitmap() }
            val description = stringResource(R.string.crop_photo)
            val position = stringResource(
                R.string.crop_position,
                "%.1f".format(area.zoom(photo.width, photo.height)),
                (100 * area.centerX / photo.width).roundToInt(),
                (100 * area.centerY / photo.height).roundToInt(),
            )
            val actions = cropActions { right, down, zoom ->
                area = area.step(photo.width, photo.height, right, down, zoom)
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .semantics {
                        contentDescription = description
                        stateDescription = position
                        customActions = actions
                    }
                    .pointerInput(photo) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            area = area.transform(
                                photoWidth = photo.width,
                                photoHeight = photo.height,
                                frameWidth = plateFrame(size.toSize()).width,
                                fingers = centroid - size.toSize().center,
                                pan = pan,
                                zoom = zoom,
                            )
                        }
                    },
            ) {
                drawPhoto(image, area)
                drawPlateFrame()
            }
            Button(onClick = { onCrop(area.toBox()) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.crop_done))
            }
        }
    }
}

/** For people who cannot move the photo with their fingers, such as with a screen reader. */
@Composable
private fun cropActions(
    onStep: (right: Float, down: Float, zoom: Float) -> Unit,
): List<CustomAccessibilityAction> {
    @Composable
    fun action(label: Int, right: Float = 0f, down: Float = 0f, zoom: Float = 1f) =
        CustomAccessibilityAction(stringResource(label)) {
            onStep(right, down, zoom)
            true
        }
    return listOf(
        action(R.string.crop_zoom_in, zoom = ZOOM_STEP),
        action(R.string.crop_zoom_out, zoom = 1 / ZOOM_STEP),
        action(R.string.crop_move_left, right = -MOVE_STEP),
        action(R.string.crop_move_right, right = MOVE_STEP),
        action(R.string.crop_move_up, down = -MOVE_STEP),
        action(R.string.crop_move_down, down = MOVE_STEP),
    )
}

private const val ZOOM_STEP = 1.5f

/** Relative to the size of the frame, so a plate cannot be skipped. */
private const val MOVE_STEP = 0.25f

private fun DrawScope.drawPhoto(image: ImageBitmap, area: CropArea) {
    val scale = plateFrame(size).width / area.width
    withTransform({
        translate(center.x, center.y)
        scale(scale, scale, pivot = Offset.Zero)
        translate(-area.centerX, -area.centerY)
    }) {
        drawImage(image)
    }
}

private val cropAreaSaver = listSaver<CropArea, Float>(
    save = { listOf(it.centerX, it.centerY, it.width) },
    restore = { (centerX, centerY, width) -> CropArea(centerX, centerY, width) },
)
