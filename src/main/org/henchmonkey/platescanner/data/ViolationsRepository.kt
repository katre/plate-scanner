package org.henchmonkey.platescanner.data

import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import retrofit2.HttpException

/** Looks up the tickets of a plate. */
class ViolationsRepository(private val api: ViolationsApi) {
    /** @param useToken false to send no token, even if one is saved */
    suspend fun findViolations(query: PlateQuery, useToken: Boolean = true): LookupResult =
        catchErrors(onError = { it }) {
            LookupResult.Success(fetchAllPages(query, if (useToken) null else TokenOverride(null)))
        }

    /** Checks a token, which does not need to be saved. Returns null if it works. */
    suspend fun testToken(token: String): LookupError? = catchErrors(onError = { it }) {
        api.checkToken(TokenOverride(token))
        null
    }

    private inline fun <T> catchErrors(onError: (LookupError) -> T, request: () -> T): T = try {
        request()
    } catch (e: HttpException) {
        onError(
            when {
                e.code() == HTTP_TOO_MANY_REQUESTS -> LookupResult.RateLimited(e.usedToken())
                e.code() == HTTP_FORBIDDEN && e.usedToken() -> LookupResult.TokenRejected
                else -> LookupResult.ServerError
            },
        )
    } catch (e: SerializationException) {
        onError(LookupResult.ServerError)
    } catch (e: UnusableTokenException) {
        onError(LookupResult.TokenRejected)
    } catch (e: IOException) {
        onError(LookupResult.NetworkError)
    }

    private suspend fun fetchAllPages(
        query: PlateQuery,
        tokenOverride: TokenOverride?,
    ): List<Violation> {
        // The dataset can change between two pages, which can repeat a ticket.
        val violations = LinkedHashMap<String, Violation>()
        var offset = 0
        do {
            val page = retryIfRateLimited {
                api.getViolations(
                    // PlateQuery only allows characters that are safe here.
                    where = "plate='${query.plate}' AND state='${query.state}'",
                    order = "summons_number",
                    limit = PAGE_SIZE,
                    offset = offset,
                    tokenOverride = tokenOverride,
                )
            }
            page.associateByTo(violations, { it.summonsNumber }, { it.toViolation() })
            offset += PAGE_SIZE
        } while (page.size == PAGE_SIZE)
        return violations.values.toList()
    }

    private suspend fun <T> retryIfRateLimited(request: suspend () -> T): T {
        for (delay in RETRY_DELAYS) {
            try {
                return request()
            } catch (e: HttpException) {
                if (e.code() != HTTP_TOO_MANY_REQUESTS) throw e
            }
            delay(delay)
        }
        return request()
    }

    /** Checks the request that was sent, because the saved token may have changed since. */
    private fun HttpException.usedToken(): Boolean =
        response()?.raw()?.networkResponse?.request?.header(TOKEN_HEADER) != null

    private companion object {
        const val PAGE_SIZE = 1000
        const val HTTP_FORBIDDEN = 403
        const val HTTP_TOO_MANY_REQUESTS = 429
        val RETRY_DELAYS = listOf(1.seconds, 3.seconds)
    }
}
