package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class PhotographerProfileActivity : AppCompatActivity() {

    private var profileId: Int = -1
    private var userName: String = "Fotografer"
    private var activeFetchCall: Call? = null
    private var activeReviewsCall: Call? = null
    private var isBindingProfile: Boolean = false
    private var isSavingProfile: Boolean = false

    private var lastSavedBio: String = ""
    private var lastSavedCity: String = ""
    private var lastSavedExperienceYears: Int = 0
    private var lastSavedAvailable: Boolean = true

    private lateinit var tvBadge: TextView
    private lateinit var tvName: TextView
    private lateinit var tvLocationSubtitle: TextView
    private lateinit var tvAvailabilityHint: TextView
    private lateinit var switchAvailability: MaterialSwitch
    private lateinit var btnSaveInline: TextView
    private lateinit var etBio: EditText
    private lateinit var etCity: EditText
    private lateinit var etExperience: EditText
    private lateinit var tvRatingSummary: TextView
    private lateinit var tvReviewsList: TextView
    private lateinit var tvContactSub: TextView
    private lateinit var tvBankSub: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photographer_profile)

        ApiClient.init(applicationContext)

        val intentProfileId = intent.getIntExtra("EXTRA_PROFILE_ID", -1)
        val intentUserName = intent.getStringExtra("EXTRA_USER_NAME")

        userName = SessionManager.getUserName(this, intentUserName).takeIf { it.isNotBlank() } ?: "Fotografer"
        profileId = SessionManager.getProfileId(this, intentProfileId)

        if (profileId > 0) {
            SessionManager.savePhotographerSession(this, profileId, userName)
        }

        val btnBack = findViewById<ImageButton>(R.id.btnBackProfile)
        tvBadge = findViewById(R.id.tvProfileBadge)
        tvName = findViewById(R.id.tvProfileName)
        tvLocationSubtitle = findViewById(R.id.tvProfileLocationSubtitle)
        tvAvailabilityHint = findViewById(R.id.tvAvailabilityHint)
        switchAvailability = findViewById(R.id.switchAvailability)
        btnSaveInline = findViewById(R.id.btnSaveProfileInline)

        etBio = findViewById(R.id.etProfileBio)
        etCity = findViewById(R.id.etProfileCity)
        etExperience = findViewById(R.id.etProfileExperience)
        tvRatingSummary = findViewById(R.id.tvRatingSummary)
        tvReviewsList = findViewById(R.id.tvReviewsList)

        val rowServicePackages = findViewById<LinearLayout>(R.id.rowServicePackages)
        val rowContactInfo = findViewById<LinearLayout>(R.id.rowContactInfo)
        val rowChangePassword = findViewById<LinearLayout>(R.id.rowChangePassword)
        val rowBankAccount = findViewById<LinearLayout>(R.id.rowBankAccount)
        tvContactSub = findViewById(R.id.tvContactSub)
        tvBankSub = findViewById(R.id.tvBankSub)

        val btnLogout = findViewById<MaterialButton>(R.id.btnLogoutPhotographer)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavProfile)

        tvName.text = userName
        tvBadge.text = userName.take(2).uppercase()
        updateAvailabilityHint(switchAvailability.isChecked)

        btnBack.setOnClickListener {
            finish()
            overridePendingTransition(0, 0)
        }

        switchAvailability.setOnCheckedChangeListener { _, isChecked ->
            updateAvailabilityHint(isChecked)
            if (!isBindingProfile && !isSavingProfile) {
                val city = etCity.text.toString().trim().ifEmpty { lastSavedCity }
                val bio = etBio.text.toString().trim().ifEmpty { lastSavedBio }
                val expYears = etExperience.text.toString().trim().toIntOrNull() ?: lastSavedExperienceYears
                saveProfileSettings(
                    bio = bio,
                    city = city,
                    experienceYears = expYears,
                    isAvailable = isChecked,
                    fromAvailabilitySwitch = true
                )
            }
        }

        btnSaveInline.setOnClickListener {
            if (isSavingProfile) return@setOnClickListener
            val token = SessionManager.getAuthToken(this)
            if (token.isNullOrBlank()) {
                Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            val bio = etBio.text.toString().trim()
            val city = etCity.text.toString().trim()
            val expRaw = etExperience.text.toString().trim()
            val experienceYears = if (expRaw.isEmpty()) {
                0
            } else {
                val parsed = expRaw.toIntOrNull()
                if (parsed == null || parsed < 0) {
                    etExperience.error = "Masukkan jumlah tahun pengalaman yang valid"
                    return@setOnClickListener
                }
                parsed
            }

            saveProfileSettings(
                bio = bio,
                city = city,
                experienceYears = experienceYears,
                isAvailable = switchAvailability.isChecked,
                fromAvailabilitySwitch = false
            )
        }

        rowServicePackages.setOnClickListener {
            if (profileId > 0) {
                SessionManager.savePhotographerSession(this, profileId, userName)
            }
            val intentPackages = Intent(this, PhotographerPackagesActivity::class.java).apply {
                putExtra("EXTRA_PROFILE_ID", profileId)
                putExtra("EXTRA_USER_NAME", userName)
            }
            startActivityNoAnim(intentPackages)
        }

        rowContactInfo.setOnClickListener {
            val input = EditText(this).apply {
                hint = "Email atau No. WhatsApp"
                setPadding(48, 24, 48, 24)
            }
            AlertDialog.Builder(this)
                .setTitle("Email & Nomor WhatsApp")
                .setView(input)
                .setPositiveButton("Simpan") { _, _ ->
                    val value = input.text.toString().trim()
                    if (value.isNotEmpty()) {
                        tvContactSub.text = value
                        Toast.makeText(this, "Kontak diperbarui", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        rowChangePassword.setOnClickListener {
            val input = EditText(this).apply {
                hint = "Masukkan kata sandi baru"
                setPadding(48, 24, 48, 24)
            }
            AlertDialog.Builder(this)
                .setTitle("Ubah Kata Sandi")
                .setView(input)
                .setPositiveButton("Perbarui") { _, _ ->
                    if (input.text.toString().trim().length >= 6) {
                        Toast.makeText(this, "Kata sandi diperbarui", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Minimal 6 karakter", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        rowBankAccount.setOnClickListener {
            val input = EditText(this).apply {
                hint = "Contoh: BCA 4821"
                setPadding(48, 24, 48, 24)
            }
            AlertDialog.Builder(this)
                .setTitle("Rekening & Pencairan Dana")
                .setView(input)
                .setPositiveButton("Simpan") { _, _ ->
                    val bank = input.text.toString().trim()
                    if (bank.isNotEmpty()) {
                        tvBankSub.text = "$bank • Terverifikasi"
                        Toast.makeText(this, "Rekening tersimpan", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        btnLogout.setOnClickListener {
            SessionManager.clearSession(this)
            val intentMain = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intentMain)
            overridePendingTransition(0, 0)
            finishAffinity()
            overridePendingTransition(0, 0)
        }

        bottomNav.selectedItemId = R.id.nav_fg_profile
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_fg_dashboard -> {
                    navigateToTab(PhotographerDashboardActivity::class.java)
                    true
                }
                R.id.nav_fg_orders -> {
                    navigateToTab(PhotographerOrdersActivity::class.java)
                    true
                }
                R.id.nav_fg_portfolio -> {
                    navigateToTab(PhotographerPortfolioActivity::class.java)
                    true
                }
                R.id.nav_fg_profile -> true
                else -> false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        overridePendingTransition(0, 0)
        userName = SessionManager.getUserName(this, userName).takeIf { it.isNotBlank() } ?: "Fotografer"
        profileId = SessionManager.getProfileId(this, profileId)
        tvName.text = userName
        tvBadge.text = userName.take(2).uppercase()
        findViewById<BottomNavigationView>(R.id.bottomNavProfile)?.selectedItemId = R.id.nav_fg_profile
        fetchProfileData()
        fetchPhotographerReviews()
    }

    private fun updateAvailabilityHint(isChecked: Boolean) {
        if (isChecked) {
            tvAvailabilityHint.text = "Aktif — Profil tampil untuk pemesanan baru"
            tvAvailabilityHint.setTextColor(0xFF2563EB.toInt())
        } else {
            tvAvailabilityHint.text = "Nonaktif — Profil disembunyikan sementara"
            tvAvailabilityHint.setTextColor(0xFFDC2626.toInt())
        }
    }

    private fun setAvailabilityCheckedSilently(isChecked: Boolean) {
        isBindingProfile = true
        switchAvailability.isChecked = isChecked
        updateAvailabilityHint(isChecked)
        isBindingProfile = false
    }

    private fun navigateToTab(targetActivity: Class<*>) {
        val intentTab = Intent(this, targetActivity).apply {
            putExtra("EXTRA_PROFILE_ID", profileId)
            putExtra("EXTRA_USER_NAME", userName)
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        startActivityNoAnim(intentTab)
    }

    private fun startActivityNoAnim(intent: Intent, finishCurrent: Boolean = false) {
        startActivity(intent)
        overridePendingTransition(0, 0)
        if (finishCurrent) {
            finish()
            overridePendingTransition(0, 0)
        }
    }

    private fun fetchProfileData() {
        activeFetchCall?.cancel()
        activeFetchCall = null

        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
            return
        }

        val url = "${ApiClient.BASE_URL}photographer/profile"
        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .get()
            .build()

        val call = ApiClient.okHttpClient.newCall(request)
        activeFetchCall = call

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) return
                android.util.Log.e("PhotographerProfile", "Gagal memuat profil: ${e.message}", e)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(
                        this@PhotographerProfileActivity,
                        "Gagal memuat profil: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }
                android.util.Log.d("PhotographerProfile", "GET profile status: $code, body: $bodyStr")

                if (call.isCanceled()) return

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (isSuccessful && bodyStr.isNotBlank()) {
                        try {
                            applyProfileResponse(JSONObject(bodyStr))
                            fetchPhotographerReviews()
                        } catch (e: Exception) {
                            android.util.Log.e("PhotographerProfile", "Error parsing profil: ${e.message}", e)
                            Toast.makeText(
                                this@PhotographerProfileActivity,
                                "Gagal memproses data profil.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else if (code == 401) {
                        Toast.makeText(
                            this@PhotographerProfileActivity,
                            "Sesi login berakhir (401 Unauthenticated). Silakan login kembali.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val errorMsg = ApiClient.parseError(bodyStr)
                        Toast.makeText(
                            this@PhotographerProfileActivity,
                            "Gagal memuat profil (HTTP $code): $errorMsg",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        })
    }

    private fun fetchPhotographerReviews() {
        val targetId = if (profileId > 0) profileId else SessionManager.getProfileId(this, -1)
        if (targetId <= 0) {
            tvReviewsList.text = "ID profil fotografer belum tersedia."
            return
        }

        activeReviewsCall?.cancel()
        activeReviewsCall = null

        val baseUrl = ApiClient.BASE_URL.removeSuffix("/")
        val url = "$baseUrl/photographers/$targetId/reviews"
        val request = Request.Builder()
            .url(url)
            .get()
            .build()

        val call = ApiClient.okHttpClient.newCall(request)
        activeReviewsCall = call

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) return
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    tvReviewsList.text = "Gagal memuat ulasan: ${e.localizedMessage ?: e.message}"
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val isOk = response.isSuccessful
                val code = response.code
                val raw = response.use { it.body?.string().orEmpty() }

                if (call.isCanceled()) return

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (!isOk) {
                        tvReviewsList.text = "Gagal memuat ulasan (HTTP $code)"
                        return@runOnUiThread
                    }

                    try {
                        val root = JSONObject(raw)
                        val dataObj = root.optJSONObject("data")
                        val itemsArr = when {
                            dataObj?.optJSONArray("data") != null -> dataObj.optJSONArray("data")
                            root.optJSONArray("data") != null -> root.optJSONArray("data")
                            else -> JSONArray()
                        } ?: JSONArray()

                        val totalCount = dataObj?.optInt("total", itemsArr.length()) ?: itemsArr.length()
                        if (!tvRatingSummary.text.toString().contains("★")) {
                            tvRatingSummary.text = "Total Ulasan: $totalCount"
                        }

                        if (itemsArr.length() == 0) {
                            tvReviewsList.text = "Belum ada ulasan dari klien."
                            return@runOnUiThread
                        }

                        val sb = StringBuilder()
                        for (i in 0 until itemsArr.length()) {
                            val item = itemsArr.optJSONObject(i) ?: continue
                            val ratingVal = item.optInt("rating", 0)
                            val commentVal = optCleanString(item, "comment", "review")
                            val clientObj = item.optJSONObject("client")
                            val reviewerName = optCleanString(clientObj, "name").ifBlank { "Klien" }

                            sb.append("★ $ratingVal/5 — $reviewerName\n")
                            if (commentVal.isNotBlank()) {
                                sb.append("\"$commentVal\"\n")
                            }
                            if (i < itemsArr.length() - 1) {
                                sb.append("\n")
                            }
                        }

                        tvReviewsList.text = sb.toString().trim()
                    } catch (_: Exception) {
                        tvReviewsList.text = "Gagal memproses daftar ulasan."
                    }
                }
            }
        })
    }

    private fun saveProfileSettings(
        bio: String,
        city: String,
        experienceYears: Int,
        isAvailable: Boolean,
        fromAvailabilitySwitch: Boolean
    ) {
        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            if (fromAvailabilitySwitch) {
                setAvailabilityCheckedSilently(lastSavedAvailable)
            }
            Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
            return
        }

        isSavingProfile = true
        btnSaveInline.isEnabled = false
        btnSaveInline.text = "Menyimpan..."

        val url = "${ApiClient.BASE_URL}photographer/profile"

        val payload = JSONObject().apply {
            put("bio", bio)
            put("city", city)
            put("experience_years", experienceYears)
            put("is_available", isAvailable)
        }.toString()

        val requestBody = payload.toRequestBody("application/json".toMediaTypeOrNull())
        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .put(requestBody)
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    isSavingProfile = false
                    btnSaveInline.isEnabled = true
                    btnSaveInline.text = "Simpan"
                    if (fromAvailabilitySwitch) {
                        setAvailabilityCheckedSilently(lastSavedAvailable)
                    }
                    Toast.makeText(
                        this@PhotographerProfileActivity,
                        "Gagal menyimpan profil: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }
                android.util.Log.d("PhotographerProfile", "PUT profile status: $code, body: $bodyStr")

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    isSavingProfile = false
                    btnSaveInline.isEnabled = true
                    btnSaveInline.text = "Simpan"

                    if (isSuccessful) {
                        lastSavedBio = bio
                        lastSavedCity = city
                        lastSavedExperienceYears = experienceYears
                        lastSavedAvailable = isAvailable

                        var appliedFromServer = false
                        if (bodyStr.isNotBlank()) {
                            try {
                                val root = JSONObject(bodyStr)
                                val dataObj = root.optJSONObject("data") ?: root
                                val profileObj = dataObj.optJSONObject("photographer_profile")
                                    ?: dataObj.optJSONObject("profile")
                                    ?: dataObj
                                val hasProfileFields = profileObj.has("bio") ||
                                        profileObj.has("city") ||
                                        profileObj.has("experience_years") ||
                                        profileObj.has("experience") ||
                                        profileObj.has("is_available")
                                if (hasProfileFields) {
                                    applyProfileResponse(root)
                                    appliedFromServer = true
                                }
                            } catch (_: Exception) {
                            }
                        }

                        if (!appliedFromServer) {
                            etBio.setText(bio)
                            etCity.setText(city)
                            tvLocationSubtitle.text = if (city.isNotBlank()) "📍 $city" else "📍 Belum diatur"
                            etExperience.setText(experienceYears.toString())
                            setAvailabilityCheckedSilently(isAvailable)
                            fetchProfileData()
                        }

                        val successMsg = if (fromAvailabilitySwitch) {
                            if (isAvailable) "Status ketersediaan diaktifkan" else "Status ketersediaan dinonaktifkan"
                        } else {
                            "Informasi profil berhasil disimpan"
                        }
                        Toast.makeText(this@PhotographerProfileActivity, successMsg, Toast.LENGTH_SHORT).show()
                    } else {
                        if (fromAvailabilitySwitch) {
                            setAvailabilityCheckedSilently(lastSavedAvailable)
                        }
                        val msg = if (code == 401) {
                            "Sesi login berakhir (401 Unauthenticated). Silakan login kembali."
                        } else {
                            "Gagal menyimpan (HTTP $code): ${ApiClient.parseError(bodyStr)}"
                        }
                        Toast.makeText(this@PhotographerProfileActivity, msg, Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
    }

    private fun applyProfileResponse(root: JSONObject) {
        val data = root.optJSONObject("data") ?: root
        val profileObj = data.optJSONObject("photographer_profile")
            ?: data.optJSONObject("profile")
            ?: data
        val userObj = data.optJSONObject("user")
            ?: profileObj.optJSONObject("user")
            ?: data

        val fetchedProfileId = profileObj.optInt("id", data.optInt("profile_id", profileId))
        if (fetchedProfileId > 0) {
            profileId = fetchedProfileId
        }

        val name = optCleanString(userObj, "name").ifBlank { optCleanString(data, "name") }
        val city = optCleanString(profileObj, "city").ifBlank { optCleanString(data, "city") }
        val bio = optCleanString(profileObj, "bio").ifBlank { optCleanString(data, "bio") }
        val expStr = optCleanString(profileObj, "experience_years", "experience")
            .ifBlank { optCleanString(data, "experience_years", "experience") }
        val phone = optCleanString(userObj, "phone", "email")
            .ifBlank { optCleanString(data, "phone", "email") }
        val isAvailable = optCleanBoolean(profileObj, "is_available", optCleanBoolean(data, "is_available", lastSavedAvailable))

        val avgRatingStr = optCleanString(profileObj, "avg_rating").ifBlank { optCleanString(data, "avg_rating") }
        val reviewCountStr = optCleanString(profileObj, "review_count").ifBlank { optCleanString(data, "review_count") }
        if (avgRatingStr.isNotBlank() || reviewCountStr.isNotBlank()) {
            val rText = if (avgRatingStr.isNotBlank()) avgRatingStr else "-"
            val cText = if (reviewCountStr.isNotBlank()) reviewCountStr else "0"
            tvRatingSummary.text = "Rating: ★ $rText ($cText ulasan)"
        }

        if (name.isNotBlank()) {
            userName = name
            tvName.text = name
            tvBadge.text = name.take(2).uppercase()
            if (profileId > 0) {
                SessionManager.savePhotographerSession(this, profileId, userName)
            }
        }

        lastSavedBio = bio
        lastSavedCity = city
        lastSavedExperienceYears = expStr.toIntOrNull() ?: 0
        lastSavedAvailable = isAvailable

        etBio.setText(bio)
        etCity.setText(city)
        tvLocationSubtitle.text = if (city.isNotBlank()) "📍 $city" else "📍 Belum diatur"
        etExperience.setText(expStr)

        if (phone.isNotBlank()) {
            tvContactSub.text = phone
        }
        setAvailabilityCheckedSilently(isAvailable)
    }

    private fun optCleanString(obj: JSONObject?, vararg keys: String): String {
        if (obj == null) return ""
        for (key in keys) {
            if (obj.has(key) && !obj.isNull(key)) {
                val str = obj.opt(key)?.toString()?.trim().orEmpty()
                if (str.isNotEmpty() && !str.equals("null", ignoreCase = true)) {
                    return str
                }
            }
        }
        return ""
    }

    private fun optCleanBoolean(obj: JSONObject?, key: String, default: Boolean): Boolean {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return default
        return when (val v = obj.opt(key)) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            is String -> v.equals("true", ignoreCase = true) || v == "1"
            else -> default
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        activeFetchCall?.cancel()
        activeReviewsCall?.cancel()
    }
}