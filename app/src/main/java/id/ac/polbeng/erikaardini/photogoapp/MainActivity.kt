package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var toggleAuthMode: MaterialButtonToggleGroup
    private lateinit var layoutRegisterExtra: LinearLayout
    private lateinit var etName: EditText
    private lateinit var etPhone: EditText
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnSubmitAuth: MaterialButton
    private lateinit var cardRegisterClient: MaterialCardView
    private lateinit var cardRegisterPhotographer: MaterialCardView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvResult: TextView

    private var isRegisterMode = false
    private var selectedRegisterRole: String = "client"

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        ApiClient.init(applicationContext)

        toggleAuthMode = findViewById(R.id.toggleAuthMode)
        layoutRegisterExtra = findViewById(R.id.layoutRegisterExtra)
        etName = findViewById(R.id.etName)
        etPhone = findViewById(R.id.etPhone)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        btnSubmitAuth = findViewById(R.id.btnSubmitAuth)
        cardRegisterClient = findViewById(R.id.cardRegisterClient)
        cardRegisterPhotographer = findViewById(R.id.cardRegisterPhotographer)
        progressBar = findViewById(R.id.progressBar)
        tvResult = findViewById(R.id.tvResult)

        setAuthMode(register = false, resetRole = true)

        toggleAuthMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                val toRegister = checkedId == R.id.btnTabRegister
                setAuthMode(register = toRegister, resetRole = !toRegister)
            }
        }

        cardRegisterClient.setOnClickListener {
            selectedRegisterRole = "client"
            toggleAuthMode.check(R.id.btnTabRegister)
            setAuthMode(register = true, resetRole = false)
            Toast.makeText(this, "Mode Daftar Klien aktif", Toast.LENGTH_SHORT).show()
        }

        cardRegisterPhotographer.setOnClickListener {
            selectedRegisterRole = "photographer"
            toggleAuthMode.check(R.id.btnTabRegister)
            setAuthMode(register = true, resetRole = false)
            Toast.makeText(this, "Mode Daftar Fotografer PRO aktif", Toast.LENGTH_SHORT).show()
        }

        btnSubmitAuth.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Email/No. HP dan kata sandi wajib diisi", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (isRegisterMode) {
                val name = etName.text.toString().trim()
                val phone = etPhone.text.toString().trim()
                if (name.isEmpty() || phone.isEmpty()) {
                    Toast.makeText(this, "Nama lengkap dan nomor HP wajib diisi", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                performRegister(name, phone, email, password, selectedRegisterRole)
            } else {
                performLogin(email, password)
            }
        }
    }

    private fun setAuthMode(register: Boolean, resetRole: Boolean = true) {
        isRegisterMode = register
        if (resetRole) {
            selectedRegisterRole = "client"
        }
        layoutRegisterExtra.visibility = if (register) View.VISIBLE else View.GONE
        btnSubmitAuth.text = if (register) "Daftar Sekarang  →" else "Masuk Sekarang  →"

        etName.text?.clear()
        etPhone.text?.clear()
        etEmail.text?.clear()
        etPassword.text?.clear()
        tvResult.text = "Status respons akan muncul di sini"
    }

    private fun performLogin(email: String, password: String) {
        setLoading(true)
        lifecycleScope.launch {
            try {
                val response = ApiClient.apiService.login(
                    LoginRequest(email = email, password = password)
                )
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    val token = body.data?.token?.takeIf { it.isNotBlank() }
                        ?: body.token?.takeIf { it.isNotBlank() }
                    if (!token.isNullOrBlank()) {
                        SessionManager.saveAuthToken(this@MainActivity, token)
                    }
                    navigateToRoleDashboard(body)
                } else {
                    val errorText = ApiClient.parseError(response.errorBody()?.string())
                    tvResult.text = "LOGIN GAGAL (HTTP ${response.code()})\n$errorText"
                }
            } catch (e: Exception) {
                tvResult.text = "Error koneksi LOGIN:\n${e.localizedMessage ?: e.message}"
            } finally {
                setLoading(false)
            }
        }
    }

    private fun performRegister(
        name: String,
        phone: String,
        email: String,
        password: String,
        role: String
    ) {
        setLoading(true)
        lifecycleScope.launch {
            try {
                val response = ApiClient.apiService.register(
                    RegisterRequest(
                        name = name,
                        email = email,
                        password = password,
                        phone = phone,
                        role = role
                    )
                )
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    val token = body.data?.token?.takeIf { it.isNotBlank() }
                        ?: body.token?.takeIf { it.isNotBlank() }
                    if (!token.isNullOrBlank()) {
                        SessionManager.saveAuthToken(this@MainActivity, token)
                    }
                    val resolvedRole = extractRole(body) ?: role
                    tvResult.text = buildString {
                        append("REGISTER BERHASIL (HTTP ${response.code()})\n")
                        append("Pesan: ${body.message ?: "Registrasi berhasil"}\n")
                        append("Role: $resolvedRole")
                    }
                    showRegisterSuccessDialog(body.message ?: "Akun Anda berhasil terdaftar.")
                } else {
                    val errorText = ApiClient.parseError(response.errorBody()?.string())
                    tvResult.text = "REGISTER GAGAL (HTTP ${response.code()})\n$errorText"
                }
            } catch (e: Exception) {
                tvResult.text = "Error koneksi REGISTER:\n${e.localizedMessage ?: e.message}"
            } finally {
                setLoading(false)
            }
        }
    }

    private fun showRegisterSuccessDialog(message: String) {
        AlertDialog.Builder(this)
            .setTitle("Registrasi Berhasil")
            .setMessage("$message\n\nSilakan masuk menggunakan email dan kata sandi Anda.")
            .setCancelable(false)
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
                toggleAuthMode.check(R.id.btnTabLogin)
                setAuthMode(register = false, resetRole = true)
                etEmail.requestFocus()
            }
            .show()
    }

    private fun navigateToRoleDashboard(body: AuthResponse) {
        val authData = body.data
        val userObj = authData?.user
        val profileObj = authData?.photographerProfile

        val roleNormalized = (extractRole(body) ?: selectedRegisterRole).trim().lowercase()

        val userId = extractIntProperty(
            sources = listOf(body, authData, userObj),
            names = listOf("id", "userId", "user_id", "idUser", "id_user"),
            defaultValue = 0
        )

        val resolvedName = extractStringProperty(
            sources = listOf(body, authData, userObj),
            names = listOf("name", "userName", "user_name"),
            defaultValue = etName.text.toString().trim().ifEmpty { "Fotografer" }
        )

        val resolvedProfileId = extractIntProperty(
            sources = listOf(profileObj, authData, body),
            names = listOf("id", "profileId", "profile_id", "idProfile", "id_profile"),
            defaultValue = if (userId > 0) userId else -1
        )

        val resolvedEmail = extractStringProperty(
            sources = listOf(userObj, authData, body),
            names = listOf("email"),
            defaultValue = etEmail.text.toString().trim()
        )

        val resolvedPhone = extractStringProperty(
            sources = listOf(userObj, authData, body),
            names = listOf("phone"),
            defaultValue = etPhone.text.toString().trim()
        )

        val tokenStr = authData?.token?.takeIf { it.isNotBlank() }
            ?: body.token?.takeIf { it.isNotBlank() }

        val isPhotographer = roleNormalized == "photographer" || roleNormalized == "fotografer"

        if (isPhotographer) {
            SessionManager.savePhotographerSession(
                context = this,
                profileId = resolvedProfileId,
                userName = resolvedName,
                userId = userId,
                role = "photographer",
                token = tokenStr
            )
        } else {
            SessionManager.saveUserSession(
                context = this,
                userName = resolvedName,
                userId = userId,
                role = "client",
                token = tokenStr
            )
        }

        val targetIntent = if (isPhotographer) {
            Intent(this, PhotographerDashboardActivity::class.java)
        } else {
            Intent(this, ClientHomeActivity::class.java)
        }.apply {
            putExtra("EXTRA_USER_ID", userId)
            putExtra("EXTRA_PROFILE_ID", resolvedProfileId)
            putExtra("EXTRA_USER_NAME", resolvedName)
            putExtra("EXTRA_USER_EMAIL", resolvedEmail)
            putExtra("EXTRA_USER_ROLE", roleNormalized)
            putExtra("EXTRA_USER_PHONE", resolvedPhone)
        }

        startActivity(targetIntent)
        finish()
    }

    private fun extractRole(body: AuthResponse): String? {
        val fromUser = body.data?.user?.role?.trim()?.takeIf { it.isNotEmpty() }
        if (fromUser != null) return fromUser

        val fromBody = extractStringProperty(
            sources = listOf(body, body.data, body.data?.user),
            names = listOf("role"),
            defaultValue = ""
        ).trim()
        return fromBody.takeIf { it.isNotEmpty() }
    }

    private fun extractStringProperty(sources: List<Any?>, names: List<String>, defaultValue: String): String {
        for (source in sources) {
            if (source == null) continue
            for (name in names) {
                try {
                    val field = source.javaClass.getDeclaredField(name)
                    field.isAccessible = true
                    val value = field.get(source) as? String
                    if (!value.isNullOrBlank()) return value.trim()
                } catch (_: Exception) {
                }
            }
        }
        return defaultValue
    }

    private fun extractIntProperty(sources: List<Any?>, names: List<String>, defaultValue: Int): Int {
        for (source in sources) {
            if (source == null) continue
            for (name in names) {
                try {
                    val field = source.javaClass.getDeclaredField(name)
                    field.isAccessible = true
                    when (val value = field.get(source)) {
                        is Int -> return value
                        is Number -> return value.toInt()
                        is String -> value.toIntOrNull()?.let { return it }
                    }
                } catch (_: Exception) {
                }
            }
        }
        return defaultValue
    }

    private fun setLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        btnSubmitAuth.isEnabled = !loading
    }
}