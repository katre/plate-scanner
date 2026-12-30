package org.henchmonkey.platescanner.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import org.henchmonkey.platescanner.data.LookupError
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.data.ViolationsApi
import org.henchmonkey.platescanner.data.ViolationsRepository
import org.henchmonkey.platescanner.data.createHttpClient
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.ocr.MlKitPlateRecognizer
import org.henchmonkey.platescanner.ocr.PlateRecognizer
import org.henchmonkey.platescanner.ocr.loadPhoto
import org.henchmonkey.platescanner.settings.CaptureSettings
import org.henchmonkey.platescanner.settings.DataStoreCaptureSettings
import org.henchmonkey.platescanner.settings.KeystoreTokenStore
import org.henchmonkey.platescanner.settings.TokenStore
import org.henchmonkey.platescanner.ui.capture.CameraXPlateCamera
import org.henchmonkey.platescanner.ui.capture.PlateCamera

/** Creates the objects that the whole app shares. */
class AppContainer(private val context: Context) {
    val tokenStore: TokenStore = KeystoreTokenStore(context)

    val captureSettings: CaptureSettings = DataStoreCaptureSettings(context)

    val camera: PlateCamera = CameraXPlateCamera(context)

    val plateRecognizer: PlateRecognizer = MlKitPlateRecognizer()

    suspend fun loadPhoto(uri: Uri): Bitmap = loadPhoto(context.contentResolver, uri)

    private val violationsRepository by lazy {
        ViolationsRepository(ViolationsApi.create(createHttpClient(StoredTokenProvider(tokenStore))))
    }

    suspend fun findViolations(query: PlateQuery, useToken: Boolean): LookupResult =
        violationsRepository.findViolations(query, useToken)

    suspend fun testToken(token: String): LookupError? = violationsRepository.testToken(token)
}
