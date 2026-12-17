package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.Executors

class PhotographerDashboardActivity : AppCompatActivity() {

    companion object {
        private val BASE_URL = ApiClient.BASE_URL.removeSuffix("/")
    }

    private lateinit var tvRevenue: TextView
    private lateinit var tvRevenueDelta: TextView
    private lateinit var tvSessionsToday: TextView
    private lateinit var tvSessionsSubtitle: TextView
    private lateinit var tvActiveBalance: TextView
    private lateinit var tvRating: TextView
    private lateinit var tvRatingCount: TextView

    private lateinit var cardUpcomingSession: MaterialCardView
    private lateinit var tvEmptyUpcoming: TextView
    private lateinit var tvUpcomingTime: TextView
    private lateinit var tvUpcomingRelativeTime: TextView
    private lateinit var tvUpcomingTitle: TextView
    private lateinit var tvUpcomingSubtitle: TextView
    private lateinit var tvUpcomingLocation: TextView
    private lateinit var btnAgendaDetail: MaterialButton

    private lateinit var cardNewRequest: MaterialCardView
    private lateinit var tvEmptyRequest: TextView
    private lateinit var tvRequestTitle: TextView
    private lateinit var tvRequestSubtitle: TextView
    private lateinit var tvRequestPrice: TextView

