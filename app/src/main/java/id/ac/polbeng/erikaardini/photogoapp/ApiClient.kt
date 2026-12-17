package id.ac.polbeng.erikaardini.photogoapp

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    const val BASE_URL = "http://10.86.67.237:8000/api/"
    const val BASE_HOST = "http://10.86.67.237:8000/"

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val apiService: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }

    fun normalizeImageUrl(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        var trimmed = rawUrl.trim()

        // Replace old IP / localhost / 127.0.0.1 / 192.168.1.8 with active host IP
        trimmed = trimmed
            .replace("http://10.18.45.237:8000/", BASE_HOST)
            .replace("http://192.168.1.8:8000/", BASE_HOST)
            .replace("http://localhost:8000/", BASE_HOST)
            .replace("http://127.0.0.1:8000/", BASE_HOST)
            .replace("10.18.45.237:8000", "10.86.67.237:8000")
            .replace("192.168.1.8:8000", "10.86.67.237:8000")
            .replace("localhost:8000", "10.86.67.237:8000")
            .replace("127.0.0.1:8000", "10.86.67.237:8000")

        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }

        var path = trimmed.dropWhile { it == '/' }
        if (path.startsWith("storage/", ignoreCase = true)) {
            path = path.substring(8).dropWhile { it == '/' }
        }
        return "${BASE_HOST}storage/$path"
    }
}