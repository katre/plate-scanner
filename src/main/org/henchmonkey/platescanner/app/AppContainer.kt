package org.henchmonkey.platescanner.app

import android.content.Context
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.data.ViolationsApi
import org.henchmonkey.platescanner.data.ViolationsRepository
import org.henchmonkey.platescanner.data.createHttpClient
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.settings.KeystoreTokenStore
import org.henchmonkey.platescanner.settings.TokenStore

/** Creates the objects that the whole app shares. */
class AppContainer(context: Context) {
    private val tokenStore: TokenStore = KeystoreTokenStore(context)

    private val violationsRepository by lazy {
        ViolationsRepository(ViolationsApi.create(createHttpClient(StoredTokenProvider(tokenStore))))
    }

    suspend fun findViolations(query: PlateQuery): LookupResult =
        violationsRepository.findViolations(query)
}
