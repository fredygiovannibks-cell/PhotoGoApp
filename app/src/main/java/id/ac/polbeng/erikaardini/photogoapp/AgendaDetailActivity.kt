package id.ac.polbeng.erikaardini.photogoapp

import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.ImageButton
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
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.Executors

class AgendaDetailActivity : AppCompatActivity() {

    companion object {
        private val BASE_URL = ApiClient.BASE_URL.removeSuffix("/")
    }

    private lateinit var tvStatusBadge: TextView
    private lateinit var btnStartSession: MaterialButton

    private var bookingId: Int = -1
    private var clientName: String = "Klien"
    private var currentStatus: String = "confirmed"
    private var isSubmitting: Boolean = false
    private var selectedPhotoUri: Uri? = null
    private var pendingCaption: String = ""
    private var dialogTvSelectedPhoto: TextView? = null

    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val pickPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedPhotoUri = uri
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "foto_terpilih"
            dialogTvSelectedPhoto?.text = "File dipilih: $fileName"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_agenda_detail)

        ApiClient.init(applicationContext)

        val btnBack = findViewById<ImageButton>(R.id.btnBackAgendaDetail)
        tvStatusBadge = findViewById(R.id.tvAgendaStatusBadge)
        val tvClientName = findViewById<TextView>(R.id.tvDetailClientName)
        val tvPackageName = findViewById<TextView>(R.id.tvDetailPackageName)
        val tvSchedule = findViewById<TextView>(R.id.tvDetailSchedule)
        val tvLocation = findViewById<TextView>(R.id.tvDetailLocation)
        val tvNotes = findViewById<TextView>(R.id.tvDetailNotes)
        val tvNetIncome = findViewById<TextView>(R.id.tvDetailNetIncome)
        btnStartSession = findViewById(R.id.btnStartSession)

        bookingId = intent.getIntExtra("EXTRA_BOOKING_ID", -1)
        clientName = intent.getStringExtra("EXTRA_CLIENT_NAME") ?: "Klien"
        val packageName = intent.getStringExtra("EXTRA_PACKAGE_NAME") ?: "Sesi Pemotretan"
        val date = intent.getStringExtra("EXTRA_BOOKING_DATE") ?: "-"
        val time = intent.getStringExtra("EXTRA_EVENT_TIME") ?: "-"
        val location = intent.getStringExtra("EXTRA_LOCATION") ?: "-"
        val notes = intent.getStringExtra("EXTRA_NOTES") ?: "Tidak ada catatan khusus"
        val totalPrice = intent.getDoubleExtra("EXTRA_TOTAL_PRICE", 0.0)
        currentStatus = intent.getStringExtra("EXTRA_STATUS") ?: "confirmed"

        val formatter = NumberFormat.getCurrencyInstance(Locale("id", "ID")).apply {
            maximumFractionDigits = 0
        }

        tvClientName.text = clientName
        tvPackageName.text = packageName
        tvSchedule.text = "$date • $time"
        tvLocation.text = location
        tvNotes.text = notes
        tvNetIncome.text = formatter.format(totalPrice)

        renderStatusUI()

        btnBack.setOnClickListener {
            finish()
        }

        btnStartSession.setOnClickListener {
            if (isSubmitting) return@setOnClickListener

            if (bookingId <= 0) {
                Toast.makeText(
                    this,
                    "ID booking tidak valid untuk diperbarui ke server.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            when (currentStatus.lowercase(Locale.ROOT)) {
                "pending", "pending_payment" -> confirmBooking()
                "confirmed" -> startSession()
                "in_progress" -> showSendDeliveryDialog()
                "delivered" -> Toast.makeText(
                    this,
                    "Hasil foto sudah dikirim ke $clientName. Menunggu konfirmasi selesai dari klien.",
                    Toast.LENGTH_SHORT
                ).show()
                "completed" -> Toast.makeText(
                    this,
                    "Sesi pemotretan bersama $clientName sudah selesai",
                    Toast.LENGTH_SHORT
                ).show()
                else -> Toast.makeText(
                    this,
                    "Status pesanan saat ini: $currentStatus",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun renderStatusUI() {
        when (currentStatus.lowercase(Locale.ROOT)) {
            "pending", "pending_payment" -> {
                tvStatusBadge.text = "• Menunggu Konfirmasi"
                tvStatusBadge.setTextColor(0xFF92400E.toInt())
                btnStartSession.isEnabled = true
                btnStartSession.text = "Terima Pesanan"
            }
            "confirmed" -> {
                tvStatusBadge.text = "• Terkonfirmasi"
                tvStatusBadge.setTextColor(0xFF15803D.toInt())
                btnStartSession.isEnabled = true
                btnStartSession.text = "Mulai Sesi Pemotretan"
            }
            "in_progress" -> {
                tvStatusBadge.text = "• Sedang Berlangsung"
                tvStatusBadge.setTextColor(0xFF1D4ED8.toInt())
                btnStartSession.isEnabled = true
                btnStartSession.text = "Kirim Hasil Foto"
            }
            "delivered" -> {
                tvStatusBadge.text = "• Foto Terkirim"
                tvStatusBadge.setTextColor(0xFF0369A1.toInt())
                btnStartSession.isEnabled = true
                btnStartSession.text = "Menunggu Klien Selesaikan"
            }
            "completed" -> {
                tvStatusBadge.text = "• Selesai"
                tvStatusBadge.setTextColor(0xFF1E3A8A.toInt())
                btnStartSession.isEnabled = false
                btnStartSession.text = "Sesi Selesai"
            }
            "cancelled" -> {
                tvStatusBadge.text = "• Dibatalkan"
                tvStatusBadge.setTextColor(0xFFB91C1C.toInt())
                btnStartSession.isEnabled = false
                btnStartSession.text = "Pesanan Dibatalkan"
            }
            else -> {
                tvStatusBadge.text = "• $currentStatus"
                btnStartSession.isEnabled = true
                btnStartSession.text = "Mulai Sesi Pemotretan"
            }
        }
    }

    private fun showSendDeliveryDialog() {
        selectedPhotoUri = null
        pendingCaption = ""

        val paddingPx = (16 * resources.displayMetrics.density).toInt()
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(paddingPx, paddingPx, paddingPx, 0)
        }

        val btnPickPhoto = MaterialButton(this).apply {
            text = "Pilih Foto dari Galeri"
            isAllCaps = false
            setOnClickListener {
                pickPhotoLauncher.launch("image/*")
            }
        }

        val tvSelected = TextView(this).apply {
            text = "Belum ada foto dipilih"
            textSize = 12f
            setTextColor(0xFF6B7280.toInt())
            setPadding(0, (8 * resources.displayMetrics.density).toInt(), 0, (12 * resources.displayMetrics.density).toInt())
        }
        dialogTvSelectedPhoto = tvSelected

        val etCaption = EditText(this).apply {
            hint = "Keterangan / link galeri (opsional)"
            textSize = 14f
        }

        container.addView(btnPickPhoto)
        container.addView(tvSelected)
        container.addView(etCaption)

        AlertDialog.Builder(this)
            .setTitle("Kirim Hasil Foto ke $clientName")
            .setView(container)
            .setPositiveButton("Kirim") { dialog, _ ->
                pendingCaption = etCaption.text?.toString()?.trim().orEmpty()
                val uri = selectedPhotoUri
                dialog.dismiss()
                dialogTvSelectedPhoto = null
                if (uri == null) {
                    Toast.makeText(
                        this,
                        "Pilih minimal 1 foto terlebih dahulu.",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    uploadPhotoDelivery(uri, pendingCaption)
                }
            }
            .setNegativeButton("Batal") { dialog, _ ->
                dialogTvSelectedPhoto = null
                dialog.dismiss()
            }
            .setOnDismissListener {
                dialogTvSelectedPhoto = null
            }
            .show()
    }

    private fun uploadPhotoDelivery(photoUri: Uri, caption: String) {
        isSubmitting = true
        btnStartSession.isEnabled = false
        btnStartSession.text = "Mengirim foto..."

        ioExecutor.execute {
            var tempFile: File? = null
            try {
                val mimeType = contentResolver.getType(photoUri) ?: "image/jpeg"
                val extension = MimeTypeMap.getSingleton()
                    .getExtensionFromMimeType(mimeType)
                    ?.takeIf { it.isNotBlank() }
                    ?: "jpg"

                tempFile = File.createTempFile("delivery_${bookingId}_", ".$extension", cacheDir)
                contentResolver.openInputStream(photoUri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: throw IOException("Tidak dapat membaca file foto")

                val multipartBuilder = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "photo",
                        tempFile.name,
                        tempFile.asRequestBody(mimeType.toMediaTypeOrNull())
                    )

                if (caption.isNotBlank()) {
                    multipartBuilder.addFormDataPart("caption", caption)
                }

                val url = "$BASE_URL/bookings/$bookingId/deliveries"
                val request = ApiClient.authenticatedRequestBuilder(this, url)
                    .post(multipartBuilder.build())
                    .build()

                ApiClient.okHttpClient.newCall(request).execute().use { response ->
                    val isSuccessful = response.isSuccessful
                    val code = response.code
                    val raw = response.body?.string().orEmpty()
                    val parsedErr = ApiClient.parseError(raw)

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        isSubmitting = false
                        if (isSuccessful) {
                            currentStatus = "delivered"
                            renderStatusUI()
                            Toast.makeText(
                                this@AgendaDetailActivity,
                                "Hasil foto berhasil dikirim ke $clientName",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            renderStatusUI()
                            val msg = parsedErr.ifBlank { "Gagal mengirim foto (HTTP $code)" }
                            Toast.makeText(this@AgendaDetailActivity, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    isSubmitting = false
                    renderStatusUI()
                    Toast.makeText(
                        this@AgendaDetailActivity,
                        "Error kirim foto: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                tempFile?.delete()
            }
        }
    }

    private fun confirmBooking() {
        isSubmitting = true
        btnStartSession.isEnabled = false
        btnStartSession.text = "Memproses..."

        ioExecutor.execute {
            val endpoints = listOf(
                "$BASE_URL/photographer/bookings/$bookingId/status",
                "$BASE_URL/bookings/$bookingId/status"
            )
            val payload = JSONObject().apply {
                put("status", "confirmed")
            }.toString()

            var success = false
            var lastCode = -1
            var lastMsg = ""

            for (endpoint in endpoints) {
                try {
                    val body = payload.toRequestBody("application/json".toMediaTypeOrNull())
                    val request = ApiClient.authenticatedRequestBuilder(this, endpoint)
                        .patch(body)
                        .build()

                    ApiClient.okHttpClient.newCall(request).execute().use { response ->
                        lastCode = response.code
                        val raw = response.body?.string().orEmpty()
                        lastMsg = ApiClient.parseError(raw)
                        if (response.isSuccessful) {
                            success = true
                        }
                    }

                    if (success || lastCode != 404) {
                        break
                    }
                } catch (e: Exception) {
                    lastMsg = e.localizedMessage.orEmpty()
                }
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isSubmitting = false
                if (success) {
                    currentStatus = "confirmed"
                    renderStatusUI()
                    Toast.makeText(
                        this,
                        "Pesanan $clientName berhasil dikonfirmasi",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    renderStatusUI()
                    val msg = if (lastMsg.isNotBlank()) lastMsg else "Gagal menerima pesanan (HTTP $lastCode)"
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun startSession() {
        isSubmitting = true
        btnStartSession.isEnabled = false
        btnStartSession.text = "Memulai sesi..."

        val url = "$BASE_URL/bookings/$bookingId/start"
        val requestBody = "{}".toRequestBody("application/json".toMediaTypeOrNull())
        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .post(requestBody)
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    isSubmitting = false
                    renderStatusUI()
                    Toast.makeText(
                        this@AgendaDetailActivity,
                        "Gagal memulai sesi: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val isSuccessful = response.isSuccessful
                val code = response.code
                val raw = response.use { it.body?.string().orEmpty() }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    isSubmitting = false
                    if (isSuccessful) {
                        currentStatus = "in_progress"
                        renderStatusUI()
                        Toast.makeText(
                            this@AgendaDetailActivity,
                            "Sesi pemotretan bersama $clientName dimulai",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        renderStatusUI()
                        val msg = ApiClient.parseError(raw).ifBlank { "Gagal memulai sesi (HTTP $code)" }
                        Toast.makeText(this@AgendaDetailActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}