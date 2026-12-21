package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import java.util.concurrent.Executors

interface ClientPhotographerApi {
    @GET("api/photographers")
    fun getPhotographers(): Call<PhotographerListResponse>
}

class ClientHomeActivity : AppCompatActivity() {

    companion object {
        private const val BASE_URL = ApiClient.BASE_HOST
    }

    private var allPhotographers: List<ClientPhotographer> = emptyList()
    private var selectedCategory: String = "Semua"
    private var searchQuery: String = ""
    private var currentSortMode: String = "default" // "default", "rating", "price"
    private var clientName: String = "Amanda"
    private var clientUserId: Int = -1
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private lateinit var rvPhotographers: RecyclerView
    private lateinit var etSearch: EditText
    private lateinit var chipGroupCategory: ChipGroup
    private lateinit var tvClientGreeting: TextView
    private var tvClientAvatar: TextView? = null
    private var tvFoundCount: TextView? = null
    private var btnSortRating: MaterialButton? = null
    private var btnSortPrice: MaterialButton? = null
    private var btnClaimPromo: MaterialButton? = null
    private lateinit var bottomNavClient: BottomNavigationView
    private lateinit var photographerAdapter: ClientPhotographerAdapter

    private val apiService: ClientPhotographerApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(ApiClient.okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ClientPhotographerApi::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_client_home)

        rvPhotographers = findViewById(R.id.rvPhotographers)
        etSearch = findViewById(R.id.etSearchPhotographer)
        chipGroupCategory = findViewById(R.id.chipGroupCategory)
        tvClientGreeting = findViewById(R.id.tvClientGreeting)
        tvClientAvatar = findViewById(R.id.tvClientAvatar)
        tvFoundCount = findViewById(R.id.tvFoundCount)
        btnSortRating = findViewById(R.id.btnSortRating)
        btnSortPrice = findViewById(R.id.btnSortPrice)
        btnClaimPromo = findViewById(R.id.btnClaimPromo)
        bottomNavClient = findViewById(R.id.bottomNavClient)

        photographerAdapter = ClientPhotographerAdapter(emptyList()) { photographer ->
            showDetailOrBookingOptions(photographer)
        }
        rvPhotographers.layoutManager = LinearLayoutManager(this)
        rvPhotographers.adapter = photographerAdapter
        rvPhotographers.isNestedScrollingEnabled = false

