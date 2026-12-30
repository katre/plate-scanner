package org.henchmonkey.platescanner.app

import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Checks the app's manifest after the libraries' manifests are merged into it. */
@RunWith(RobolectricTestRunner::class)
class ManifestTest {
    @Test
    fun needsOnlyTheInternetAndCamera() {
        val context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val own = "${context.packageName}."

        assertEquals(
            setOf("android.permission.CAMERA", "android.permission.INTERNET"),
            // AndroidX adds one that only protects the app from other apps.
            info.requestedPermissions.orEmpty().filterNot { it.startsWith(own) }.toSet(),
        )
    }

    @Test
    fun mlKitCannotUploadUsageData() {
        val context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS,
        )
        val names = info.services.orEmpty().map { it.name } + info.receivers.orEmpty().map { it.name }

        // Otherwise the libraries' manifests were not merged, and this proves nothing.
        assertTrue("$names", names.any { it.startsWith("com.google.mlkit.") })
        assertEquals(emptyList<String>(), names.filter { "datatransport" in it })
    }

    @Test
    fun hasAnIconThatCanMatchTheWallpaper() {
        val context = RuntimeEnvironment.getApplication()

        val icon = context.getDrawable(context.applicationInfo.icon)

        assertNotNull((icon as AdaptiveIconDrawable).monochrome)
    }
}