    private var activePendingBookingId: Int? = null
    private var activePendingBookingObj: JSONObject? = null
    private var activeUpcomingBookingObj: JSONObject? = null
    private var profileId: Int = 1
    private var userName: String = "Fotografer"
    private val ioExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photographer_dashboard)

        val intentName = intent.getStringExtra("EXTRA_USER_NAME")
        val intentProfileId = intent.getIntExtra("EXTRA_PROFILE_ID", -1)

        userName = SessionManager.getUserName(this, intentName).takeIf { it.isNotBlank() } ?: "Fotografer"
        profileId = SessionManager.getProfileId(this, intentProfileId).takeIf { it > 0 } ?: 1
        SessionManager.savePhotographerSession(this, profileId, userName)

        val tvPhotographerName = findViewById<TextView>(R.id.tvPhotographerName)
        val tvPhotographerBadge = findViewById<TextView>(R.id.tvPhotographerBadge)
        val tvOnlineStatus = findViewById<TextView>(R.id.tvOnlineStatus)
        val switchAcceptOrders = findViewById<MaterialSwitch>(R.id.switchAcceptOrders)
        val btnAcceptOrder = findViewById<MaterialButton>(R.id.btnAcceptOrder)
        val btnRejectOrder = findViewById<MaterialButton>(R.id.btnRejectOrder)
        val tvSeeAllUpcoming = findViewById<TextView>(R.id.tvSeeAllUpcoming)
        val bottomNavPhotographer = findViewById<BottomNavigationView>(R.id.bottomNavPhotographer)

        tvRevenue = findViewById(R.id.tvRevenue)
        tvRevenueDelta = findViewById(R.id.tvRevenueDelta)
        tvSessionsToday = findViewById(R.id.tvSessionsToday)
        tvSessionsSubtitle = findViewById(R.id.tvSessionsSubtitle)
        tvActiveBalance = findViewById(R.id.tvActiveBalance)
        tvRating = findViewById(R.id.tvRating)
        tvRatingCount = findViewById(R.id.tvRatingCount)

        cardUpcomingSession = findViewById(R.id.cardUpcomingSession)
        tvEmptyUpcoming = findViewById(R.id.tvEmptyUpcoming)
        tvUpcomingTime = findViewById(R.id.tvUpcomingTime)
        tvUpcomingRelativeTime = findViewById(R.id.tvUpcomingRelativeTime)
        tvUpcomingTitle = findViewById(R.id.tvUpcomingTitle)
        tvUpcomingSubtitle = findViewById(R.id.tvUpcomingSubtitle)
        tvUpcomingLocation = findViewById(R.id.tvUpcomingLocation)
        btnAgendaDetail = findViewById(R.id.btnAgendaDetail)

        cardNewRequest = findViewById(R.id.cardNewRequest)
        tvEmptyRequest = findViewById(R.id.tvEmptyRequest)
        tvRequestTitle = findViewById(R.id.tvRequestTitle)
        tvRequestSubtitle = findViewById(R.id.tvRequestSubtitle)
        tvRequestPrice = findViewById(R.id.tvRequestPrice)

        tvPhotographerName.text = userName
        tvPhotographerBadge.text = userName.take(2).uppercase()

        applyEmptyDashboardState()
        fetchDashboardData()

        switchAcceptOrders.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                tvOnlineStatus.text = "• Online & Menerima Booking"
                tvOnlineStatus.setTextColor(0xFF15803D.toInt())
            } else {
                tvOnlineStatus.text = "• Offline (Tidak Menerima Booking)"
                tvOnlineStatus.setTextColor(0xFFB91C1C.toInt())
            }
        }

        btnAcceptOrder.setOnClickListener {
            val bookingId = activePendingBookingId
            val bookingObj = activePendingBookingObj
            if (bookingId == null || bookingObj == null) {
                Toast.makeText(this, "Belum ada permintaan booking baru", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            updateBookingStatus(
                bookingId = bookingId,
                newStatus = "confirmed",
                reason = null,
                onSuccess = { showAcceptedBookingDialog(bookingObj) }
            )
        }

        btnRejectOrder.setOnClickListener {
            val bookingId = activePendingBookingId
            val bookingObj = activePendingBookingObj
            if (bookingId == null || bookingObj == null) {
                Toast.makeText(this, "Belum ada permintaan booking baru", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            showRejectBookingDialog(bookingId, bookingObj)
        }

        tvSeeAllUpcoming.setOnClickListener {
            navigateToTab(PhotographerOrdersActivity::class.java)
        }

        btnAgendaDetail.setOnClickListener {
            val upcoming = activeUpcomingBookingObj ?: return@setOnClickListener
            val intentDetail = Intent(this, AgendaDetailActivity::class.java).apply {
                putExtra("EXTRA_BOOKING_ID", upcoming.optInt("id_booking", upcoming.optInt("id", -1)))
                putExtra("EXTRA_CLIENT_NAME", upcoming.optString("client_name", "Klien"))
                putExtra("EXTRA_PACKAGE_NAME", upcoming.optString("package_name", "Sesi Pemotretan"))
                putExtra("EXTRA_BOOKING_DATE", upcoming.optString("booking_date", "-"))
                putExtra("EXTRA_EVENT_TIME", upcoming.optString("event_time", "-"))
                putExtra("EXTRA_LOCATION", upcoming.optString("location", "-"))
                putExtra("EXTRA_NOTES", upcoming.optString("notes", "Tidak ada catatan khusus"))
                putExtra("EXTRA_TOTAL_PRICE", upcoming.optDouble("total_price", 0.0))
                putExtra("EXTRA_STATUS", upcoming.optString("status", "confirmed"))
            }
            startActivityNoAnim(intentDetail)
        }

        bottomNavPhotographer.selectedItemId = R.id.nav_fg_dashboard
        bottomNavPhotographer.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_fg_dashboard -> {
                    fetchDashboardData()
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
                R.id.nav_fg_profile -> {
                    navigateToTab(PhotographerProfileActivity::class.java)
                    true
                }
                else -> false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        overridePendingTransition(0, 0)
        userName = SessionManager.getUserName(this, userName).takeIf { it.isNotBlank() } ?: "Fotografer"
        profileId = SessionManager.getProfileId(this, profileId).takeIf { it > 0 } ?: 1
        findViewById<TextView>(R.id.tvPhotographerName)?.text = userName
        findViewById<TextView>(R.id.tvPhotographerBadge)?.text = userName.take(2).uppercase()
        findViewById<BottomNavigationView>(R.id.bottomNavPhotographer)?.selectedItemId = R.id.nav_fg_dashboard
        fetchDashboardData()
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

    private fun showAcceptedBookingDialog(booking: JSONObject) {
        val clientName = booking.optString("client_name", "Klien")
        val packageName = booking.optString("package_name", "Sesi Foto")
        val date = booking.optString("booking_date", "")
        val time = booking.optString("event_time", "")
        val priceText = formatRupiah(booking.optDouble("total_price", 0.0))

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 20)
        }

        val tvBadge = TextView(this).apply {
            text = "✓"
            textSize = 24f
            setTextColor(Color.parseColor("#15803D"))
            setPadding(0, 0, 0, 8)
        }

        val tvTitle = TextView(this).apply {
            text = "Pesanan Berhasil Diterima!"
            textSize = 18f
            setTextColor(Color.parseColor("#111827"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val tvDesc = TextView(this).apply {
            text = "Jadwal pemotretan dengan $clientName ($packageName • $date $time) telah ditambahkan ke Agenda Sesi Mendatang Anda."
            textSize = 13f
            setTextColor(Color.parseColor("#4B5563"))
            setPadding(0, 12, 0, 16)
        }

        val tvPriceBox = TextView(this).apply {
            text = "Estimasi Penghasilan Bersih: $priceText"
            textSize = 13f
            setTextColor(Color.parseColor("#1E3A8A"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setBackgroundColor(Color.parseColor("#EFF6FF"))
            setPadding(28, 20, 28, 20)
        }

        container.addView(tvBadge)
        container.addView(tvTitle)
        container.addView(tvDesc)
        container.addView(tvPriceBox)

        AlertDialog.Builder(this)
            .setView(container)
            .setCancelable(false)
            .setPositiveButton("Lihat Agenda Sesi") { dialog, _ ->
                dialog.dismiss()
                fetchDashboardData()
            }
            .show()
    }

    private fun showRejectBookingDialog(bookingId: Int, booking: JSONObject) {
        val clientName = booking.optString("client_name", "Klien")
        val packageName = booking.optString("package_name", "Sesi Foto")
        val date = booking.optString("booking_date", "")
        val time = booking.optString("event_time", "")

        val reasons = arrayOf(
            "Jadwal sudah penuh",
            "Lokasi di luar jangkauan",
            "Lainnya"
        )
        var selectedIndex = 0

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 12)
        }

        val tvWarn = TextView(this).apply {
            text = "!"
            textSize = 24f
            setTextColor(Color.parseColor("#DC2626"))
            setPadding(0, 0, 0, 8)
        }

        val tvTitle = TextView(this).apply {
            text = "Tolak Permintaan Pesanan?"
            textSize = 18f
            setTextColor(Color.parseColor("#111827"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val tvDesc = TextView(this).apply {
            text = "Anda akan menolak permintaan foto dari $clientName ($packageName • $date $time). Pilih alasan penolakan singkat:"
            textSize = 13f
            setTextColor(Color.parseColor("#4B5563"))
            setPadding(0, 10, 0, 12)
        }

        container.addView(tvWarn)
        container.addView(tvTitle)
        container.addView(tvDesc)

        val dialog = AlertDialog.Builder(this)
            .setView(container)
            .setSingleChoiceItems(reasons, 0) { _, which ->
                selectedIndex = which
            }
            .setNegativeButton("Batal") { d, _ ->
                d.dismiss()
            }
            .setPositiveButton("Ya, Tolak Pesanan") { d, _ ->
                val chosenReason = reasons[selectedIndex]
                d.dismiss()
                updateBookingStatus(
                    bookingId = bookingId,
                    newStatus = "cancelled",
                    reason = chosenReason,
                    onSuccess = {
                        Toast.makeText(
                            this,
                            "Pesanan ditolak ($chosenReason)",
                            Toast.LENGTH_SHORT
                        ).show()
                        fetchDashboardData()
                    }
                )
            }
            .create()

        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#DC2626"))
        }
    }

    private fun fetchDashboardData() {
        ioExecutor.execute {
            try {
                val url = URL("$BASE_URL/photographer/dashboard?profile_id=$profileId&id_profile=$profileId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/json")
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = readStream(stream)
                conn.disconnect()

                val json = JSONObject(body)
                if (code in 200..299 && json.optBoolean("success", false)) {
                    runOnUiThread {
                        renderDashboard(json)
                    }
                } else {
                    val msg = json.optString("message", "Gagal memuat dashboard (HTTP $code)")
                    runOnUiThread {
                        applyEmptyDashboardState()
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    applyEmptyDashboardState()
                    Toast.makeText(this, "Koneksi API gagal: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateBookingStatus(
        bookingId: Int,
        newStatus: String,
        reason: String?,
        onSuccess: () -> Unit
    ) {
        ioExecutor.execute {
            val endpoints = listOf(
                "$BASE_URL/photographer/bookings/$bookingId/status",
                "$BASE_URL/bookings/$bookingId/status",
                "$BASE_URL/orders/$bookingId/status"
            )

            val payload = JSONObject().apply {
                put("status", newStatus)
                if (!reason.isNullOrBlank()) {
                    put("rejection_reason", reason)
                }
            }.toString()

            var lastCode = -1
            var lastMsg = ""
            var success = false

            for (endpoint in endpoints) {
                try {
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "PATCH"
                        doOutput = true
                        connectTimeout = 8000
                        readTimeout = 8000
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("Accept", "application/json")
                    }

                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(payload)
                        writer.flush()
                    }

                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = readStream(stream)
                    conn.disconnect()

                    lastCode = code
                    val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                    lastMsg = json.optString("message", "")

                    if (code in 200..299 && (json.optBoolean("success", false) || json.length() > 0)) {
                        success = true
                        break
                    } else if (code != 404) {
                        break
                    }
                } catch (e: Exception) {
                    lastMsg = e.localizedMessage.orEmpty()
                }
            }

            runOnUiThread {
                if (success) {
                    onSuccess()
                } else {
                    val msg = if (lastMsg.isNotBlank()) lastMsg else "Gagal memperbarui status (HTTP $lastCode)"
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun renderDashboard(json: JSONObject) {
        val metrics = json.optJSONObject("metrics")
        val rawRevenue = metrics?.optDouble("revenue", 0.0) ?: 0.0
        val rawBalance = metrics?.optDouble("active_balance", rawRevenue) ?: rawRevenue
        val rawReviewCount = metrics?.optInt("review_count", 0) ?: 0
        val hasRating = metrics != null && !metrics.isNull("rating")
        val rawRating = if (hasRating) metrics.optDouble("rating", 0.0) else null

        val pendingArray = json.optJSONArray("pending_requests") ?: JSONArray()
        val upcomingArray = json.optJSONArray("upcoming_sessions") ?: JSONArray()

        val pendingList = mutableListOf<JSONObject>()
        for (i in 0 until pendingArray.length()) {
            pendingArray.optJSONObject(i)?.let { pendingList.add(it) }
        }

        val upcomingList = mutableListOf<JSONObject>()
        for (i in 0 until upcomingArray.length()) {
            upcomingArray.optJSONObject(i)?.let { upcomingList.add(it) }
        }

        // Metrics Revenue & Balance
        if (rawRevenue > 0.0) {
            tvRevenue.text = formatRupiah(rawRevenue)
            tvRevenueDelta.text = "Total pendapatan"
        } else {
            tvRevenue.text = "-"
            tvRevenueDelta.text = "Belum ada transaksi"
        }

        if (rawBalance > 0.0) {
            tvActiveBalance.text = formatRupiah(rawBalance)
        } else {
            tvActiveBalance.text = "-"
        }

        val totalSessions = upcomingList.size
        if (totalSessions > 0) {
            tvSessionsToday.text = "$totalSessions Sesi"
            tvSessionsSubtitle.text = "Terjadwal mendatang"
        } else {
            tvSessionsToday.text = "-"
            tvSessionsSubtitle.text = "Belum ada jadwal"
        }

        if (rawRating != null && rawRating > 0.0) {
            tvRating.text = String.format(Locale.getDefault(), "%.1f", rawRating)
            tvRatingCount.text = "$rawReviewCount ulasan"
        } else {
            tvRating.text = "4.9"
            tvRatingCount.text = "$rawReviewCount ulasan"
        }

        // Card New Request (Permintaan Booking Baru)
        val firstPending = pendingList.firstOrNull()
        if (firstPending != null) {
            val bookingId = firstPending.optInt("id_booking", firstPending.optInt("id", firstPending.optInt("id_order", -1)))
            activePendingBookingId = if (bookingId > 0) bookingId else null
            activePendingBookingObj = firstPending

            val clientName = firstPending.optString("client_name", firstPending.optString("user_name", "Klien"))
            val packageName = firstPending.optString("package_name", firstPending.optString("category", "Sesi Foto"))
            val date = firstPending.optString("booking_date", firstPending.optString("event_date", ""))
            val time = firstPending.optString("event_time", firstPending.optString("time_slot", ""))
            val priceVal = firstPending.optDouble("total_price", firstPending.optDouble("price", 0.0))

            tvRequestTitle.text = clientName
            tvRequestSubtitle.text = "$packageName • $date $time".trim()
            tvRequestPrice.text = if (priceVal > 0) formatRupiah(priceVal) else "Rp 350.000"

            cardNewRequest.visibility = View.VISIBLE
            tvEmptyRequest.visibility = View.GONE
        } else {
            activePendingBookingId = null
            activePendingBookingObj = null
            cardNewRequest.visibility = View.GONE
            tvEmptyRequest.visibility = View.VISIBLE
        }

        // Card Upcoming Session (Agenda Pemotretan Mendatang)
        val firstUpcoming = upcomingList.firstOrNull()
        if (firstUpcoming != null) {
            activeUpcomingBookingObj = firstUpcoming

            val clientName = firstUpcoming.optString("client_name", firstUpcoming.optString("user_name", "Klien"))
            val packageName = firstUpcoming.optString("package_name", firstUpcoming.optString("category", "Sesi Foto"))
            val date = firstUpcoming.optString("booking_date", firstUpcoming.optString("event_date", ""))
            val time = firstUpcoming.optString("event_time", firstUpcoming.optString("time_slot", ""))
            val location = firstUpcoming.optString("location", "")

            tvUpcomingTime.text = time.ifBlank { "-" }
            tvUpcomingRelativeTime.text = date
            tvUpcomingTitle.text = packageName
            tvUpcomingSubtitle.text = "Klien: $clientName"
            tvUpcomingLocation.text = if (location.isNotBlank()) "📍 $location" else ""

            cardUpcomingSession.visibility = View.VISIBLE
            tvEmptyUpcoming.visibility = View.GONE
        } else {
            activeUpcomingBookingObj = null
            cardUpcomingSession.visibility = View.GONE
            tvEmptyUpcoming.visibility = View.VISIBLE
        }
    }

    private fun applyEmptyDashboardState() {
        tvRevenue.text = "-"
        tvRevenueDelta.text = "Belum ada transaksi"

        tvSessionsToday.text = "-"
        tvSessionsSubtitle.text = "Belum ada jadwal"

        tvActiveBalance.text = "-"

        tvRating.text = "-"
        tvRatingCount.text = "Belum ada ulasan"

        tvUpcomingTime.text = ""
        tvUpcomingRelativeTime.text = ""
        tvUpcomingTitle.text = ""
        tvUpcomingSubtitle.text = ""
        tvUpcomingLocation.text = ""
        cardUpcomingSession.visibility = View.GONE
        tvEmptyUpcoming.visibility = View.VISIBLE

        tvRequestTitle.text = ""
        tvRequestSubtitle.text = ""
        tvRequestPrice.text = ""
        cardNewRequest.visibility = View.GONE
        tvEmptyRequest.visibility = View.VISIBLE
    }

    private fun formatRupiah(amount: Double): String {
        val formatter = NumberFormat.getCurrencyInstance(Locale("id", "ID"))
        formatter.maximumFractionDigits = 0
        return formatter.format(amount)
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
