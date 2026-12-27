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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import org.henchmonkey.platescanner.domain.TextBox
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
                title = { Text(stringResource(R.string.crop_title)) },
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
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .semantics { contentDescription = description }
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
