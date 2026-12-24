package org.henchmonkey.platescanner.app

import android.app.Application

class PlateScannerApplication : Application() {
    val container by lazy { AppContainer(this) }
}
