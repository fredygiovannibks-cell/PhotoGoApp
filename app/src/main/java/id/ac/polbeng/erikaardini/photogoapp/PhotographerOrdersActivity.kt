package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

class PhotographerOrdersActivity : AppCompatActivity() {

    companion object {
        private val BASE_URL = ApiClient.BASE_URL.removeSuffix("/")
    }

    private lateinit var rvOrders: RecyclerView
    private lateinit var tvEmptyOrders: TextView
    private lateinit var chipGroupFilter: ChipGroup
    private lateinit var adapter: OrdersAdapter

    private var profileId: Int = 1
    private var userName: String = "Fotografer"
    private var currentFilter: String = "all"
    private val allOrders = mutableListOf<JSONObject>()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photographer_orders)

        val intentName = intent.getStringExtra("EXTRA_USER_NAME")
        val intentProfileId = intent.getIntExtra("EXTRA_PROFILE_ID", -1)

        userName = SessionManager.getUserName(this, intentName).takeIf { it.isNotBlank() } ?: "Fotografer"
        profileId = SessionManager.getProfileId(this, intentProfileId).takeIf { it > 0 } ?: 1
        SessionManager.savePhotographerSession(this, profileId, userName)

        val btnBack = findViewById<ImageButton>(R.id.btnBackOrders)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavOrders)
        chipGroupFilter = findViewById(R.id.chipGroupOrderFilter)
        rvOrders = findViewById(R.id.rvPhotographerOrders)
        tvEmptyOrders = findViewById(R.id.tvEmptyOrders)

        adapter = OrdersAdapter(emptyList()) { order ->
            val intentDetail = Intent(this, AgendaDetailActivity::class.java).apply {
                putExtra("EXTRA_BOOKING_ID", order.optInt("id_booking", order.optInt("id", -1)))
                putExtra("EXTRA_CLIENT_NAME", order.optString("client_name", "Klien"))
                putExtra("EXTRA_PACKAGE_NAME", order.optString("package_name", "Sesi Pemotretan"))
                putExtra("EXTRA_BOOKING_DATE", order.optString("booking_date", "-"))
                putExtra("EXTRA_EVENT_TIME", order.optString("event_time", "-"))
                putExtra("EXTRA_LOCATION", order.optString("location", "-"))
                putExtra("EXTRA_NOTES", order.optString("notes", "Tidak ada catatan khusus"))
                putExtra("EXTRA_TOTAL_PRICE", order.optDouble("total_price", 0.0))
                putExtra("EXTRA_STATUS", order.optString("status", "confirmed"))
            }
            startActivityNoAnim(intentDetail)
        }

        rvOrders.layoutManager = LinearLayoutManager(this)
        rvOrders.adapter = adapter

        btnBack.setOnClickListener {
            finish()
            overridePendingTransition(0, 0)
        }

        chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            currentFilter = when (checkedIds.firstOrNull()) {
                R.id.chipFilterConfirmed -> "confirmed"
                R.id.chipFilterPending -> "pending"
                R.id.chipFilterCompleted -> "completed"
                else -> "all"
            }
            applyFilter()
        }

        bottomNav.selectedItemId = R.id.nav_fg_orders
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_fg_dashboard -> {
                    navigateToTab(PhotographerDashboardActivity::class.java)
                    true
                }
                R.id.nav_fg_orders -> {
                    fetchOrders()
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

        fetchOrders()
    }

    override fun onResume() {
        super.onResume()
        overridePendingTransition(0, 0)
        userName = SessionManager.getUserName(this, userName).takeIf { it.isNotBlank() } ?: "Fotografer"
        profileId = SessionManager.getProfileId(this, profileId).takeIf { it > 0 } ?: 1
        findViewById<BottomNavigationView>(R.id.bottomNavOrders)?.selectedItemId = R.id.nav_fg_orders
        fetchOrders()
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

    private fun fetchOrders() {
        val url = "$BASE_URL/photographer/dashboard"
        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .get()
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    allOrders.clear()
                    applyFilter()
                    Toast.makeText(
                        this@PhotographerOrdersActivity,
                        "Gagal memuat pesanan: ${e.localizedMessage ?: e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val body = response.use { it.body?.string().orEmpty() }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (!isSuccessful) {
                        allOrders.clear()
                        applyFilter()
                        val msg = if (code == 401) {
                            "Sesi login berakhir (401 Unauthenticated). Silakan login kembali."
                        } else {
                            ApiClient.parseError(body)
                        }
                        Toast.makeText(this@PhotographerOrdersActivity, msg, Toast.LENGTH_SHORT).show()
                        return@runOnUiThread
                    }

                    try {
                        val root = JSONObject(body)
                        val payload = root.optJSONObject("data") ?: root
                        val combined = mutableListOf<JSONObject>()
                        appendArray(payload.optJSONArray("upcoming_sessions"), "confirmed", combined)
                        appendArray(payload.optJSONArray("pending_requests"), "pending", combined)
                        appendArray(payload.optJSONArray("completed_sessions"), "completed", combined)

                        allOrders.clear()
                        allOrders.addAll(combined)
                        applyFilter()
                    } catch (_: Exception) {
                        allOrders.clear()
                        applyFilter()
                        Toast.makeText(this@PhotographerOrdersActivity, "Gagal memproses data pesanan", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    private fun appendArray(array: JSONArray?, defaultStatus: String, target: MutableList<JSONObject>) {
        if (array == null) return
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val rawStatus = item.optString("status", "").trim().lowercase(Locale.ROOT)
            val normalizedStatus = when {
                rawStatus.isBlank() -> defaultStatus
                rawStatus == "pending_payment" || rawStatus == "menunggu" -> "pending"
                rawStatus == "terkonfirmasi" || rawStatus == "in_progress" || rawStatus == "delivered" -> "confirmed"
                rawStatus == "selesai" -> "completed"
                else -> rawStatus
            }
            item.put("status", normalizedStatus)
            target.add(item)
        }
    }

    private fun applyFilter() {
        val activeFilter = when (chipGroupFilter.checkedChipId) {
            R.id.chipFilterConfirmed -> "confirmed"
            R.id.chipFilterPending -> "pending"
            R.id.chipFilterCompleted -> "completed"
            else -> currentFilter
        }
        currentFilter = activeFilter

        val filtered = if (activeFilter == "all") {
            allOrders
        } else {
            allOrders.filter {
                it.optString("status", "").trim().equals(activeFilter, ignoreCase = true)
            }
        }

        adapter.updateData(filtered)
        if (filtered.isEmpty()) {
            rvOrders.visibility = View.GONE
            tvEmptyOrders.visibility = View.VISIBLE
        } else {
            rvOrders.visibility = View.VISIBLE
            tvEmptyOrders.visibility = View.GONE
        }
    }

    private class OrdersAdapter(
        private var items: List<JSONObject>,
        private val onDetailClick: (JSONObject) -> Unit
    ) : RecyclerView.Adapter<OrdersAdapter.OrderViewHolder>() {

        fun updateData(newItems: List<JSONObject>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrderViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_photographer_order, parent, false)
            return OrderViewHolder(view)
        }

        override fun onBindViewHolder(holder: OrderViewHolder, position: Int) {
            holder.bind(items[position], onDetailClick)
        }

        override fun getItemCount(): Int = items.size

        class OrderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvSchedule: TextView = itemView.findViewById(R.id.tvItemOrderSchedule)
            private val tvStatus: TextView = itemView.findViewById(R.id.tvItemOrderStatus)
            private val tvTitle: TextView = itemView.findViewById(R.id.tvItemOrderTitle)
            private val tvClient: TextView = itemView.findViewById(R.id.tvItemOrderClient)
            private val tvLocation: TextView = itemView.findViewById(R.id.tvItemOrderLocation)
            private val btnDetail: MaterialButton = itemView.findViewById(R.id.btnItemOrderDetail)

            fun bind(item: JSONObject, onDetailClick: (JSONObject) -> Unit) {
                val time = item.optString("event_time", item.optString("time_slot", "-"))
                val date = item.optString("booking_date", item.optString("event_date", "-"))
                val status = item.optString("status", "confirmed").lowercase(Locale.ROOT)
                val title = item.optString("package_name", item.optString("category", "Sesi Pemotretan"))
                val client = item.optString("client_name", item.optString("user_name", "Klien"))
                val location = item.optString("location", "-")

                tvSchedule.text = "$time • $date"
                tvTitle.text = title
                tvClient.text = "Klien: $client"
                tvLocation.text = if (location.isNotBlank()) "📍 $location" else "-"

                when (status) {
                    "pending", "pending_payment" -> {
                        tvStatus.text = "Menunggu"
                        tvStatus.setBackgroundColor(0xFFFEF3C7.toInt())
                        tvStatus.setTextColor(0xFF92400E.toInt())
                    }
                    "completed" -> {
                        tvStatus.text = "Selesai"
                        tvStatus.setBackgroundColor(0xFFE0E7FF.toInt())
                        tvStatus.setTextColor(0xFF1E3A8A.toInt())
                    }
                    else -> {
                        tvStatus.text = "Terkonfirmasi"
                        tvStatus.setBackgroundColor(0xFFDCFCE7.toInt())
                        tvStatus.setTextColor(0xFF15803D.toInt())
                    }
                }

                btnDetail.setOnClickListener { onDetailClick(item) }
            }
        }
    }
}