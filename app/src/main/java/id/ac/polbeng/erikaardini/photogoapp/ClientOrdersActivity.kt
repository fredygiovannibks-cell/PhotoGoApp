package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.IOException
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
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
    private lateinit var rvOrders: RecyclerView
    private lateinit var tvEmptyOrders: TextView
    private lateinit var bottomNavClient: BottomNavigationView
    private lateinit var orderAdapter: ClientOrderAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_client_orders)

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
                if (order.status.contains("Selesai", ignoreCase = true)) {
                    Toast.makeText(this, "Fitur Ulasan untuk ${order.photographerName}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Membuka Chat dengan ${order.photographerName}...", Toast.LENGTH_SHORT).show()
                }
            },
            onAction2Click = { order ->
                if (order.status.contains("Selesai", ignoreCase = true)) {
                    Toast.makeText(this, "Mengunduh Foto Hasil Pemotretan...", Toast.LENGTH_SHORT).show()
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
            }
        )
        rvOrders.layoutManager = LinearLayoutManager(this)
        rvOrders.adapter = orderAdapter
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
        ioExecutor.execute {
            val baseUrl = ApiClient.BASE_HOST
            val endpoints = listOf(
                "${baseUrl}api/orders/${order.id}/cancel",
                "${baseUrl}api/orders/${order.id}"
            )

            val payload = JSONObject().apply {
                put("status", "Dibatalkan")
                put("cancel_reason", reason)
            }.toString()

            for (endpoint in endpoints) {
                try {
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 15000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                        setRequestProperty("Accept", "application/json")
                    }

                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(payload)
                        writer.flush()
                    }

                    val code = conn.responseCode
                    conn.disconnect()
                    android.util.Log.d("ClientOrdersActivity", "Cancel order endpoint $endpoint -> status: $code")
                    if (code in 200..299) break
                } catch (e: Exception) {
                    android.util.Log.e("ClientOrdersActivity", "Error cancelling order at $endpoint: ${e.message}", e)
                }
            }

            runOnUiThread {
                val index = allOrders.indexOfFirst {
                    (it.id > 0 && it.id == order.id) || (it.orderCode.isNotEmpty() && it.orderCode == order.orderCode)
                }

                if (index != -1) {
                    allOrders[index] = allOrders[index].copy(status = "Dibatalkan")
                } else {
                    allOrders.add(order.copy(status = "Dibatalkan"))
                }

                saveAllOrdersToCache()
                applyFilter()

                val codeLabel = order.orderCode.ifBlank { "#PG-${1000 + (order.id % 9000)}" }
                Toast.makeText(this, "Pesanan $codeLabel berhasil dibatalkan.", Toast.LENGTH_LONG).show()
            }
        }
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

        // 1. Read locally saved orders from SharedPreferences (created by client during checkout)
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

        // 2. Read new order from Intent Extra if passed
        val newOrderJsonStr = intent.getStringExtra("EXTRA_NEW_ORDER_JSON")
        if (!newOrderJsonStr.isNullOrBlank()) {
            try {
                val obj = JSONObject(newOrderJsonStr)
                val newOrder = parseOrderJsonObject(obj)
                if (allOrders.none { it.orderCode == newOrder.orderCode }) {
                    allOrders.add(0, newOrder)
                }
            } catch (_: Exception) {
            }
        }

        applyFilter()

        // 3. Fetch real orders from GET api/orders backend
        fetchOrdersFromApi()
    }

    private fun fetchOrdersFromApi() {
        ioExecutor.execute {
            val queryParam = if (clientUserId > 0) "?id_user=$clientUserId&user_id=$clientUserId&client_id=$clientUserId" else ""
            val baseUrl = ApiClient.BASE_URL.removeSuffix("/")
            val endpoints = listOf(
                "$baseUrl/bookings$queryParam",
                "$baseUrl/orders$queryParam"
            )

            for (endpoint in endpoints) {
                try {
                    val url = URL(endpoint)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15000
                        readTimeout = 15000
                        setRequestProperty("Accept", "application/json")
                    }

                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.let {
                        BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                    }.orEmpty()
                    conn.disconnect()

                    android.util.Log.d("ClientOrdersActivity", "Fetch orders $endpoint -> status: $code, body length: ${body.length}")

                    if (code in 200..299 && body.isNotBlank()) {
                        val root = JSONObject(body)
                        val dataArray = root.optJSONArray("data") ?: root.optJSONArray("bookings") ?: root.optJSONArray("orders") ?: JSONArray()
                        val fetchedList = mutableListOf<ClientOrder>()

                        for (i in 0 until dataArray.length()) {
                            val obj = dataArray.optJSONObject(i) ?: continue
                            fetchedList.add(parseOrderJsonObject(obj))
                        }

                        if (fetchedList.isNotEmpty()) {
                            runOnUiThread {
                                if (isFinishing || isDestroyed) return@runOnUiThread
                                fetchedList.forEach { fetched ->
                                    val localIdx = allOrders.indexOfFirst { it.orderCode == fetched.orderCode || (it.id > 0 && it.id == fetched.id) }
                                    if (localIdx == -1) {
                                        allOrders.add(fetched)
                                    } else if (allOrders[localIdx].status != fetched.status && allOrders[localIdx].status == "Dibatalkan") {
                                        // Keep local cancellation state if client just cancelled locally
                                    } else {
                                        allOrders[localIdx] = fetched
                                    }
                                }
                                applyFilter()
                            }
                            break
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ClientOrdersActivity", "Error fetching orders from $endpoint: ${e.message}", e)
                }
            }
        }
    }

    private fun applyFilter() {
        val filtered = when (currentFilterTab) {
            "Selesai" -> allOrders.filter { it.status.contains("Selesai", ignoreCase = true) }
            "Dijadwalkan" -> allOrders.filter {
                it.status.contains("Jadwal", ignoreCase = true) || it.status.contains("Konfirmasi", ignoreCase = true)
            }
            else -> allOrders.filter {
                !it.status.contains("Selesai", ignoreCase = true) && !it.status.contains("Dibatalkan", ignoreCase = true)
            }
        }

        // Update tab counts
        val pendingCount = allOrders.count {
            !it.status.contains("Selesai", ignoreCase = true) &&
                    !it.status.contains("Dibatalkan", ignoreCase = true) &&
                    !it.status.contains("Jadwal", ignoreCase = true) &&
                    !it.status.contains("Konfirmasi", ignoreCase = true)
        }
        val scheduledCount = allOrders.count { it.status.contains("Jadwal", ignoreCase = true) || it.status.contains("Konfirmasi", ignoreCase = true) }
        val completedCount = allOrders.count { it.status.contains("Selesai", ignoreCase = true) }

        btnTabPending.text = "Menunggu ($pendingCount)"
        btnTabScheduled.text = "Dijadwalkan ($scheduledCount)"
        btnTabCompleted.text = "Selesai ($completedCount)"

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

        val statusNormalized = when (rawStatus.lowercase(Locale.ROOT)) {
            "pending" -> "Menunggu"
            "confirmed", "terkonfirmasi", "dijadwalkan" -> "Dijadwalkan"
            "completed", "selesai" -> "Selesai"
            "cancelled", "canceled", "dibatalkan" -> "Dibatalkan"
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
            status = statusNormalized
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}
