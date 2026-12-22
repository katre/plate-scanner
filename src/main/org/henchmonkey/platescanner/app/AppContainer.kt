package org.henchmonkey.platescanner.app

import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.data.ViolationsApi
import org.henchmonkey.platescanner.data.ViolationsRepository
import org.henchmonkey.platescanner.data.createHttpClient
import org.henchmonkey.platescanner.domain.PlateQuery

/** Creates the objects that the whole app shares. */
class AppContainer {
    private val violationsRepository by lazy {
        // There is no way to save a token yet.
        ViolationsRepository(ViolationsApi.create(createHttpClient(tokenProvider = { null })))
    }

    suspend fun findViolations(query: PlateQuery): LookupResult =
        violationsRepository.findViolations(query)
}
