package org.henchmonkey.platescanner.data

import org.henchmonkey.platescanner.domain.Violation

/** The result of looking up a plate. */
sealed interface LookupResult {
    /** @property violations every ticket, in no particular order; may be empty */
    data class Success(val violations: List<Violation>) : LookupResult

    /** The phone is offline, or the request took too long. */
    data object NetworkError : LookupResult

    /**
     * There were too many requests, even after trying again.
     *
     * @property usedToken false if saving a token could help
     */
    data class RateLimited(val usedToken: Boolean) : LookupResult

    /** The server did not accept the saved token. */
    data object TokenRejected : LookupResult

    /** Any other error from the server, or a response in an unknown format. */
    data object ServerError : LookupResult
}
