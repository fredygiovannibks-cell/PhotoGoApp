package id.ac.polbeng.erikaardini.photogoapp

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.button.MaterialButton
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class AddPortfolioActivity : AppCompatActivity() {

    companion object {
        private val BASE_API_URL = ApiClient.BASE_URL.removeSuffix("/")
        private val PORTFOLIOS_URL = "$BASE_API_URL/photographer/portfolios"
        private val PHOTOGRAPHERS_URL = "$BASE_API_URL/photographers"
    }

    private var profileId: Int = -1
    private var userName: String = "Fotografer"
    private var selectedImageUri: Uri? = null
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private lateinit var ivPreview: ImageView
    private lateinit var layoutPlaceholder: View
    private lateinit var tvSelectedFileName: TextView
    private lateinit var etTitle: EditText
    private lateinit var spCategory: Spinner
    private lateinit var etDescription: EditText
    private lateinit var btnSave: MaterialButton

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
            ivPreview.visibility = View.VISIBLE
            ivPreview.setImageURI(uri)
            layoutPlaceholder.alpha = 0.15f
            tvSelectedFileName.text = "Foto berhasil dipilih dari galeri"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_portfolio)

        val intentProfileId = intent.getIntExtra("EXTRA_PROFILE_ID", -1)
        val intentUserName = intent.getStringExtra("EXTRA_USER_NAME")
        userName = SessionManager.getUserName(this, intentUserName)
            .takeIf { it.isNotBlank() } ?: "Fotografer"
        profileId = SessionManager.getProfileId(this, intentProfileId)
        if (profileId > 0) {
            SessionManager.savePhotographerSession(this, profileId, userName)
        }

        ivPreview = findViewById(R.id.ivPreviewPortfolio)
        layoutPlaceholder = findViewById(R.id.layoutUploadPlaceholder)
        tvSelectedFileName = findViewById(R.id.tvSelectedFileName)
        etTitle = findViewById(R.id.etPortfolioTitle)
        spCategory = findViewById(R.id.spPortfolioCategory)
        etDescription = findViewById(R.id.etPortfolioDescription)
        btnSave = findViewById(R.id.btnSavePortfolio)

        val categories = listOf(
            "Pilih kategori foto",
            "Wedding & Prewedding",
            "Wisuda & Graduation",
            "Portrait & Studio",
            "Event & Dokumentasi",
            "Outdoor & Alam",
            "Produk & Komersial"
        )
        spCategory.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            categories
        )

        findViewById<View>(R.id.boxUploadPhoto).setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        findViewById<ImageButton>(R.id.btnBackAddPortfolio).setOnClickListener {
            finish()
        }

        findViewById<MaterialButton>(R.id.btnCancelPortfolio).setOnClickListener {
            finish()
        }

        val onSubmit = { validateAndSubmit() }
        btnSave.setOnClickListener { onSubmit() }
        findViewById<ImageButton>(R.id.btnCheckSavePortfolio).setOnClickListener { onSubmit() }
    }

    private fun validateAndSubmit() {
        val validProfileId = SessionManager.getProfileId(this, profileId)
        if (validProfileId <= 0) {
            Toast.makeText(this, "Sesi profil fotografer tidak ditemukan", Toast.LENGTH_LONG).show()
            return
        }
        profileId = validProfileId

        val title = etTitle.text.toString().trim()
        val category = spCategory.selectedItem?.toString().orEmpty()
        val description = etDescription.text.toString().trim()
        val uri = selectedImageUri

        when {
            title.isEmpty() -> {
                etTitle.error = "Judul karya wajib diisi"
                return
            }
            category == "Pilih kategori foto" || category.isBlank() -> {
                Toast.makeText(this, "Silakan pilih kategori foto", Toast.LENGTH_SHORT).show()
                return
            }
            uri == null -> {
                Toast.makeText(this, "Silakan pilih foto karya terlebih dahulu", Toast.LENGTH_SHORT).show()
                return
            }
        }

        btnSave.isEnabled = false
        btnSave.text = "Menyimpan..."
        uploadPortfolioRequest(profileId, title, category, description, uri, isRetry = false)
    }

    private fun fetchRealPhotographerProfileId(): Int? {
        return try {
            val url = URL(PHOTOGRAPHERS_URL)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            conn.disconnect()

            if (code !in 200..299 || body.isBlank()) return null
            val root = JSONObject(body)
            val arr = root.optJSONArray("data") ?: return null

            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val idProf = item.optInt("id_profile", -1)
                val name = item.optString("name", "").trim()
                if (idProf > 0 && name.equals(userName.trim(), ignoreCase = true)) {
                    return idProf
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseValidationError(body: String, code: Int): String {
        if (body.isBlank()) return "Gagal menyimpan portofolio ($code)"
        return try {
            val json = JSONObject(body)
            val errors = json.optJSONObject("errors")
            if (errors != null) {
                val messages = mutableListOf<String>()
                val keys = errors.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val arr = errors.optJSONArray(k)
                    if (arr != null && arr.length() > 0) {
                        messages.add(arr.optString(0))
                    }
                }
                if (messages.isNotEmpty()) {
                    return messages.joinToString(" | ")
                }
            }
            json.optString("message", "").ifBlank { "Gagal menyimpan portofolio ($code)" }
        } catch (_: Exception) {
            "Gagal menyimpan portofolio ($code)"
        }
    }

    private fun uploadPortfolioRequest(
        targetProfileId: Int,
        title: String,
        category: String,
        description: String,
        imageUri: Uri,
        isRetry: Boolean
    ) {
        ioExecutor.execute {
            try {
                val boundary = "----PhotoGoPortfolio${System.currentTimeMillis()}"
                val lineEnd = "\r\n"
                val twoHyphens = "--"

                val originalBytes = contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("File gambar tidak dapat dibaca")

                val decodedBitmap = BitmapFactory.decodeByteArray(
                    originalBytes,
                    0,
                    originalBytes.size
                )
                val uploadBytes: ByteArray
                val mimeType: String
                val fileName: String

                if (decodedBitmap != null) {
                    val outStream = ByteArrayOutputStream()
                    decodedBitmap.compress(Bitmap.CompressFormat.JPEG, 85, outStream)
                    decodedBitmap.recycle()
                    uploadBytes = outStream.toByteArray()
                    mimeType = "image/jpeg"
                    fileName = "portfolio_${System.currentTimeMillis()}.jpg"
                } else {
                    uploadBytes = originalBytes
                    mimeType = contentResolver.getType(imageUri) ?: "image/jpeg"
                    fileName = "portfolio_${System.currentTimeMillis()}.jpg"
                }

                if (uploadBytes.size > 5 * 1024 * 1024) {
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        btnSave.isEnabled = true
                        btnSave.text = "Simpan Portofolio"
                        Toast.makeText(this, "Ukuran foto maksimal 5 MB", Toast.LENGTH_LONG).show()
                    }
                    return@execute
                }

                val url = URL(PORTFOLIOS_URL)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 15000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                }

                DataOutputStream(conn.outputStream).use { out ->
                    fun writeField(name: String, value: String) {
                        out.writeBytes("$twoHyphens$boundary$lineEnd")
                        out.writeBytes("Content-Disposition: form-data; name=\"$name\"$lineEnd$lineEnd")
                        out.write(value.toByteArray(Charsets.UTF_8))
                        out.writeBytes(lineEnd)
                    }

                    writeField("id_profile", targetProfileId.toString())
                    writeField("title", title)
                    writeField("category", category)
                    writeField("description", description)

                    out.writeBytes("$twoHyphens$boundary$lineEnd")
                    out.writeBytes(
                        "Content-Disposition: form-data; name=\"image\"; filename=\"$fileName\"$lineEnd"
                    )
                    out.writeBytes("Content-Type: $mimeType$lineEnd$lineEnd")
                    out.write(uploadBytes)
                    out.writeBytes(lineEnd)
                    out.writeBytes("$twoHyphens$boundary$twoHyphens$lineEnd")
                    out.flush()
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                conn.disconnect()

                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                val ok = code in 200..299 && json.optBoolean("success", true)

                if (!ok && code == 422 && !isRetry && body.contains("id profile", ignoreCase = true)) {
                    val syncedId = fetchRealPhotographerProfileId()
                    if (syncedId != null && syncedId > 0 && syncedId != targetProfileId) {
                        profileId = syncedId
                        SessionManager.savePhotographerSession(this, profileId, userName)
                        uploadPortfolioRequest(
                            targetProfileId = syncedId,
                            title = title,
                            category = category,
                            description = description,
                            imageUri = imageUri,
                            isRetry = true
                        )
                        return@execute
                    }
                }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    btnSave.isEnabled = true
                    btnSave.text = "Simpan Portofolio"

                    if (ok) {
                        Toast.makeText(this, "Portofolio berhasil ditambahkan", Toast.LENGTH_SHORT).show()
                        setResult(Activity.RESULT_OK)
                        finish()
                    } else {
                        Toast.makeText(this, parseValidationError(body, code), Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    btnSave.isEnabled = true
                    btnSave.text = "Simpan Portofolio"
                    Toast.makeText(
                        this,
                        "Gagal upload: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}