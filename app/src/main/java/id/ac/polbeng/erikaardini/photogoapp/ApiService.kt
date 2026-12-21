package id.ac.polbeng.erikaardini.photogoapp

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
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

    @Headers("Accept: application/json")
    @POST("bookings")
    suspend fun createBooking(
        @Body request: CreateBookingRequest
    ): Response<BookingResponse>

    @Headers("Accept: application/json")
    @GET("bookings")
    suspend fun getBookings(
        @Query("status") status: String? = null,
        @Query("per_page") perPage: Int? = null
    ): Response<BookingListResponse>

    @Headers("Accept: application/json")
    @GET("bookings/{id}")
    suspend fun getBookingDetail(
        @Path("id") id: Int
    ): Response<BookingResponse>

    @Headers("Accept: application/json")
    @POST("bookings/{id}/cancel")
    suspend fun cancelBooking(
        @Path("id") id: Int
    ): Response<BookingResponse>

    @Headers("Accept: application/json")
    @POST("bookings/{booking}/complete")
    suspend fun completeBooking(
        @Path("booking") bookingId: Int
    ): Response<BookingResponse>
}
