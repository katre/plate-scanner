package org.henchmonkey.platescanner.data

import java.math.BigDecimal
import java.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViolationsRepositoryTest {
    @get:Rule
    val server = MockWebServer()

    private val query = PlateQuery.of("ABC1234", "NY")!!

    /** The delays before trying again, which the tests skip. */
    private var waitedMillis = 0L

    private fun lookUp(
        token: String? = null,
        tokenHost: String = server.hostName,
        timeout: Duration = Duration.ofSeconds(15),
        useToken: Boolean = true,
    ): LookupResult {
        val client = createHttpClient({ token }, tokenHost, timeout)
        val repository = ViolationsRepository(ViolationsApi.create(client, server.url("/")))
        lateinit var result: LookupResult
        runTest {
            result = repository.findViolations(query, useToken)
            waitedMillis = currentTime
        }
        return result
    }

    /** Tests a token while another one is saved. */
    private fun testToken(token: String): LookupError? {
        val client = createHttpClient({ "saved-token" }, server.hostName)
        val repository = ViolationsRepository(ViolationsApi.create(client, server.url("/")))
        return runBlocking { repository.testToken(token) }
    }

    private fun findViolations() = (lookUp() as LookupResult.Success).violations

    private fun enqueueError(code: Int) {
        server.enqueue(MockResponse().setResponseCode(code).setBody("""{"error": true}"""))
    }

    private fun sentToken() = server.takeRequest().getHeader("X-App-Token")

    private fun enqueue(body: String) {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json;charset=utf-8").setBody(body),
        )
    }

    /** A page with a ticket for each of these numbers. */
    private fun page(numbers: IntRange) =
        numbers.joinToString(",", "[", "]") { """{"summons_number": "$it"}""" }

    @Test
    fun sendsTheQuery() {
        enqueue("[]")

        findViolations()

        val url = server.takeRequest().requestUrl!!
        assertEquals("/resource/nc67-uf89.json", url.encodedPath)
        assertEquals(
            mapOf(
                "\$where" to "plate='ABC1234' AND state='NY'",
                "\$order" to "summons_number",
                "\$limit" to "1000",
                "\$offset" to "0",
            ),
            url.queryParameterNames.associateWith { url.queryParameter(it) },
        )
    }

    @Test
    fun returnsTickets() {
        enqueue(
            """
            [
              {"summons_number": "1000000001", "plate": "ABC1234", "amount_due": "76.25"},
              {"summons_number": "1000000002", "violation": "FIRE HYDRANT", "new_field": []}
            ]
            """,
        )

        assertEquals(
            listOf(
                Violation("1000000001", plate = "ABC1234", amountDue = BigDecimal("76.25")),
                Violation("1000000002", type = "FIRE HYDRANT"),
            ),
            findViolations(),
        )
    }

    @Test
    fun returnsNothingForAnUnknownPlate() {
        enqueue("[]")

        assertEquals(emptyList<Violation>(), findViolations())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun fetchesEveryPage() {
        enqueue(page(1..1000))
        enqueue(page(1001..2000))
        enqueue(page(2001..2005))

        assertEquals((1..2005).map { "$it" }, findViolations().map { it.summonsNumber })
        assertEquals(
            listOf("0", "1000", "2000"),
            List(server.requestCount) {
                server.takeRequest().requestUrl!!.queryParameter("\$offset")
            },
        )
    }

    @Test
    fun checksForAnotherPageAfterAFullOne() {
        enqueue(page(1..1000))
        enqueue("[]")

        assertEquals(1000, findViolations().size)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun dropsTicketsRepeatedOnTheNextPage() {
        enqueue(page(1..1000))
        enqueue(page(1000..1001))

        assertEquals((1..1001).map { "$it" }, findViolations().map { it.summonsNumber })
    }

    @Test
    fun sendsTheTokenWithEveryPage() {
        enqueue(page(1..1000))
        enqueue("[]")

        lookUp(token = "made-up-token")

        assertEquals(listOf("made-up-token", "made-up-token"), List(2) { sentToken() })
    }

    @Test
    fun sendsNoTokenIfNoneIsSaved() {
        enqueue("[]")

        lookUp(token = null)

        assertNull(sentToken())
    }

    @Test
    fun looksUpWithoutTheSavedToken() {
        enqueue(page(1..1000))
        enqueue("[]")

        lookUp(token = "made-up-token", useToken = false)

        assertEquals(listOf(null, null), List(2) { sentToken() })
    }

    @Test
    fun testsATokenInsteadOfTheSavedOne() {
        enqueue(page(1..1))

        assertNull(testToken("made-up-token"))

        val request = server.takeRequest()
        assertEquals("made-up-token", request.getHeader("X-App-Token"))
        val url = request.requestUrl!!
        assertEquals("/resource/nc67-uf89.json", url.encodedPath)
        assertEquals(setOf("\$select", "\$limit"), url.queryParameterNames)
        assertEquals("1", url.queryParameter("\$limit"))
    }

    @Test
    fun reportsWhyATokenDoesNotWork() {
        val errors = mapOf(
            403 to LookupResult.TokenRejected,
            429 to LookupResult.RateLimited(usedToken = true),
            500 to LookupResult.ServerError,
        )
        for ((code, error) in errors) {
            enqueueError(code)
            assertEquals("$code", error, testToken("made-up-token"))
        }
        assertEquals(LookupResult.TokenRejected, testToken("made up"))
        assertEquals(errors.size, server.requestCount)

        server.shutdown()
        assertEquals(LookupResult.NetworkError, testToken("made-up-token"))
    }

    @Test
    fun sendsNoTokenToOtherServers() {
        enqueue("[]")

        lookUp(token = "made-up-token", tokenHost = "data.example")

        assertNull(sentToken())
    }

    @Test
    fun doesNotSendTheTokenAfterARedirectToAnotherServer() {
        MockWebServer().use { other ->
            // The same computer, but with another name.
            val url = other.url("/").newBuilder().host("127.0.0.1").build()
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", url))
            other.enqueue(MockResponse().setBody("[]"))

            lookUp(token = "made-up-token", tokenHost = server.hostName)

            assertEquals("made-up-token", sentToken())
            assertNull(other.takeRequest().getHeader("X-App-Token"))
        }
    }

    @Test
    fun reportsARejectedToken() {
        enqueueError(403)

        assertEquals(LookupResult.TokenRejected, lookUp(token = "made-up-token"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun forbiddenWithoutATokenIsAServerError() {
        enqueueError(403)

        assertEquals(LookupResult.ServerError, lookUp(token = null))
    }

    @Test
    fun doesNotSendATokenWithInvalidCharacters() {
        for (token in listOf("", "made up", "made-up\n", "måde-up")) {
            assertEquals(token, LookupResult.TokenRejected, lookUp(token))
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun retriesTwiceIfRateLimited() {
        enqueueError(429)
        enqueueError(429)
        enqueue(page(1..1))

        assertEquals(LookupResult.Success(listOf(Violation("1"))), lookUp())
        assertEquals(4000, waitedMillis)
    }

    @Test
    fun reportsRateLimitWithAndWithoutAToken() {
        for (token in listOf(null, "made-up-token")) {
            repeat(3) { enqueueError(429) }

            assertEquals(LookupResult.RateLimited(usedToken = token != null), lookUp(token))
        }
        assertEquals(6, server.requestCount)
    }

    @Test
    fun reportsServerErrors() {
        for (code in listOf(400, 404, 500, 503)) {
            enqueueError(code)

            assertEquals("$code", LookupResult.ServerError, lookUp())
        }
        assertEquals(4, server.requestCount)
    }

    @Test
    fun anUnknownFormatIsAServerError() {
        for (body in listOf("<html></html>", "{}", """[{"plate": "ABC1234"}]""")) {
            enqueue(body)

            assertEquals(body, LookupResult.ServerError, lookUp())
        }
    }

    @Test
    fun reportsAFailureOnALaterPage() {
        enqueue(page(1..1000))
        enqueueError(500)

        assertEquals(LookupResult.ServerError, lookUp())
    }

    @Test
    fun reportsNetworkErrors() {
        server.enqueue(
            MockResponse()
                .setBody(page(1..100))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
        )

        assertEquals(LookupResult.NetworkError, lookUp())
    }

    @Test
    fun givesUpAfterTheTimeout() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        assertEquals(LookupResult.NetworkError, lookUp(timeout = Duration.ofMillis(200)))
    }
}
