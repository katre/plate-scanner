package org.henchmonkey.platescanner.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as PlateScannerApplication).container
        setContent {
            PlateScannerApp(
                container::findViolations,
                container::testToken,
                container.tokenStore,
                container.captureSettings,
                container.camera,
                container.plateRecognizer,
                container::loadPhoto,
            )
        }
    }
}
