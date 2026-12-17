package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.ChipGroup
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

data class PortfolioItem(
    val idPortfolio: Int,
    val idProfile: Int,
    val title: String,
    val category: String,
    val description: String,
    val imageUrl: String
)

class PhotographerPortfolioActivity : AppCompatActivity() {

    companion object {
        private val BASE_API_URL = ApiClient.BASE_URL.removeSuffix("/")
        private val PORTFOLIOS_URL = "$BASE_API_URL/photographer/portfolios"
        private val PHOTOGRAPHERS_URL = "$BASE_API_URL/photographers"
    }

    private var profileId: Int = -1
    private var userName: String = "Fotografer"
    private var activeCategory: String = "Semua"
    private val allPortfolios = mutableListOf<PortfolioItem>()
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private lateinit var rvPortfolios: RecyclerView
    private lateinit var tvEmptyPortfolio: TextView
    private lateinit var adapter: PortfolioAdapter

    private val addPortfolioLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            resolveProfileSession()
            fetchPortfolios()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photographer_portfolio)

        resolveProfileSession()

        rvPortfolios = findViewById(R.id.rvPhotographerPortfolio)
        tvEmptyPortfolio = findViewById(R.id.tvEmptyPortfolio)

        adapter = PortfolioAdapter(
            items = emptyList(),
            onCardLongClick = { item -> showDeleteConfirmDialog(item) }
        )
        rvPortfolios.layoutManager = LinearLayoutManager(this)
        rvPortfolios.adapter = adapter

        if (profileId <= 0) {
            Toast.makeText(
                this,
                "Sesi profil fotografer tidak ditemukan. Silakan login ulang.",
                Toast.LENGTH_LONG
            ).show()
            updateEmptyState("Sesi profil fotografer tidak ditemukan.")
        } else {
            fetchPortfolios()
        }

        findViewById<ImageButton>(R.id.btnBackPortfolio)?.setOnClickListener {
            finish()
            overridePendingTransition(0, 0)
        }

        findViewById<Button>(R.id.btnAddPortfolio)?.setOnClickListener {
            resolveProfileSession()
            if (profileId <= 0) {
                Toast.makeText(this, "Profil fotografer tidak valid.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intentAdd = Intent(this, AddPortfolioActivity::class.java).apply {
                putExtra("EXTRA_PROFILE_ID", profileId)
                putExtra("EXTRA_USER_NAME", userName)
            }
            addPortfolioLauncher.launch(intentAdd)
            overridePendingTransition(0, 0)
        }

        findViewById<ChipGroup>(R.id.chipGroupPortfolioFilter)?.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: View.NO_ID
            activeCategory = when (checkedId) {
                R.id.chipPortPrewedding -> "Prewedding"
                R.id.chipPortWisuda -> "Wisuda"
                R.id.chipPortProduk -> "Produk"
                else -> "Semua"
            }
            applyFilter()
        }

        val bottomNav = findBottomNav()
        bottomNav?.selectedItemId = R.id.nav_fg_portfolio
        bottomNav?.setOnItemSelectedListener { item ->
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
        resolveProfileSession()
        findBottomNav()?.selectedItemId = R.id.nav_fg_portfolio
        if (profileId > 0) {
            fetchPortfolios()
        }
    }

    private fun showDeleteConfirmDialog(item: PortfolioItem) {
        val titleText = item.title.ifBlank { "Tanpa Judul" }
        AlertDialog.Builder(this)
            .setTitle("Hapus Portofolio")
            .setMessage("Hapus karya \"$titleText\" dari portofolio?")
            .setPositiveButton("Hapus") { _, _ ->
                deletePortfolioRequest(item)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun deletePortfolioRequest(item: PortfolioItem) {
        ioExecutor.execute {
            try {
                val url = URL("$PORTFOLIOS_URL/${item.idPortfolio}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Accept", "application/json")
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                conn.disconnect()

                val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
                val ok = code in 200..299 && json.optBoolean("success", true)

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (ok) {
                        Toast.makeText(this, "Portofolio berhasil dihapus", Toast.LENGTH_SHORT).show()
                        allPortfolios.removeAll { it.idPortfolio == item.idPortfolio }
                        applyFilter()
                    } else {
                        val msg = json.optString("message", "").ifBlank {
                            "Gagal menghapus portofolio ($code)"
                        }
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(
                        this,
                        "Gagal menghapus: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun resolveProfileSession() {
        val intentProfileId = intent.getIntExtra("EXTRA_PROFILE_ID", -1)
        val intentUserName = intent.getStringExtra("EXTRA_USER_NAME")

        userName = SessionManager.getUserName(this, intentUserName ?: userName)
            .takeIf { it.isNotBlank() } ?: "Fotografer"

        val currentValidId = if (profileId > 0) profileId else -1
        val candidateId = if (currentValidId > 0) currentValidId else intentProfileId
        profileId = SessionManager.getProfileId(this, candidateId)

        if (profileId > 0) {
            SessionManager.savePhotographerSession(this, profileId, userName)
        }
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

    private fun requestPortfoliosById(targetId: Int): Pair<Int, List<PortfolioItem>> {
        val url = URL("$PORTFOLIOS_URL?profile_id=$targetId")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
        }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.let {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
        }.orEmpty()
        conn.disconnect()

        if (code !in 200..299 || body.isBlank()) {
            return code to emptyList()
        }

        val root = JSONObject(body)
        val arr: JSONArray = root.optJSONArray("data") ?: JSONArray()
        val parsedList = mutableListOf<PortfolioItem>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parsedList.add(
                PortfolioItem(
                    idPortfolio = obj.optInt("id_portfolio", i + 1),
                    idProfile = obj.optInt("id_profile", targetId),
                    title = obj.optString("title", "").trim(),
                    category = obj.optString("category", "Umum").trim(),
                    description = obj.optString("description", "").trim(),
                    imageUrl = obj.optString("image_url", "").trim()
                )
            )
        }
        return code to parsedList
    }

    private fun fetchPortfolios() {
        var targetId = profileId
        if (targetId <= 0) return

        ioExecutor.execute {
            try {
                var (code, parsedList) = requestPortfoliosById(targetId)

                if (code in 200..299 && parsedList.isEmpty()) {
                    val syncedId = fetchRealPhotographerProfileId()
                    if (syncedId != null && syncedId > 0 && syncedId != targetId) {
                        targetId = syncedId
                        profileId = syncedId
                        SessionManager.savePhotographerSession(this, profileId, userName)
                        val retried = requestPortfoliosById(targetId)
                        code = retried.first
                        parsedList = retried.second
                    }
                }

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (code !in 200..299) {
                        updateEmptyState("Gagal memuat portofolio ($code).")
                        return@runOnUiThread
                    }
                    allPortfolios.clear()
                    allPortfolios.addAll(parsedList)
                    applyFilter()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    updateEmptyState("Koneksi gagal: ${e.localizedMessage}")
                }
            }
        }
    }

    private fun applyFilter() {
        val filtered = if (activeCategory.equals("Semua", ignoreCase = true)) {
            allPortfolios.toList()
        } else {
            allPortfolios.filter { item ->
                item.category.contains(activeCategory, ignoreCase = true)
            }
        }

        adapter.updateData(filtered)
        if (filtered.isEmpty()) {
            val message = if (activeCategory == "Semua") {
                "Belum ada karya portofolio. Tekan + Tambah Karya untuk menambahkan."
            } else {
                "Belum ada karya pada kategori \"$activeCategory\"."
            }
            updateEmptyState(message)
        } else {
            tvEmptyPortfolio.visibility = View.GONE
            rvPortfolios.visibility = View.VISIBLE
        }
    }

    private fun updateEmptyState(message: String) {
        tvEmptyPortfolio.text = message
        tvEmptyPortfolio.visibility = View.VISIBLE
        rvPortfolios.visibility = View.GONE
    }

    private fun findBottomNav(): BottomNavigationView? {
        val resId = resources.getIdentifier("bottomNavPortfolio", "id", packageName)
        if (resId != 0) {
            findViewById<BottomNavigationView>(resId)?.let { return it }
        }
        val fallbackId = resources.getIdentifier("bottomNavPhotographer", "id", packageName)
        return if (fallbackId != 0) findViewById(fallbackId) else null
    }

    private fun navigateToTab(targetActivity: Class<*>) {
        resolveProfileSession()
        val intentTab = Intent(this, targetActivity).apply {
            putExtra("EXTRA_PROFILE_ID", profileId)
            putExtra("EXTRA_USER_NAME", userName)
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        startActivity(intentTab)
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }

    private inner class PortfolioAdapter(
        private var items: List<PortfolioItem>,
        private val onCardLongClick: (PortfolioItem) -> Unit
    ) : RecyclerView.Adapter<PortfolioAdapter.PortfolioViewHolder>() {

        fun updateData(newItems: List<PortfolioItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PortfolioViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_photographer_portfolio, parent, false)
            return PortfolioViewHolder(view)
        }

        override fun onBindViewHolder(holder: PortfolioViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        inner class PortfolioViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val ivThumb: ImageView? = itemView.findViewById(R.id.ivPortfolioThumb)
            private val tvCategory: TextView? = itemView.findViewById(R.id.tvPortfolioCategory)
            private val tvTitle: TextView? = itemView.findViewById(R.id.tvPortfolioTitle)
            private val tvDesc: TextView? = itemView.findViewById(R.id.tvPortfolioDesc)

            fun bind(item: PortfolioItem) {
                tvTitle?.text = item.title.ifBlank { "Tanpa Judul" }
                tvCategory?.text = item.category.ifBlank { "Umum" }
                tvDesc?.text = item.description.ifBlank { "-" }

                itemView.setOnLongClickListener {
                    onCardLongClick(item)
                    true
                }

                ivThumb?.let { imageView ->
                    imageView.tag = item.imageUrl
                    imageView.setImageResource(android.R.drawable.ic_menu_gallery)
                    if (item.imageUrl.isNotBlank()) {
                        loadImageAsync(imageView, item.imageUrl)
                    }
                }
            }

            private fun loadImageAsync(targetView: ImageView, urlStr: String) {
                val normalizedUrl = normalizeImageUrl(urlStr)
                ioExecutor.execute {
                    val bitmap: Bitmap? = try {
                        val conn = (URL(normalizedUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 10000
                            readTimeout = 10000
                        }
                        val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                        conn.disconnect()
                        bmp
                    } catch (_: Exception) {
                        null
                    }

                    runOnUiThread {
                        if (targetView.tag == urlStr && bitmap != null) {
                            targetView.setImageBitmap(bitmap)
                        }
                    }
                }
            }

            private fun normalizeImageUrl(rawUrl: String?): String {
                return ApiClient.normalizeImageUrl(rawUrl)
            }
        }
    }
}
