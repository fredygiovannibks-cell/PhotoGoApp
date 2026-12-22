package id.ac.polbeng.erikaardini.photogoapp

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Executors

class ClientOrdersActivity : AppCompatActivity() {

    private val client = OkHttpClient()
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private var allOrders = mutableListOf<ClientOrder>()
    private var currentFilterTab = "Menunggu"
    private var clientName = "Amanda"
    private var clientUserId = -1

    private lateinit var tvClientAvatar: TextView
    private lateinit var btnTabPending: MaterialButton
    private lateinit var btnTabScheduled: MaterialButton
    private lateinit var btnTabCompleted: MaterialButton
    private var layoutHistoryActionBar: LinearLayout? = null
    private var btnClearAllHistory: MaterialButton? = null
    private lateinit var rvOrders: RecyclerView
    private lateinit var tvEmptyOrders: TextView
    private lateinit var bottomNavClient: BottomNavigationView
    private lateinit var orderAdapter: ClientOrderAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_client_orders)

        ApiClient.init(applicationContext)

        bindViews()
        loadSessionInfo()
        setupBottomNav()
        setupRecyclerView()
        setupTabs()
        loadOrdersData()
    }

    override fun onResume() {
        super.onResume()
        bottomNavClient.selectedItemId = R.id.nav_client_orders
        animateBottomNavItem(R.id.nav_client_orders)
        loadOrdersData()
    }

    private fun bindViews() {
        tvClientAvatar = findViewById(R.id.tvClientAvatarOrders)
        btnTabPending = findViewById(R.id.btnTabPending)
        btnTabScheduled = findViewById(R.id.btnTabScheduled)
        btnTabCompleted = findViewById(R.id.btnTabCompleted)
        layoutHistoryActionBar = findViewById(R.id.layoutHistoryActionBar)
        btnClearAllHistory = findViewById(R.id.btnClearAllHistory)
        rvOrders = findViewById(R.id.rvClientOrders)
        tvEmptyOrders = findViewById(R.id.tvEmptyClientOrders)
        bottomNavClient = findViewById(R.id.bottomNavClient)
    }

    private fun loadSessionInfo() {
        val prefs = getSharedPreferences("photogo_prefs", MODE_PRIVATE)
        clientUserId = prefs.getInt("user_id", -1)
        val savedName = prefs.getString("user_name", null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("Fotografer", ignoreCase = true) }
        clientName = savedName ?: "Amanda"
        tvClientAvatar.text = clientName.firstOrNull()?.uppercaseChar()?.toString() ?: "A"
    }

    private fun setupBottomNav() {
        bottomNavClient.selectedItemId = R.id.nav_client_orders
        bottomNavClient.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_client_home -> {
                    startActivity(Intent(this, ClientHomeActivity::class.java))
                    overridePendingTransition(0, 0)
                    finish()
                    true
                }
                R.id.nav_client_orders -> true
                R.id.nav_client_profile -> {
                    startActivity(Intent(this, ClientProfileActivity::class.java))
                    overridePendingTransition(0, 0)
                    finish()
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

    private fun setupRecyclerView() {
        orderAdapter = ClientOrderAdapter(
            items = emptyList(),
            onCancelClick = { order ->
                showCancelConfirmationDialog(order)
            },
            onAction1Click = { order ->
                when {
                    isDeliveredStatus(order.status) -> showDeliveredPhotosDialog(order)
                    isCompletedStatus(order.status) -> showReviewDialog(order)
                    else -> Toast.makeText(
                        this,
                        "Membuka Chat dengan ${order.photographerName}...",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onAction2Click = { order ->
                if (isRejectedOrCancelledStatus(order.status)) {
                    val intent = Intent(this, ClientHomeActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    }
                    startActivity(intent)
                    overridePendingTransition(0, 0)
                } else if (isDeliveredStatus(order.status)) {
                    completeOrderApiAndLocal(order)
                } else if (isCompletedStatus(order.status)) {
                    fetchAndDownloadOrderPhotos(order)
                } else {
                    val locQuery = order.location.ifBlank { "Bengkalis" }
                    val uri = Uri.parse("geo:0,0?q=${Uri.encode(locQuery)}")
                    val intent = Intent(Intent.ACTION_VIEW, uri)
                    try {
                        startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(this, "Lokasi: $locQuery", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDeleteHistoryClick = { order ->
                showDeleteSingleHistoryDialog(order)
            }
        )
        rvOrders.layoutManager = LinearLayoutManager(this)
        rvOrders.adapter = orderAdapter
    }

    private fun showDeleteSingleHistoryDialog(order: ClientOrder) {
        val codeLabel = order.orderCode.ifBlank { "#PG-${1000 + (order.id % 9000)}" }
        AlertDialog.Builder(this)
            .setTitle("Hapus Riwayat?")
            .setMessage("Riwayat pesanan $codeLabel akan dihapus dari daftar Anda.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ ->
                HiddenOrderHistoryManager.hideOrder(this, order)
                applyFilter()
                Toast.makeText(this, "Riwayat $codeLabel dihapus.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showDeleteAllHistoryDialog(visibleHistoryOrders: List<ClientOrder>) {
        if (visibleHistoryOrders.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("Hapus Semua Riwayat?")
            .setMessage("Semua riwayat pesanan pada tab Selesai (${visibleHistoryOrders.size} item) akan dihapus dari daftar Anda.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus Semua") { _, _ ->
                HiddenOrderHistoryManager.hideOrders(this, visibleHistoryOrders)
                applyFilter()
                Toast.makeText(this, "Semua riwayat pesanan dihapus.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showReviewDialog(order: ClientOrder) {
        if (order.id <= 0) {
            Toast.makeText(this, "ID pesanan tidak valid.", Toast.LENGTH_SHORT).show()
            return
        }

        val paddingPx = (16 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(paddingPx, paddingPx, paddingPx, 0)
        }

        val ratingBar = RatingBar(this).apply {
            numStars = 5
            stepSize = 1f
            rating = 5f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = (12 * resources.displayMetrics.density).toInt()
            layoutParams = lp
        }

        val etComment = EditText(this).apply {
            hint = "Tulis ulasan untuk ${order.photographerName} (opsional)"
            textSize = 14f
            minLines = 2
        }

        container.addView(ratingBar)
        container.addView(etComment)

        AlertDialog.Builder(this)
            .setTitle("Beri Ulasan (${order.photographerName})")
            .setView(container)
            .setPositiveButton("Kirim Ulasan") { dialog, _ ->
                val ratingInt = ratingBar.rating.toInt().coerceIn(1, 5)
                val commentStr = etComment.text?.toString()?.trim().orEmpty()
                dialog.dismiss()
                submitReview(order, ratingInt, commentStr)
            }
            .setNegativeButton("Batal") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    private fun submitReview(order: ClientOrder, rating: Int, comment: String) {
        val loadingDialog = AlertDialog.Builder(this)
            .setTitle("Mengirim Ulasan")
            .setMessage("Menyimpan ulasan Anda untuk ${order.photographerName}...")
            .setCancelable(false)
            .create()
        loadingDialog.show()

        ioExecutor.execute {
            val baseUrl = ApiClient.BASE_URL.removeSuffix("/")
            val url = "$baseUrl/bookings/${order.id}/reviews"
            try {
                val payload = JSONObject().apply {
                    put("rating", rating)
                    if (comment.isNotBlank()) {
                        put("comment", comment)
                    }
                }.toString()

                val body = payload.toRequestBody("application/json".toMediaTypeOrNull())
                val request = ApiClient.authenticatedRequestBuilder(this, url)
                    .post(body)
                    .build()

                ApiClient.okHttpClient.newCall(request).execute().use { response ->
                    val isOk = response.isSuccessful
                    val code = response.code
                    val raw = response.body?.string().orEmpty()
                    val parsedMsg = ApiClient.parseError(raw)

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        loadingDialog.dismiss()

                        if (isOk) {
                            Toast.makeText(
                                this@ClientOrdersActivity,
                                "Ulasan ($rating bintang) untuk ${order.photographerName} berhasil dikirim!",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            val msg = parsedMsg.ifBlank { "Gagal mengirim ulasan (HTTP $code)" }
                            AlertDialog.Builder(this@ClientOrdersActivity)
                                .setTitle("Ulasan")
                                .setMessage(msg)
                                .setPositiveButton("Tutup", null)
                                .show()
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    loadingDialog.dismiss()
                    Toast.makeText(
                        this@ClientOrdersActivity,
                        "Error kirim ulasan: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun resolveDeliveryUrl(rawUrl: String?): String? {
        val clean = rawUrl?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?: return null

        val apiOrigin = ApiClient.BASE_URL
            .trim()
            .removeSuffix("/")
            .removeSuffix("/api/v1")
            .removeSuffix("/api")

        if (apiOrigin.isBlank()) return clean

        return clean
            .replace(
                Regex("^https?://(localhost|127\\.0\\.0\\.1|10\\.0\\.2\\.2)(:\\d+)?", RegexOption.IGNORE_CASE),
                apiOrigin
            )
            .let { if (it.startsWith("/")) "$apiOrigin$it" else it }
    }

    private fun downloadPhotoToDevice(photoUrl: String, fileNameHint: String) {
        val cleanUrl = resolveDeliveryUrl(photoUrl)
        if (cleanUrl.isNullOrBlank()) {
            Toast.makeText(this, "URL foto tidak tersedia.", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val uri = Uri.parse(cleanUrl)
            val safeName = fileNameHint
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "photogo_${System.currentTimeMillis()}.jpg" }
            val finalFileName = if (safeName.contains(".")) safeName else "$safeName.jpg"

            val request = DownloadManager.Request(uri).apply {
                setTitle(finalFileName)
                setDescription("Mengunduh hasil foto dari PhotoGo")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, finalFileName)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }

            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, "Mengunduh $finalFileName ke folder Download...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Gagal memulai unduhan: ${e.localizedMessage ?: e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun fetchAndDownloadOrderPhotos(order: ClientOrder) {
        if (order.id <= 0) {
            Toast.makeText(this, "ID pesanan tidak valid.", Toast.LENGTH_SHORT).show()
            return
        }

        val loadingDialog = AlertDialog.Builder(this)
            .setTitle("Unduh Foto (${order.orderCode})")
            .setMessage("Menyiapkan file foto dari server...")
            .setCancelable(true)
            .create()
        loadingDialog.show()

        ioExecutor.execute {
            val baseUrl = ApiClient.BASE_URL.removeSuffix("/")
            val url = "$baseUrl/bookings/${order.id}/deliveries"
            try {
                val request = ApiClient.authenticatedRequestBuilder(this, url)
                    .get()
                    .build()

                ApiClient.okHttpClient.newCall(request).execute().use { response ->
                    val isOk = response.isSuccessful
                    val code = response.code
                    val raw = response.body?.string().orEmpty()

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        loadingDialog.dismiss()

                        if (!isOk) {
                            val err = ApiClient.parseError(raw).ifBlank { "Gagal mengambil foto (HTTP $code)" }
                            Toast.makeText(this@ClientOrdersActivity, err, Toast.LENGTH_SHORT).show()
                            return@runOnUiThread
                        }

                        val root = JSONObject(raw)
                        val dataObj = root.optJSONObject("data")
                        val deliveriesArr = dataObj?.optJSONArray("deliveries") ?: JSONArray()

                        if (deliveriesArr.length() == 0) {
                            Toast.makeText(this@ClientOrdersActivity, "Belum ada file foto untuk diunduh.", Toast.LENGTH_SHORT).show()
                            return@runOnUiThread
                        }

                        val cleanCode = order.orderCode.removePrefix("#").ifBlank { "${order.id}" }
                        var downloadedCount = 0
                        for (i in 0 until deliveriesArr.length()) {
                            val itemObj = deliveriesArr.optJSONObject(i) ?: continue
                            val rawFileUrl = itemObj.optString("file_url", "")
                            val rawFilePath = itemObj.optString("file_path", "")
                            val candidateUrl = when {
                                rawFileUrl.isNotBlank() && rawFileUrl != "null" -> rawFileUrl
                                rawFilePath.isNotBlank() && rawFilePath != "null" -> "/storage/${rawFilePath.removePrefix("/")}"
                                else -> null
                            }
                            val resolved = resolveDeliveryUrl(candidateUrl)
                            if (resolved != null) {
                                downloadPhotoToDevice(resolved, "PhotoGo_${cleanCode}_${i + 1}.jpg")
                                downloadedCount++
                            }
                        }

                        if (downloadedCount == 0) {
                            Toast.makeText(this@ClientOrdersActivity, "URL foto tidak ditemukan.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    loadingDialog.dismiss()
                    Toast.makeText(
                        this@ClientOrdersActivity,
                        "Error unduh foto: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun showDeliveredPhotosDialog(order: ClientOrder) {
        if (order.id <= 0) {
            Toast.makeText(this, "ID pesanan tidak valid.", Toast.LENGTH_SHORT).show()
            return
        }

        val loadingDialog = AlertDialog.Builder(this)
            .setTitle("Hasil Foto (${order.orderCode})")
            .setMessage("Memuat daftar foto yang dikirim ${order.photographerName}...")
            .setCancelable(true)
            .create()
        loadingDialog.show()

        ioExecutor.execute {
            val baseUrl = ApiClient.BASE_URL.removeSuffix("/")
            val url = "$baseUrl/bookings/${order.id}/deliveries"
            try {
                val request = ApiClient.authenticatedRequestBuilder(this, url)
                    .get()
                    .build()

                ApiClient.okHttpClient.newCall(request).execute().use { response ->
                    val isOk = response.isSuccessful
                    val code = response.code
                    val raw = response.body?.string().orEmpty()

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        loadingDialog.dismiss()

                        if (!isOk) {
                            val err = ApiClient.parseError(raw).ifBlank { "Gagal memuat foto (HTTP $code)" }
                            Toast.makeText(this@ClientOrdersActivity, err, Toast.LENGTH_SHORT).show()
                            return@runOnUiThread
                        }

                        val root = JSONObject(raw)
                        val dataObj = root.optJSONObject("data")
                        val deliveriesArr = dataObj?.optJSONArray("deliveries") ?: JSONArray()

                        if (deliveriesArr.length() == 0) {
                            AlertDialog.Builder(this@ClientOrdersActivity)
                                .setTitle("Hasil Foto (${order.orderCode})")
                                .setMessage("Belum ada file foto yang tercatat untuk pesanan ini.")
                                .setPositiveButton("Tutup", null)
                                .show()
                            return@runOnUiThread
                        }

                        val itemsText = StringBuilder()
                        var firstUrl: String? = null
                        for (i in 0 until deliveriesArr.length()) {
                            val itemObj = deliveriesArr.optJSONObject(i) ?: continue
                            val rawFileUrl = itemObj.optString("file_url", "")
                            val rawFilePath = itemObj.optString("file_path", "")
                            val candidateUrl = when {
                                rawFileUrl.isNotBlank() && rawFileUrl != "null" -> rawFileUrl
                                rawFilePath.isNotBlank() && rawFilePath != "null" -> "/storage/${rawFilePath.removePrefix("/")}"
                                else -> null
                            }
                            val fileUrl = resolveDeliveryUrl(candidateUrl)
                            val caption = itemObj.optString("caption", "").takeIf { it.isNotBlank() && it != "null" }

                            if (firstUrl == null && fileUrl != null) {
                                firstUrl = fileUrl
                            }
                            itemsText.append("${i + 1}. ")
                            if (caption != null) itemsText.append("$caption\n")
                            if (fileUrl != null) itemsText.append("$fileUrl\n")
                            itemsText.append("\n")
                        }

                        val builder = AlertDialog.Builder(this@ClientOrdersActivity)
                            .setTitle("Hasil Foto (${deliveriesArr.length()} file)")
                            .setMessage(itemsText.toString().trim().ifBlank { "Foto tersedia." })
                            .setPositiveButton("Tutup", null)

                        if (firstUrl != null) {
                            val targetUrl = firstUrl
                            val cleanCode = order.orderCode.removePrefix("#").ifBlank { "${order.id}" }
                            builder.setPositiveButton("Unduh Foto") { _, _ ->
                                downloadPhotoToDevice(targetUrl, "PhotoGo_${cleanCode}_1.jpg")
                            }
                            builder.setNegativeButton("Tutup", null)
                            builder.setNeutralButton("Buka di Browser") { _, _ ->
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                                } catch (_: Exception) {
                                    Toast.makeText(this@ClientOrdersActivity, targetUrl, Toast.LENGTH_LONG).show()
                                }
                            }
                        }

                        builder.show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    loadingDialog.dismiss()
                    Toast.makeText(
                        this@ClientOrdersActivity,
                        "Error memuat foto: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun showCancelConfirmationDialog(order: ClientOrder) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_cancel_order, null)
        val tvInfo = dialogView.findViewById<TextView>(R.id.tvCancelDialogInfo)
        val rgReason = dialogView.findViewById<RadioGroup>(R.id.rgCancelReason)
        val btnKeep = dialogView.findViewById<MaterialButton>(R.id.btnDialogKeepOrder)
        val btnConfirm = dialogView.findViewById<MaterialButton>(R.id.btnDialogConfirmCancel)

        val codeLabel = order.orderCode.ifBlank { "#PG-${1000 + (order.id % 9000)}" }
        tvInfo.text = "Pesanan $codeLabel dengan ${order.photographerName} akan dibatalkan."

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        btnKeep.setOnClickListener { dialog.dismiss() }

        btnConfirm.setOnClickListener {
            val selectedRbId = rgReason.checkedRadioButtonId
            val reasonStr = if (selectedRbId != -1) {
                dialogView.findViewById<RadioButton>(selectedRbId)?.text?.toString() ?: "Dibatalkan oleh klien"
            } else {
                "Dibatalkan oleh klien"
            }

            dialog.dismiss()
            cancelOrderApiAndLocal(order, reasonStr)
        }

        dialog.show()
    }

    private fun cancelOrderApiAndLocal(order: ClientOrder, reason: String) {
        lifecycleScope.launch {
            try {
                val response = ApiClient.apiService.cancelBooking(order.id)
                if (response.isSuccessful) {
                    val index = findOrderIndex(order)
                    if (index != -1) {
                        allOrders[index] = allOrders[index].copy(
                            status = "Dibatalkan",
                            rejectionReason = reason
                        )
                    } else {
                        allOrders.add(
                            order.copy(
                                status = "Dibatalkan",
                                rejectionReason = reason
                            )
                        )
                    }
                    saveAllOrdersToCache()
                    applyFilter()
                    val codeLabel = order.orderCode.ifBlank { "#PG-${1000 + (order.id % 9000)}" }
                    Toast.makeText(this@ClientOrdersActivity, "Pesanan $codeLabel berhasil dibatalkan.", Toast.LENGTH_LONG).show()
                } else {
                    val rawError = response.errorBody()?.string()
                    val errorMsg = ApiClient.parseError(rawError)
                    AlertDialog.Builder(this@ClientOrdersActivity)
                        .setTitle("Gagal Membatalkan Pesanan (HTTP ${response.code()})")
                        .setMessage(errorMsg)
                        .setPositiveButton("Tutup", null)
                        .show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@ClientOrdersActivity, "Error: ${e.localizedMessage ?: e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun completeOrderApiAndLocal(order: ClientOrder) {
        AlertDialog.Builder(this)
            .setTitle("Selesaikan Pesanan")
            .setMessage("Konfirmasi bahwa Anda telah menerima hasil foto dan menyelesaikan pesanan ini?")
            .setPositiveButton("Ya, Selesaikan") { dialog, _ ->
                dialog.dismiss()
                lifecycleScope.launch {
                    try {
                        val response = ApiClient.apiService.completeBooking(order.id)
                        if (response.isSuccessful) {
                            val index = findOrderIndex(order)
                            if (index != -1) {
                                allOrders[index] = allOrders[index].copy(status = "Selesai")
                            } else {
                                allOrders.add(order.copy(status = "Selesai"))
                            }
                            saveAllOrdersToCache()
                            applyFilter()
                            Toast.makeText(this@ClientOrdersActivity, "Pesanan berhasil diselesaikan!", Toast.LENGTH_LONG).show()
                        } else {
                            val rawError = response.errorBody()?.string()
                            val errorMsg = ApiClient.parseError(rawError)
                            AlertDialog.Builder(this@ClientOrdersActivity)
                                .setTitle("Gagal Menyelesaikan Pesanan (HTTP ${response.code()})")
                                .setMessage(errorMsg)
                                .setPositiveButton("Tutup", null)
                                .show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(this@ClientOrdersActivity, "Error: ${e.localizedMessage ?: e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun saveAllOrdersToCache() {
        try {
            val prefs = getSharedPreferences("photogo_prefs", MODE_PRIVATE)
            val array = JSONArray()

            allOrders.forEach { item ->
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("orderCode", item.orderCode)
                    put("photographerId", item.photographerId)
                    put("photographerName", item.photographerName)
                    put("photographerAvatar", item.photographerAvatar)
                    put("category", item.category)
                    put("eventDate", item.eventDate)
                    put("timeSlot", item.timeSlot)
                    put("location", item.location)
                    put("notes", item.notes)
                    put("paymentMethod", item.paymentMethod)
                    put("totalPrice", item.totalPrice)
                    put("status", item.status)
                    put("rejectionReason", item.rejectionReason ?: JSONObject.NULL)
                }
                array.put(obj)
            }

            prefs.edit().putString("client_orders_cache", array.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun setupTabs() {
        btnTabPending.setOnClickListener {
            currentFilterTab = "Menunggu"
            updateTabUI()
            applyFilter()
        }
        btnTabScheduled.setOnClickListener {
            currentFilterTab = "Dijadwalkan"
            updateTabUI()
            applyFilter()
        }
        btnTabCompleted.setOnClickListener {
            currentFilterTab = "Selesai"
            updateTabUI()
            applyFilter()
        }
        updateTabUI()
    }

    private fun updateTabUI() {
        val tabs = listOf(btnTabPending to "Menunggu", btnTabScheduled to "Dijadwalkan", btnTabCompleted to "Selesai")
        tabs.forEach { (button, tabName) ->
            val isSelected = currentFilterTab == tabName
            if (isSelected) {
                button.setBackgroundColor(Color.parseColor("#1D4ED8"))
                button.setTextColor(Color.WHITE)
            } else {
                button.setBackgroundColor(Color.TRANSPARENT)
                button.setTextColor(Color.parseColor("#64748B"))
            }
        }
    }

    private fun loadOrdersData() {
        allOrders.clear()

        val prefs = getSharedPreferences("photogo_prefs", MODE_PRIVATE)
        val localOrdersJson = prefs.getString("client_orders_cache", null)
        if (!localOrdersJson.isNullOrBlank()) {
            try {
                val array = JSONArray(localOrdersJson)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    allOrders.add(parseOrderJsonObject(obj))
                }
            } catch (_: Exception) {
            }
        }

        val newOrderJsonStr = intent.getStringExtra("EXTRA_NEW_ORDER_JSON")
        if (!newOrderJsonStr.isNullOrBlank()) {
            try {
                val obj = JSONObject(newOrderJsonStr)
                val newOrder = parseOrderJsonObject(obj)
                if (allOrders.none { normalizeOrderCode(it.orderCode) == normalizeOrderCode(newOrder.orderCode) }) {
                    allOrders.add(0, newOrder)
                }
            } catch (_: Exception) {
            }
        }

        applyFilter()
        fetchOrdersFromApi()
    }

    private fun fetchOrdersFromApi() {
        lifecycleScope.launch {
            try {
                val response = ApiClient.apiService.getBookings()
                if (response.isSuccessful && response.body() != null) {
                    val apiBookings = response.body()?.data ?: emptyList()
                    val mappedOrders = apiBookings.map { it.toClientOrder() }

                    mappedOrders.forEach { fetched ->
                        val localIdx = findOrderIndex(fetched)
                        if (localIdx == -1) {
                            allOrders.add(fetched)
                        } else {
                            val existing = allOrders[localIdx]
                            allOrders[localIdx] = fetched.copy(
                                notes = fetched.notes.ifBlank { existing.notes },
                                paymentMethod = fetched.paymentMethod.ifBlank { existing.paymentMethod },
                                rejectionReason = fetched.rejectionReason?.takeIf { it.isNotBlank() }
                                    ?: existing.rejectionReason
                            )
                        }
                    }
                    saveAllOrdersToCache()
                    applyFilter()
                } else {
                    android.util.Log.e("ClientOrdersActivity", "Failed fetching bookings: ${response.code()}")
                }
            } catch (e: Exception) {
                android.util.Log.e("ClientOrdersActivity", "Error fetching bookings: ${e.message}", e)
            }
        }
    }

    private fun findOrderIndex(target: ClientOrder): Int {
        val targetCode = normalizeOrderCode(target.orderCode)
        return allOrders.indexOfFirst {
            (it.id > 0 && target.id > 0 && it.id == target.id) ||
                    (targetCode.isNotEmpty() && normalizeOrderCode(it.orderCode) == targetCode)
        }
    }

    private fun normalizeOrderCode(code: String): String = code.removePrefix("#").trim()

    private fun isCompletedStatus(status: String): Boolean =
        status.contains("Selesai", ignoreCase = true) || status.equals("completed", ignoreCase = true)

    private fun isRejectedOrCancelledStatus(status: String): Boolean =
        status.contains("Ditolak", ignoreCase = true) ||
                status.contains("Dibatalkan", ignoreCase = true) ||
                status.contains("Batal", ignoreCase = true) ||
                status.contains("Kedaluwarsa", ignoreCase = true) ||
                status.equals("rejected", ignoreCase = true) ||
                status.equals("cancelled", ignoreCase = true) ||
                status.equals("canceled", ignoreCase = true) ||
                status.equals("expired", ignoreCase = true)

    private fun isCancelledStatus(status: String): Boolean =
        isRejectedOrCancelledStatus(status)

    private fun isDeliveredStatus(status: String): Boolean =
        status.contains("Foto Terkirim", ignoreCase = true) ||
                status.contains("Hasil Foto Dikirim", ignoreCase = true) ||
                status.equals("delivered", ignoreCase = true)

    private fun isScheduledStatus(status: String): Boolean =
        status.contains("Jadwal", ignoreCase = true) ||
                status.contains("Konfirmasi", ignoreCase = true) ||
                status.contains("Pemotretan Berlangsung", ignoreCase = true) ||
                status.contains("Proses Pemotretan", ignoreCase = true) ||
                isDeliveredStatus(status) ||
                status.equals("confirmed", ignoreCase = true) ||
                status.equals("in_progress", ignoreCase = true)

    private fun applyFilter() {
        val visibleOrders = HiddenOrderHistoryManager.filterVisibleOrders(this, allOrders)

        val visibleHistoryOrders = visibleOrders.filter {
            isCompletedStatus(it.status) || isRejectedOrCancelledStatus(it.status)
        }

        val filtered = when (currentFilterTab) {
            "Selesai" -> visibleHistoryOrders
            "Dijadwalkan" -> visibleOrders.filter {
                !isCompletedStatus(it.status) &&
                        !isRejectedOrCancelledStatus(it.status) &&
                        isScheduledStatus(it.status)
            }
            else -> visibleOrders.filter {
                !isCompletedStatus(it.status) &&
                        !isRejectedOrCancelledStatus(it.status) &&
                        !isScheduledStatus(it.status)
            }
        }

        val pendingCount = visibleOrders.count {
            !isCompletedStatus(it.status) &&
                    !isRejectedOrCancelledStatus(it.status) &&
                    !isScheduledStatus(it.status)
        }
        val scheduledCount = visibleOrders.count {
            !isCompletedStatus(it.status) &&
                    !isRejectedOrCancelledStatus(it.status) &&
                    isScheduledStatus(it.status)
        }
        val completedCount = visibleHistoryOrders.size

        btnTabPending.text = "Menunggu ($pendingCount)"
        btnTabScheduled.text = "Dijadwalkan ($scheduledCount)"
        btnTabCompleted.text = "Selesai ($completedCount)"

        val showHistoryActions = currentFilterTab == "Selesai" && visibleHistoryOrders.isNotEmpty()
        layoutHistoryActionBar?.visibility = if (showHistoryActions) View.VISIBLE else View.GONE
        btnClearAllHistory?.setOnClickListener {
            showDeleteAllHistoryDialog(visibleHistoryOrders)
        }

        if (filtered.isEmpty()) {
            rvOrders.visibility = View.GONE
            tvEmptyOrders.visibility = View.VISIBLE
        } else {
            rvOrders.visibility = View.VISIBLE
            tvEmptyOrders.visibility = View.GONE
            orderAdapter.updateData(filtered)
        }
    }

    private fun parseOrderJsonObject(obj: JSONObject): ClientOrder {
        val id = obj.optInt("id", obj.optInt("id_order", obj.optInt("id_booking", (1000..9999).random())))
        val code = obj.optString("orderCode", obj.optString("order_code", "#PG-${1000 + (id % 9000)}"))
        val pId = obj.optInt("photographerId", obj.optInt("id_profile", obj.optInt("profile_id", 1)))
        val pName = obj.optString("photographerName", obj.optString("photographer_name", obj.optString("name", "Fotografer")))
        val pAvatar = obj.optString("photographerAvatar", obj.optString("photographer_avatar", obj.optString("avatar", null)))
        val cat = obj.optString("category", obj.optString("specialty", obj.optString("package_name", "Sesi Pemotretan")))
        val date = obj.optString("eventDate", obj.optString("event_date", obj.optString("booking_date", "-")))
        val slot = obj.optString("timeSlot", obj.optString("time_slot", obj.optString("booking_slot", obj.optString("event_time", "-"))))
        val loc = obj.optString("location", "Bengkalis")
        val notes = obj.optString("notes", "")
        val pay = obj.optString("paymentMethod", obj.optString("payment_method", "QRIS Instant"))
        val price = obj.optLong("totalPrice", obj.optLong("total_price", obj.optLong("price", 0L)))
        val rawStatus = obj.optString("status", "Menunggu")
        val rawReason = obj.optString(
            "rejectionReason",
            obj.optString(
                "rejection_reason",
                obj.optString("cancel_reason", obj.optString("reason", ""))
            )
        ).trim().takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

        val statusNormalized = when (rawStatus.lowercase(Locale.ROOT)) {
            "pending", "pending_payment" -> "Menunggu"
            "confirmed", "terkonfirmasi", "dijadwalkan" -> "Dijadwalkan"
            "in_progress", "pemotretan berlangsung", "proses pemotretan" -> "Pemotretan Berlangsung"
            "delivered", "foto terkirim", "hasil foto dikirim" -> "Foto Terkirim"
            "completed", "selesai" -> "Selesai"
            "rejected", "ditolak" -> "Ditolak"
            "cancelled", "canceled", "dibatalkan" -> "Dibatalkan"
            "expired", "kedaluwarsa" -> "Kedaluwarsa"
            else -> if (rawStatus.isNotBlank()) rawStatus else "Menunggu"
        }

        return ClientOrder(
            id = id,
            orderCode = if (code.startsWith("#")) code else "#$code",
            photographerId = pId,
            photographerName = if (pName.isNotBlank() && pName != "null") pName else "Fotografer",
            photographerAvatar = pAvatar.takeIf { !it.isNullOrBlank() && it != "null" },
            category = if (cat.isNotBlank() && cat != "null") cat else "Sesi Pemotretan",
            eventDate = date,
            timeSlot = slot,
            location = loc,
            notes = notes,
            paymentMethod = pay,
            totalPrice = price,
            status = statusNormalized,
            rejectionReason = rawReason
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}