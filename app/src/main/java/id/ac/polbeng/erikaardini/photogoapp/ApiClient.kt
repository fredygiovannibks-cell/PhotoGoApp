package id.ac.polbeng.erikaardini.photogoapp

import android.content.Context
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    const val BASE_URL = "http://192.168.1.8:8000/api/"
    const val BASE_HOST = "http://192.168.1.8:8000/"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        // Hangatkan cache token dari SharedPreferences segera setelah inisialisasi
        SessionManager.getAuthToken(ctx)
    }

    private fun isPublicAuthEndpoint(path: String): Boolean {
        val normalized = path.trimEnd('/').lowercase()
        return normalized.endsWith("/login") || normalized.endsWith("/register")
    }

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
            .header("Accept", "application/json")

        if (!isPublicAuthEndpoint(original.url.encodedPath)) {
            val token = appContext?.let { SessionManager.getAuthToken(it) }
                ?: SessionManager.getCachedToken()
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
        }

        chain.proceed(builder.build())
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .addInterceptor(loggingInterceptor)
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val apiService: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }

    fun authenticatedRequestBuilder(context: Context, url: String): Request.Builder {
        init(context)
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")

        val token = SessionManager.getAuthToken(context)
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder
    }

    fun parseError(errorJson: String?): String {
        if (errorJson.isNullOrBlank()) return "Terjadi kesalahan pada server."
        val trimmed = errorJson.trim()
        if (trimmed.startsWith("<!DOCTYPE", ignoreCase = true) || trimmed.startsWith("<html", ignoreCase = true)) {
            return "Respons server tidak valid (HTML)."
        }
        return try {
            val obj = JSONObject(trimmed)
            val msg = obj.optString("message", "").takeIf { !it.equals("null", ignoreCase = true) }.orEmpty()
            val errorsObj = obj.optJSONObject("errors")
            if (errorsObj != null) {
                val details = mutableListOf<String>()
                val keys = errorsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = errorsObj.optJSONArray(key)
                    if (arr != null && arr.length() > 0) {
                        for (i in 0 until arr.length()) {
                            details.add(arr.getString(i))
                        }
                    }
                }
                if (details.isNotEmpty()) {
                    return if (msg.isNotBlank()) "$msg\n• " + details.joinToString("\n• ") else details.joinToString("\n• ")
                }
            }
            if (msg.isNotBlank()) msg else trimmed
        } catch (_: Exception) {
            trimmed
        }
    }

    fun normalizeImageUrl(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        var trimmed = rawUrl.trim()

        trimmed = trimmed
            .replace("http://10.18.45.237:8000/", BASE_HOST)
            .replace("http://10.86.67.237:8000/", BASE_HOST)
            .replace("http://localhost:8000/", BASE_HOST)
            .replace("http://127.0.0.1:8000/", BASE_HOST)
            .replace("10.18.45.237:8000", "192.168.1.8:8000")
            .replace("10.86.67.237:8000", "192.168.1.8:8000")
            .replace("localhost:8000", "192.168.1.8:8000")
            .replace("127.0.0.1:8000", "192.168.1.8:8000")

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