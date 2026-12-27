package org.henchmonkey.platescanner.ui.capture

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/** @property request asks for the permission, or opens Android's settings if it no longer asks */
class CameraPermission(val isGranted: Boolean, val request: () -> Unit)

/** Asks for permission to use the camera once, unless the user has denied it before. */
@Composable
fun rememberCameraPermission(): CameraPermission {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var isGranted by remember { mutableStateOf(context.canUseCamera()) }
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    var openSettingsIfDenied by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        isGranted = granted
        // Android denies it without asking if the user has denied it twice.
        if (!granted && openSettingsIfDenied && !activity.wasDeniedOnce()) {
            context.openAppSettings()
        }
    }
    LaunchedEffect(Unit) {
        if (!isGranted && !hasAsked && !activity.wasDeniedOnce()) {
            hasAsked = true
            launcher.launch(Manifest.permission.CAMERA)
        }
    }
    // The user may have changed it in the settings.
    LifecycleResumeEffect(Unit) {
        isGranted = context.canUseCamera()
        onPauseOrDispose {}
    }

    return CameraPermission(isGranted) {
        // If it was denied once, Android asks again, and the user can answer there.
        openSettingsIfDenied = !activity.wasDeniedOnce()
        launcher.launch(Manifest.permission.CAMERA)
    }
}

private fun Context.canUseCamera() =
    checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Android says this only after the first time, not before it or after the second. */
private fun Activity?.wasDeniedOnce() =
    this != null && shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)

private fun Context.openAppSettings() = startActivity(
    Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    ),
)
