package org.henchmonkey.platescanner.data

import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.domain.Violation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ViolationsRepositoryTest {
    @get:Rule
    val server = MockWebServer()

    private val query = PlateQuery.of("ABC1234", "NY")!!

    private fun findViolations() = runBlocking {
        ViolationsRepository(ViolationsApi.create(OkHttpClient(), server.url("/")))
            .findViolations(query)
    }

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
}
