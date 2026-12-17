package id.ac.polbeng.erikaardini.photogoapp

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query

interface ApiService {

    @Headers("Accept: application/json")
    @POST("register")
    suspend fun register(
        @Body request: RegisterRequest
    ): Response<AuthResponse>

    @Headers("Accept: application/json")
    @POST("login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<AuthResponse>

    @Headers("Accept: application/json")
    @GET("photographers")
    suspend fun getPhotographers(
        @Query("search") search: String? = null,
        @Query("category") category: String? = null
    ): Response<PhotographerListResponse>
}