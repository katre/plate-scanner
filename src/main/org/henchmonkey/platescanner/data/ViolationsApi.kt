package org.henchmonkey.platescanner.data

import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/** NYC's Open Parking and Camera Violations dataset. Retrofit implements this. */
interface ViolationsApi {
    /**
     * Returns one page of rows.
     *
     * @param where a filter in Socrata's query language. Never put text from the user in
     *     it without checking it first, as [ViolationsRepository] does.
     */
    @GET("resource/nc67-uf89.json")
    suspend fun getViolations(
        @Query("\$where") where: String,
        @Query("\$order") order: String,
        @Query("\$limit") limit: Int,
        @Query("\$offset") offset: Int,
    ): List<ViolationDto>

    companion object {
        val DEFAULT_URL: HttpUrl = "https://data.cityofnewyork.us/".toHttpUrl()

        fun create(client: OkHttpClient, baseUrl: HttpUrl = DEFAULT_URL): ViolationsApi {
            // The city may add fields to the dataset.
            val json = Json { ignoreUnknownKeys = true }
            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(ViolationsApi::class.java)
        }
    }
}
