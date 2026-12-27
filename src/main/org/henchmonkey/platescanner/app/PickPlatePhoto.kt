package org.henchmonkey.platescanner.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia

/**
 * Opens Android's photo picker, with photos of plates above the recent ones if it can.
 *
 * The picker forgets what the user searched for each time, and does not tell the app, so
 * this saves searching for plates again.
 */
class PickPlatePhoto(private val canHighlight: Boolean = isHighlightSupported()) : PickVisualMedia() {
    override fun createIntent(context: Context, input: PickVisualMediaRequest): Intent {
        val intent = super.createIntent(context, input)
        // Phones without Android's own picker use another app, which may not know the option.
        if (canHighlight && intent.action == MediaStore.ACTION_PICK_IMAGES) {
            val highlight = Bundle().apply {
                putInt(
                    MediaStore.KEY_PICK_IMAGES_HIGHLIGHT_TYPE,
                    MediaStore.PICK_IMAGES_HIGHLIGHT_TYPE_COLLAPSED,
                )
                putString(MediaStore.KEY_PICK_IMAGES_HIGHLIGHT_SEARCH_TEXT_QUERY, "license plate")
            }
            intent.putExtra(MediaStore.EXTRA_PICK_IMAGES_HIGHLIGHT_SEARCH_RESULTS, highlight)
        }
        return intent
    }

    private companion object {
        /** Added in version 36.1. */
        fun isHighlightSupported() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
            Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1
    }
}
