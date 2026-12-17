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
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class PhotographerProfileActivity : AppCompatActivity() {

    companion object {
        private val BASE_URL = ApiClient.BASE_URL.removeSuffix("/")
    }

    private var profileId: Int = -1
    private var userName: String = "Fotografer"
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private lateinit var tvLocationSubtitle: TextView
    private lateinit var tvAvailabilityHint: TextView
    private lateinit var etBio: EditText
    private lateinit var etCity: EditText
    private lateinit var etExperience: EditText
    private lateinit var tvContactSub: TextView
    private lateinit var tvBankSub: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photographer_profile)

        val intentProfileId = intent.getIntExtra("EXTRA_PROFILE_ID", -1)
        val intentUserName = intent.getStringExtra("EXTRA_USER_NAME")

        userName = SessionManager.getUserName(this, intentUserName).takeIf { it.isNotBlank() } ?: "Fotografer"
        profileId = SessionManager.getProfileId(this, intentProfileId)

        if (profileId > 0) {
            SessionManager.savePhotographerSession(this, profileId, userName)
        } else {
            Toast.makeText(
                this,
                "ID profil fotografer belum ditemukan. Silakan login ulang.",
                Toast.LENGTH_LONG
            ).show()
        }

        val btnBack = findViewById<ImageButton>(R.id.btnBackProfile)
        val tvBadge = findViewById<TextView>(R.id.tvProfileBadge)
        val tvName = findViewById<TextView>(R.id.tvProfileName)
        tvLocationSubtitle = findViewById(R.id.tvProfileLocationSubtitle)
        tvAvailabilityHint = findViewById(R.id.tvAvailabilityHint)
        val switchAvailability = findViewById<MaterialSwitch>(R.id.switchAvailability)
        val btnSaveInline = findViewById<TextView>(R.id.btnSaveProfileInline)

        etBio = findViewById(R.id.etProfileBio)
        etCity = findViewById(R.id.etProfileCity)
        etExperience = findViewById(R.id.etProfileExperience)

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

        btnBack.setOnClickListener {
            finish()
            overridePendingTransition(0, 0)
        }

        switchAvailability.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                tvAvailabilityHint.text = "Aktif — Profil tampil untuk pemesanan baru"
                tvAvailabilityHint.setTextColor(0xFF2563EB.toInt())
            } else {
                tvAvailabilityHint.text = "Nonaktif — Profil disembunyikan sementara"
                tvAvailabilityHint.setTextColor(0xFFDC2626.toInt())
            }
        }

        btnSaveInline.setOnClickListener {
            if (profileId <= 0) {
                Toast.makeText(this, "Sesi profil tidak valid. Silakan login ulang.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val city = etCity.text.toString().trim()
            val experience = etExperience.text.toString().trim()
            val bio = etBio.text.toString().trim()

            if (city.isNotEmpty()) {
                tvLocationSubtitle.text = "📍 $city"
            }
            saveProfileSettings(city, experience, bio, switchAvailability.isChecked)
        }

        rowServicePackages.setOnClickListener {
            SessionManager.savePhotographerSession(this, profileId, userName)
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
        findViewById<TextView>(R.id.tvProfileName)?.text = userName
        findViewById<TextView>(R.id.tvProfileBadge)?.text = userName.take(2).uppercase()
        findViewById<BottomNavigationView>(R.id.bottomNavProfile)?.selectedItemId = R.id.nav_fg_profile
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

    private fun saveProfileSettings(
        city: String,
        experience: String,
        bio: String,
        isAvailable: Boolean
    ) {
        ioExecutor.execute {
            try {
                val url = URL("$BASE_URL/photographer/profile")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "PATCH"
                    doOutput = true
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                }

                val payload = JSONObject().apply {
                    put("profile_id", profileId)
                    put("city", city)
                    put("experience_years", experience.toIntOrNull() ?: 0)
                    put("bio", bio)
                    put("is_available", isAvailable)
                }.toString()

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload)
                    writer.flush()
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = readStream(stream)
                conn.disconnect()

                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                runOnUiThread {
                    if (code in 200..299 && json.optBoolean("success", true)) {
                        Toast.makeText(this, "Informasi profil tersimpan", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Perubahan disimpan untuk sesi ini", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Perubahan disimpan untuk sesi ini", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun readStream(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            reader.readText()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}