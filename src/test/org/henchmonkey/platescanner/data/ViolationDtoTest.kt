package org.henchmonkey.platescanner.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ViolationDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun decodesSnakeCaseNamesAndIgnoresUnknownFields() {
        val violation = json.decodeFromString<ViolationDto>(
            """{"summons_number": "1000000001", "plate": "ABC1234", "state": "NY", "precinct": "001"}""",
        )

        assertEquals(ViolationDto("1000000001", "ABC1234", "NY"), violation)
    }

    @Test
    fun treatsMissingFieldsAsNull() {
        val violation = json.decodeFromString<ViolationDto>("""{"summons_number": "1000000002"}""")

        assertEquals(ViolationDto("1000000002", plate = null, state = null), violation)
    }
}
