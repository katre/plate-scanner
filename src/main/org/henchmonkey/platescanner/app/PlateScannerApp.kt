package org.henchmonkey.platescanner.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.henchmonkey.platescanner.data.LookupError
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.PlateWatcher
import org.henchmonkey.platescanner.ocr.PlateRecognizer
import org.henchmonkey.platescanner.settings.CaptureSettings
import org.henchmonkey.platescanner.settings.TokenStore
import org.henchmonkey.platescanner.ui.admin.AdminScreen
import org.henchmonkey.platescanner.ui.admin.AdminViewModel
import org.henchmonkey.platescanner.ui.capture.CaptureException
import org.henchmonkey.platescanner.ui.capture.CaptureScreen
import org.henchmonkey.platescanner.ui.capture.PlateCamera
import org.henchmonkey.platescanner.ui.capture.PlateCameraState
import org.henchmonkey.platescanner.ui.capture.ShutterState
import org.henchmonkey.platescanner.ui.capture.framedArea
import org.henchmonkey.platescanner.ui.capture.rememberCameraPermission
import org.henchmonkey.platescanner.ui.confirm.ConfirmScreen
import org.henchmonkey.platescanner.ui.confirm.ConfirmViewModel
import org.henchmonkey.platescanner.ui.confirm.CropScreen
import org.henchmonkey.platescanner.ui.confirm.PlatePhoto
import org.henchmonkey.platescanner.ui.results.ResultsScreen
import org.henchmonkey.platescanner.ui.results.ResultsUiState
import org.henchmonkey.platescanner.ui.results.ResultsViewModel
import org.henchmonkey.platescanner.ui.results.TicketDetailScreen

// Navigation needs access to the routes, so they cannot be private.
@Serializable
internal data object CaptureRoute

@Serializable
internal data object ConfirmRoute

@Serializable
internal data object CropRoute

@Serializable
internal data class ResultsRoute(val plate: String, val state: String)

@Serializable
internal data class TicketRoute(val summonsNumber: String)

@Serializable
internal data object AdminRoute

