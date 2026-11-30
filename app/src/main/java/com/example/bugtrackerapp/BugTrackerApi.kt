package com.example.bugtrackerapp

import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface BugTrackerApi {

    @GET("issues")
    suspend fun getIssues(): Response<List<IssueEntity>>

    @POST("issues")
    suspend fun createIssue(@Body issue: IssueEntity): Response<IssueEntity>

    @PUT("issues/{id}")
    suspend fun updateIssue(
        @Path("id") id: String,
        @Body issue: IssueEntity
    ): Response<IssueEntity>

    @DELETE("issues/{id}")
    suspend fun deleteIssue(@Path("id") id: String): Response<Unit>
}

object RetrofitInstance {
    // Replace with your real backend URL or mock server URL when testing live sync
    private const val BASE_URL = "https://example.com/api/"

    val api: BugTrackerApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(BugTrackerApi::class.java)
    }
}