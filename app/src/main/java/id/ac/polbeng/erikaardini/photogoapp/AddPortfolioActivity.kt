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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.button.MaterialButton
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.Executors

class AddPortfolioActivity : AppCompatActivity() {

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

        ApiClient.init(applicationContext)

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
        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
            return
        }
        profileId = SessionManager.getProfileId(this, profileId)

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
        btnSave.text = "Mengompres & Mengunggah..."
        uploadPortfolioRequest(title, category, description, uri)
    }

    private fun compressAndResizeImage(uri: Uri, maxDimension: Int = 1280, maxQuality: Int = 80): ByteArray? {
        return try {
            val inputStream = contentResolver.openInputStream(uri) ?: return null
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeStream(inputStream, null, options)
            inputStream.close()

            val originalWidth = options.outWidth
            val originalHeight = options.outHeight
            if (originalWidth <= 0 || originalHeight <= 0) return null

            var sampleSize = 1
            while (originalWidth / sampleSize > maxDimension || originalHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            val is2 = contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(is2, null, decodeOptions) ?: return null
            is2.close()

            val width = bitmap.width
            val height = bitmap.height
            val scale = minOf(maxDimension.toFloat() / width, maxDimension.toFloat() / height, 1.0f)

            val scaledBitmap = if (scale < 1.0f) {
                Bitmap.createScaledBitmap(bitmap, (width * scale).toInt(), (height * scale).toInt(), true).also {
                    if (it != bitmap) bitmap.recycle()
                }
            } else {
                bitmap
            }

            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, maxQuality, outputStream)
            scaledBitmap.recycle()
            outputStream.toByteArray()
        } catch (e: Exception) {
            android.util.Log.e("AddPortfolio", "Gagal mengompres gambar: ${e.message}", e)
            null
        }
    }

    private fun uploadPortfolioRequest(
        title: String,
        category: String,
        description: String,
        imageUri: Uri
    ) {
        ioExecutor.execute {
            val uploadBytes = compressAndResizeImage(imageUri, maxDimension = 1280, maxQuality = 80)
                ?: contentResolver.openInputStream(imageUri)?.use { it.readBytes() }

            if (uploadBytes == null || uploadBytes.isEmpty()) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    btnSave.isEnabled = true
                    btnSave.text = "Simpan Portofolio"
                    Toast.makeText(this, "Gagal membaca file foto", Toast.LENGTH_SHORT).show()
                }
                return@execute
            }

            val requestBodyBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("title", title)
                .addFormDataPart("category", category)
                .addFormDataPart("description", description)

            val imageRequestBody = uploadBytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
            requestBodyBuilder.addFormDataPart("image", "portfolio_${System.currentTimeMillis()}.jpg", imageRequestBody)

            val url = "${ApiClient.BASE_URL}photographer/portfolios"
            val request = ApiClient.authenticatedRequestBuilder(this, url)
                .post(requestBodyBuilder.build())
                .build()

            ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    val errorDetail = when (e) {
                        is SocketTimeoutException -> "Koneksi waktu habis (timeout 60 detik). Silakan periksa jaringan dan coba lagi."
                        is UnknownHostException -> "Server tidak ditemukan. Pastikan IP backend (${ApiClient.BASE_HOST}) aktif dan perangkat terhubung."
                        else -> "Gagal upload: ${e.localizedMessage ?: e.message}"
                    }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        btnSave.isEnabled = true
                        btnSave.text = "Simpan Portofolio"
                        AlertDialog.Builder(this@AddPortfolioActivity)
                            .setTitle("Gagal Mengunggah Portofolio")
                            .setMessage(errorDetail)
                            .setPositiveButton("Tutup", null)
                            .show()
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val code = response.code
                    val isSuccessful = response.isSuccessful
                    val bodyStr = response.use { it.body?.string().orEmpty() }
                    android.util.Log.d("AddPortfolio", "Upload status: $code, body: $bodyStr")

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        btnSave.isEnabled = true
                        btnSave.text = "Simpan Portofolio"

                        if (isSuccessful) {
                            Toast.makeText(this@AddPortfolioActivity, "Portofolio berhasil ditambahkan!", Toast.LENGTH_SHORT).show()
                            setResult(Activity.RESULT_OK)
                            finish()
                        } else {
                            val errorMsg = if (code == 401) {
                                "Sesi login tidak valid atau telah berakhir (401 Unauthenticated). Silakan login kembali."
                            } else {
                                ApiClient.parseError(bodyStr)
                            }
                            AlertDialog.Builder(this@AddPortfolioActivity)
                                .setTitle("Gagal Upload (HTTP $code)")
                                .setMessage(errorMsg)
                                .setPositiveButton("Tutup", null)
                                .show()
                        }
                    }
                }
            })
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}