package org.henchmonkey.platescanner.app

import android.content.Intent
import android.provider.MediaStore
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PickPlatePhotoTest {
    @Test
    fun asksForPhotosOfPlates() {
        val intent = createIntent(PickPlatePhoto(canHighlight = true))

        val highlight = intent.getBundleExtra(HIGHLIGHT)!!
        assertEquals(
            "license plate",
            highlight.getString(MediaStore.KEY_PICK_IMAGES_HIGHLIGHT_SEARCH_TEXT_QUERY),
        )
        assertEquals(
            MediaStore.PICK_IMAGES_HIGHLIGHT_TYPE_COLLAPSED,
            highlight.getInt(MediaStore.KEY_PICK_IMAGES_HIGHLIGHT_TYPE, -1),
        )
    }

    @Test
    fun doesNotAskOlderVersionsOfAndroid() {
        // These tests run on Android 15.
        assertFalse(createIntent(PickPlatePhoto()).hasExtra(HIGHLIGHT))
    }

    private fun createIntent(contract: PickPlatePhoto): Intent {
        val request = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
        val intent = contract.createIntent(RuntimeEnvironment.getApplication(), request)
        assertEquals(MediaStore.ACTION_PICK_IMAGES, intent.action)
        assertEquals("image/*", intent.type)
        return intent
    }

    private companion object {
        const val HIGHLIGHT = MediaStore.EXTRA_PICK_IMAGES_HIGHLIGHT_SEARCH_RESULTS
    }
}