/** The whole app: its theme, its screens, and how to move between them. */
@Composable
fun PlateScannerApp(
    findViolations: suspend (PlateQuery, useToken: Boolean) -> LookupResult,
    testToken: suspend (String) -> LookupError?,
    tokenStore: TokenStore,
    captureSettings: CaptureSettings,
    camera: PlateCamera,
    plateRecognizer: PlateRecognizer,
    loadPhoto: suspend (Uri) -> Bitmap,
) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
    ) {
        val navController = rememberNavController()
        val confirmViewModelFactory = viewModelFactory {
            initializer {
                ConfirmViewModel(createSavedStateHandle(), tokenStore, plateRecognizer, loadPhoto)
            }
        }
        // It belongs to the confirm screen, so leaving that also discards the photo. The
        // capture screen uses it to pass on the photo, the crop screen to crop it, and the
        // results screen to discard it.
        val confirmViewModel: (NavBackStackEntry) -> ConfirmViewModel = { confirm ->
            ViewModelProvider.create(confirm, confirmViewModelFactory)[ConfirmViewModel::class]
        }
        val openConfirm = { navController.navigate(ConfirmRoute) { launchSingleTop = true } }
        val openConfirmForPhoto = {
            openConfirm()
            confirmViewModel(navController.getBackStackEntry<ConfirmRoute>())
        }
        // Null until it has been read from the file.
        val recognizesAutomatically by captureSettings.recognizesAutomatically
            .collectAsStateWithLifecycle(initialValue = null)
        val plateWatcher = remember { PlateWatcher() }
        val openAdmin = { navController.navigate(AdminRoute) { launchSingleTop = true } }
        NavHost(navController, startDestination = CaptureRoute) {
            composable<CaptureRoute> {
                val photoPicker = rememberLauncherForActivityResult(PickPlatePhoto()) { uri ->
                    // Null if the user picked nothing.
                    if (uri != null) openConfirmForPhoto().readPhoto(uri)
                }
                val permission = rememberCameraPermission()
                // This is only until the user leaves the screen, so it also stops the camera.
                val lifecycleOwner = LocalLifecycleOwner.current
                if (permission.isGranted) {
                    LaunchedEffect(lifecycleOwner) { camera.run(lifecycleOwner) }
                }
                val cameraState by camera.state.collectAsStateWithLifecycle()
                var shutter by remember { mutableStateOf(ShutterState.Ready) }
                val scope = rememberCoroutineScope()
                val openConfirmForCameraPhoto = { photo: Bitmap, preview: Size ->
                    // The user may have opened another screen in the meantime.
                    if (navController.currentDestination?.hasRoute<CaptureRoute>() == true) {
                        openConfirmForPhoto()
                            .readPhoto(photo, framedArea(photo.width, photo.height, preview))
                    }
                }
                var previewSize by remember { mutableStateOf<Size?>(null) }
                val isWatching = permission.isGranted && recognizesAutomatically == true &&
                    cameraState is PlateCameraState.Running && shutter != ShutterState.Taking
                LaunchedEffect(isWatching, previewSize) {
                    val size = previewSize
                    if (isWatching && size != null) {
                        val frame = waitForPlate(camera.frames, size, plateRecognizer, plateWatcher)
                        openConfirmForCameraPhoto(frame, size)
                    }
                }
                CaptureScreen(
                    camera = cameraState.takeIf { permission.isGranted },
                    shutter = shutter,
                    recognizesAutomatically = recognizesAutomatically,
                    preview = { modifier ->
                        camera.Preview(modifier.onSizeChanged { previewSize = it.toSize() })
                    },
                    onAllowCamera = permission.request,
                    onTakePhoto = { preview ->
                        shutter = ShutterState.Taking
                        scope.launch {
                            shutter = try {
                                openConfirmForCameraPhoto(camera.takePhoto(), preview)
                                ShutterState.Ready
                            } catch (e: CaptureException) {
                                ShutterState.Failed
                            }
                        }
                    },
                    onTorchChange = camera::setTorch,
                    onZoom = camera::zoomBy,
                    onRecognizesAutomaticallyChange = { isOn ->
                        scope.launch {
                            try {
                                captureSettings.setRecognizesAutomatically(isOn)
                            } catch (e: IOException) {
                                // The checkbox does not change, so the user can try again.
                            }
                        }
                    },
                    onPickPhoto = {
                        photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    },
                    onTypePlate = openConfirm,
                    onOpenAdmin = openAdmin,
                )
            }
            composable<ConfirmRoute> { entry ->
                val viewModel = remember(entry) { confirmViewModel(entry) }
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val isTokenLost by viewModel.isTokenLost.collectAsStateWithLifecycle()
                // Otherwise the camera would open this screen again after Retake.
                val seenPlate = (uiState.photo as? PlatePhoto.Read)?.plates?.firstOrNull()
                LaunchedEffect(seenPlate) { seenPlate?.let(plateWatcher::ignore) }
                // Does nothing on a second tap, which would close the capture screen.
                val closeConfirm: () -> Unit = {
                    navController.popBackStack<ConfirmRoute>(inclusive = true)
                }
                ConfirmScreen(
                    uiState = uiState,
                    isTokenLost = isTokenLost,
                    onDismissLostToken = viewModel::dismissLostToken,
                    onRetakePhoto = closeConfirm,
                    onCropPhoto = { navController.navigate(CropRoute) { launchSingleTop = true } },
                    onPlateChange = viewModel::setPlate,
                    onStateChange = viewModel::setState,
                    onLookUp = { query ->
                        // A second tap must not open the screen twice.
                        navController.navigate(ResultsRoute(query.plate, query.state)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenAdmin = openAdmin,
                    onBack = closeConfirm,
                )
            }
            composable<CropRoute> { entry ->
                val confirm = remember(entry) { navController.getBackStackEntry<ConfirmRoute>() }
                val viewModel = remember(confirm) { confirmViewModel(confirm) }
                val goBack: () -> Unit = {
                    navController.popBackStack<ConfirmRoute>(inclusive = false)
                }
                // Keep showing this photo while the screen closes.
                val photo = remember { viewModel.uiState.value.photo as? PlatePhoto.Read }
                if (photo != null) {
                    CropScreen(
                        photo = photo.photo,
                        start = photo.area,
                        onCrop = { area ->
                            viewModel.crop(area)
                            goBack()
                        },
                        onBack = goBack,
                    )
                } else {
                    // Android closed the app in the background, so the photo is gone.
                    LaunchedEffect(Unit) { goBack() }
                }
            }
            composable<ResultsRoute> { entry ->
                val viewModel = resultsViewModel(entry, findViolations)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val confirm = remember(entry) { navController.getBackStackEntry<ConfirmRoute>() }
                val photoOwner = remember(confirm) { confirmViewModel(confirm) }
                val isLoaded = uiState is ResultsUiState.Loaded
                LaunchedEffect(isLoaded) { if (isLoaded) photoOwner.discardPhoto() }
                ResultsScreen(
                    query = viewModel.query,
                    uiState = uiState,
                    onEdit = { navController.popBackStack<ConfirmRoute>(inclusive = false) },
                    onRetry = viewModel::retry,
                    onRetryWithoutToken = viewModel::retryWithoutToken,
                    onOpenTicket = { violation ->
                        navController.navigate(TicketRoute(violation.summonsNumber)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenAdmin = openAdmin,
                )
            }
            composable<TicketRoute> { entry ->
                val results = remember(entry) { navController.getBackStackEntry<ResultsRoute>() }
                val viewModel = resultsViewModel(results, findViolations)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val goBack: () -> Unit = {
                    navController.popBackStack<ResultsRoute>(inclusive = false)
                }
                val violation = (uiState as? ResultsUiState.Loaded)?.violations
                    ?.find { it.summonsNumber == entry.toRoute<TicketRoute>().summonsNumber }
                if (violation != null) {
                    TicketDetailScreen(violation, onBack = goBack)
                } else {
                    // Android closed the app in the background, so the plate is being looked
                    // up again. The results screen shows the progress, and any error.
                    LaunchedEffect(Unit) { goBack() }
                }
            }
            composable<AdminRoute> {
                val viewModel = viewModel { AdminViewModel(tokenStore, testToken) }
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                AdminScreen(
                    uiState = uiState,
                    input = viewModel.input,
                    onSave = viewModel::save,
                    onRemove = viewModel::remove,
                    onTest = viewModel::test,
                    // Does nothing on a second tap, which would close the screen below.
                    onBack = { navController.popBackStack<AdminRoute>(inclusive = true) },
                )
            }
        }
    }
}

/** The tickets of the results screen, which the ticket screen also uses. */
@Composable
private fun resultsViewModel(
    results: NavBackStackEntry,
    findViolations: suspend (PlateQuery, useToken: Boolean) -> LookupResult,
): ResultsViewModel = viewModel(viewModelStoreOwner = results) {
    val route = results.toRoute<ResultsRoute>()
    ResultsViewModel(
        query = requireNotNull(PlateQuery.of(route.plate, route.state)),
        findViolations = findViolations,
    )
}