        updateSessionInfo()
        setupSearchAndChips()
        setupSortingAndPromo()
        setupBottomNav()
        loadPhotographersFromApi()
    }

    override fun onResume() {
        super.onResume()
        updateSessionInfo()
        loadPhotographersFromApi()
        bottomNavClient.selectedItemId = R.id.nav_client_home
        animateBottomNavItem(R.id.nav_client_home)
    }

    private fun updateSessionInfo() {
        val prefs = getSharedPreferences("photogo_prefs", MODE_PRIVATE)
        val intentName = intent.getStringExtra("EXTRA_USER_NAME")
            ?: intent.getStringExtra("USER_NAME")
            ?: intent.getStringExtra("user_name")
            ?: intent.getStringExtra("name")

        val cleanIntentName = intentName?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanIntentName != null) {
            prefs.edit().putString("user_name", cleanIntentName).apply()
            clientName = cleanIntentName
        } else {
            val savedName = prefs.getString("user_name", null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("Fotografer", ignoreCase = true) }
            clientName = savedName ?: "Amanda"
        }

        val intentUserId = intent.getIntExtra("EXTRA_USER_ID", -1)
        clientUserId = when {
            intentUserId > 0 -> {
                prefs.edit().putInt("user_id", intentUserId).apply()
                intentUserId
            }
            prefs.getInt("user_id", -1) > 0 -> prefs.getInt("user_id", -1)
            else -> -1
        }

        tvClientGreeting.text = "Halo, $clientName! 👋"
        tvClientAvatar?.text = clientName.firstOrNull()?.uppercaseChar()?.toString() ?: "A"
    }

    private fun setupSearchAndChips() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                applyFilters()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        chipGroupCategory.setOnCheckedStateChangeListener { group, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            val chipText = checkedId?.let { group.findViewById<Chip>(it)?.text?.toString()?.trim() }
            selectedCategory = when {
                chipText.isNullOrBlank() || chipText.startsWith("Semua", ignoreCase = true) -> "Semua"
                chipText.contains("Wisuda", ignoreCase = true) -> "Wisuda"
                chipText.contains("Pernikahan", ignoreCase = true) ||
                        chipText.contains("Prewedding", ignoreCase = true) -> "Pernikahan"
                chipText.contains("Produk", ignoreCase = true) -> "Produk"
                else -> chipText
            }
            applyFilters()
        }
    }

    private fun setupSortingAndPromo() {
        btnSortRating?.setOnClickListener {
            currentSortMode = if (currentSortMode == "rating") "default" else "rating"
            updateSortButtonUI()
            applyFilters()
        }

        btnSortPrice?.setOnClickListener {
            currentSortMode = if (currentSortMode == "price") "default" else "price"
            updateSortButtonUI()
            applyFilters()
        }

        btnClaimPromo?.setOnClickListener {
            Toast.makeText(this, "Kode promo WISUDAGO berhasil diklaim!", Toast.LENGTH_SHORT).show()
        }
        updateSortButtonUI()
    }

    private fun updateSortButtonUI() {
        when (currentSortMode) {
            "rating" -> {
                btnSortRating?.setTextColor(Color.parseColor("#1D4ED8"))
                btnSortRating?.setStrokeColorResource(android.R.color.transparent)
                btnSortPrice?.setTextColor(Color.parseColor("#64748B"))
                btnSortPrice?.setStrokeColorResource(android.R.color.transparent)
            }
            "price" -> {
                btnSortRating?.setTextColor(Color.parseColor("#64748B"))
                btnSortRating?.setStrokeColorResource(android.R.color.transparent)
                btnSortPrice?.setTextColor(Color.parseColor("#1D4ED8"))
                btnSortPrice?.setStrokeColorResource(android.R.color.transparent)
            }
            else -> {
                btnSortRating?.setTextColor(Color.parseColor("#64748B"))
                btnSortRating?.setStrokeColorResource(android.R.color.transparent)
                btnSortPrice?.setTextColor(Color.parseColor("#64748B"))
                btnSortPrice?.setStrokeColorResource(android.R.color.transparent)
            }
        }
    }

    private fun setupBottomNav() {
        bottomNavClient.selectedItemId = R.id.nav_client_home
        bottomNavClient.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_client_home -> true
                R.id.nav_client_orders -> {
                    startActivity(Intent(this, ClientOrdersActivity::class.java))
                    overridePendingTransition(0, 0)
                    true
                }
                R.id.nav_client_profile -> {
                    startActivity(Intent(this, ClientProfileActivity::class.java))
                    overridePendingTransition(0, 0)
                    true
                }
                else -> false
            }
        }
    }

    private fun animateBottomNavItem(itemId: Int) {
        val itemView = bottomNavClient.findViewById<View>(itemId) ?: return
        itemView.animate()
            .scaleX(1.1f)
            .scaleY(1.1f)
            .setDuration(120)
            .withEndAction {
                itemView.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(100)
                    .start()
            }
            .start()
    }

    private fun loadPhotographersFromApi() {
        apiService.getPhotographers().enqueue(object : Callback<PhotographerListResponse> {
            override fun onResponse(
                call: Call<PhotographerListResponse>,
                response: Response<PhotographerListResponse>
            ) {
                val bodyData = response.body()?.data
                android.util.Log.d("ClientHomeActivity", "Response code: ${response.code()}, items: ${bodyData?.size}")
                if (response.isSuccessful && !bodyData.isNullOrEmpty()) {
                    allPhotographers = bodyData
                } else if (response.isSuccessful && bodyData != null) {
                    allPhotographers = if (bodyData.isNotEmpty()) bodyData else getSamplePhotographers()
                } else {
                    allPhotographers = getSamplePhotographers()
                }
                applyFilters()
            }

            override fun onFailure(call: Call<PhotographerListResponse>, t: Throwable) {
                android.util.Log.e("ClientHomeActivity", "Failed to fetch photographers: ${t.message}", t)
                allPhotographers = getSamplePhotographers()
                applyFilters()
            }
        })
    }

    private fun getSamplePhotographers(): List<ClientPhotographer> {
        return listOf(
            ClientPhotographer(
                idProfile = 1,
                name = "Rian Ardiansyah",
                specialty = "Wisuda & Portrait Specialist",
                category = "Wisuda",
                city = "Jakarta Selatan",
                rating = 4.9,
                reviewCount = 120,
                pricePerHour = 350000L,
                isVerified = true,
                badge = "✔ Mitra Terverifikasi",
                avatar = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=150",
                photos = listOf(
                    "https://images.unsplash.com/photo-1523050854058-8df90110c9f1?w=400",
                    "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=400",
                    "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=400"
                )
            ),
            ClientPhotographer(
                idProfile = 2,
                name = "Sarah Wijaya",
                specialty = "Wedding & Pre-wedding",
                category = "Pernikahan",
                city = "Tangerang & Jakbar",
                rating = 5.0,
                reviewCount = 94,
                pricePerHour = 750000L,
                isVerified = true,
                badge = "🔥 Top Rated",
                avatar = "https://images.unsplash.com/photo-1544005313-94ddf0286df2?w=150",
                photos = listOf(
                    "https://images.unsplash.com/photo-1519741497674-611481863552?w=400",
                    "https://images.unsplash.com/photo-1511285560929-80b456fea0bc?w=400",
                    "https://images.unsplash.com/photo-1465495976277-4387d4b0b4c6?w=400"
                )
            ),
            ClientPhotographer(
                idProfile = 3,
                name = "Dimas Kurnia",
                specialty = "Food & Commercial Product",
                category = "Produk & Brand",
                city = "Jakarta Pusat",
                rating = 4.8,
                reviewCount = 82,
                pricePerHour = 400000L,
                isVerified = false,
                badge = "🍴 Katalog Spesialis",
                avatar = "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?w=150",
                photos = listOf(
                    "https://images.unsplash.com/photo-1504674900247-0877df9cc836?w=400",
                    "https://images.unsplash.com/photo-1555396273-367ea4eb4db5?w=400",
                    "https://images.unsplash.com/photo-1544441893-675973e31985?w=400"
                )
            )
        )
    }

    private fun applyFilters() {
        val excludedIds = setOf(4, 5, 7, 8)
        val excludedKeywords = listOf("Bebebe", "Nsbsd D", "Nsbsd", "Fotografer baru di PhotoGo.")

        var filtered = allPhotographers.filter { item ->
            val name = item.safeName
            val specialty = item.safeSpecialty
            val category = item.safeCategory
            val city = item.safeCity

            val isExcludedId = item.id in excludedIds
            val isExcludedText = excludedKeywords.any { kw ->
                name.contains(kw, ignoreCase = true) ||
                        specialty.contains(kw, ignoreCase = true) ||
                        category.contains(kw, ignoreCase = true)
            }

            if (isExcludedId || isExcludedText) {
                return@filter false
            }

            val matchesCategory = selectedCategory.equals("Semua", ignoreCase = true) ||
                    category.contains(selectedCategory, ignoreCase = true) ||
                    specialty.contains(selectedCategory, ignoreCase = true)

            val matchesSearch = searchQuery.isBlank() ||
                    name.contains(searchQuery, ignoreCase = true) ||
                    city.contains(searchQuery, ignoreCase = true) ||
                    specialty.contains(searchQuery, ignoreCase = true) ||
                    category.contains(searchQuery, ignoreCase = true)

            matchesCategory && matchesSearch
        }

        filtered = when (currentSortMode) {
            "rating" -> filtered.sortedByDescending { it.safeRating }
            "price" -> filtered.sortedBy {
                val price = it.safePricePerHour
                if (price > 0L) price else Long.MAX_VALUE
            }
            else -> filtered
        }

        tvFoundCount?.text = "${filtered.size} Ditemukan"
        photographerAdapter.updateData(filtered)
    }

    private fun showDetailOrBookingOptions(photographer: ClientPhotographer) {
        val safeName = photographer.safeName.ifBlank { "Fotografer" }
        val options = arrayOf("Pesan Fotografer", "Lihat Profil & Portofolio Detail")
        AlertDialog.Builder(this)
            .setTitle(safeName)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openBookingCheckout(photographer)
                    1 -> openPhotographerDetailActivity(photographer)
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun openPhotographerDetailActivity(photographer: ClientPhotographer) {
        val intent = Intent(this, PhotographerDetailActivity::class.java).apply {
            putExtra("id_profile", photographer.id)
            putExtra("name", photographer.safeName)
            putExtra("city", photographer.safeCity)
            putExtra("specialty", photographer.safeSpecialty)
            putExtra("rating", photographer.safeRating)
            putExtra("review_count", photographer.safeReviewCount)
            putExtra("price_per_hour", photographer.safePricePerHour)
            putExtra("avatar", photographer.avatar.orEmpty())
        }
        startActivity(intent)
    }

    private fun openBookingCheckout(photographer: ClientPhotographer) {
        val safeSpecialty = photographer.safeSpecialty.ifBlank { photographer.safeCategory }
        val intent = Intent(this, BookingCheckoutActivity::class.java).apply {
            putExtra("id_profile", photographer.id)
            putExtra("name", photographer.safeName)
            putExtra("city", photographer.safeCity)
            putExtra("specialty", safeSpecialty)
            putExtra("rating", photographer.safeRating)
            putExtra("review_count", photographer.safeReviewCount)
            putExtra("price_per_hour", photographer.safePricePerHour)
            putExtra("avatar", photographer.avatar.orEmpty())
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}