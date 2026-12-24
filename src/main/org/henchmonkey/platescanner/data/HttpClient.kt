package org.henchmonkey.platescanner.data

import java.io.IOException
import java.time.Duration
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

internal const val TOKEN_HEADER = "X-App-Token"

/** Provides the user's Socrata app token. */
fun interface TokenProvider {
    /** Returns null if no token is saved. Called for each request, on a background thread. */
    fun getToken(): String?
}

/** Whether a token has only characters that can be sent. The server may still reject it. */
fun isValidToken(token: String): Boolean = token.isNotEmpty() && token.all { it in '!'..'~' }

/**
 * Attached to a request to use this token instead of the saved one.
 *
 * This is not a data class, so that the token cannot end up in a log.
 *
 * @property token null to send no token
 */
class TokenOverride(val token: String?)

/** The token cannot be sent. The message must not include the token. */
internal class UnusableTokenException : IOException("The app token has invalid characters")

/**
 * Creates the client for requests to NYC Open Data.
 *
 * It does not log requests, because their URLs contain plates.
 *
 * @param tokenHost the only server that receives the token
 * @param timeout the limit for a whole request, including the response
 */
fun createHttpClient(
    tokenProvider: TokenProvider,
    tokenHost: String = ViolationsApi.DEFAULT_URL.host,
    timeout: Duration = Duration.ofSeconds(15),
): OkHttpClient = OkHttpClient.Builder()
    .callTimeout(timeout)
    // Never follow a redirect from HTTPS to HTTP.
    .followSslRedirects(false)
    // A network interceptor also runs for each redirect, so the token cannot follow a
    // redirect to another server.
    .addNetworkInterceptor(TokenInterceptor(tokenProvider, tokenHost))
    .build()

private class TokenInterceptor(
    private val tokenProvider: TokenProvider,
    private val tokenHost: String,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        // OkHttp copies the headers of the first request to a redirect.
        val request = chain.request().newBuilder().removeHeader(TOKEN_HEADER)
        if (chain.request().url.host == tokenHost) {
            val override = chain.request().tag(TokenOverride::class.java)
            val token = if (override != null) override.token else tokenProvider.getToken()
            if (token != null) {
                // OkHttp would refuse these too, but its message includes the token.
                if (!isValidToken(token)) throw UnusableTokenException()
                request.header(TOKEN_HEADER, token)
            }
        }
        return chain.proceed(request.build())
    }
}
