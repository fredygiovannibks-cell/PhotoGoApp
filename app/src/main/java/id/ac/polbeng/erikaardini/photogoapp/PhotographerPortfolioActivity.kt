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
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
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

        ApiClient.init(applicationContext)
        resolveProfileSession()

        rvPortfolios = findViewById(R.id.rvPhotographerPortfolio)
        tvEmptyPortfolio = findViewById(R.id.tvEmptyPortfolio)

        adapter = PortfolioAdapter(
            items = emptyList(),
            onCardLongClick = { item -> showDeleteConfirmDialog(item) }
        )
        rvPortfolios.layoutManager = LinearLayoutManager(this)
        rvPortfolios.adapter = adapter

        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(
                this,
                "Sesi login tidak ditemukan. Silakan login kembali.",
                Toast.LENGTH_LONG
            ).show()
            updateEmptyState("Sesi login tidak ditemukan. Silakan login kembali.")
        }

        findViewById<ImageButton>(R.id.btnBackPortfolio)?.setOnClickListener {
            finish()
            overridePendingTransition(0, 0)
        }

        findViewById<Button>(R.id.btnAddPortfolio)?.setOnClickListener {
            resolveProfileSession()
            val currentToken = SessionManager.getAuthToken(this)
            if (currentToken.isNullOrBlank()) {
                Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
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
        fetchPortfolios()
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
        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Sesi login tidak ditemukan. Silakan login kembali.", Toast.LENGTH_LONG).show()
            return
        }
        val url = "${ApiClient.BASE_URL}photographer/portfolios/${item.idPortfolio}"

        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .delete()
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this@PhotographerPortfolioActivity, "Gagal menghapus: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }
                android.util.Log.d("PhotographerPortfolio", "DELETE portfolio status: $code, body: $bodyStr")

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (isSuccessful) {
                        Toast.makeText(this@PhotographerPortfolioActivity, "Portofolio berhasil dihapus", Toast.LENGTH_SHORT).show()
                        allPortfolios.removeAll { it.idPortfolio == item.idPortfolio }
                        applyFilter()
                    } else if (code == 401) {
                        Toast.makeText(
                            this@PhotographerPortfolioActivity,
                            "Sesi login berakhir (401 Unauthenticated). Silakan login kembali.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        val msg = ApiClient.parseError(bodyStr)
                        Toast.makeText(this@PhotographerPortfolioActivity, "Gagal menghapus (HTTP $code): $msg", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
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

    private fun fetchPortfolios() {
        val token = SessionManager.getAuthToken(this)
        if (token.isNullOrBlank()) {
            updateEmptyState("Sesi login tidak ditemukan. Silakan login kembali.")
            return
        }
        val url = "${ApiClient.BASE_URL}photographer/portfolios"

        val request = ApiClient.authenticatedRequestBuilder(this, url)
            .get()
            .build()

        ApiClient.okHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    updateEmptyState("Gagal memuat portofolio: ${e.localizedMessage ?: e.message}")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val isSuccessful = response.isSuccessful
                val bodyStr = response.use { it.body?.string().orEmpty() }
                android.util.Log.d("PhotographerPortfolio", "GET portfolios status: $code, body: $bodyStr")

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (!isSuccessful) {
                        val msg = if (code == 401) {
                            "Sesi login tidak valid atau telah berakhir (401 Unauthenticated). Silakan login kembali."
                        } else {
                            "Gagal memuat portofolio (HTTP $code): ${ApiClient.parseError(bodyStr)}"
                        }
                        updateEmptyState(msg)
                        return@runOnUiThread
                    }

                    try {
                        val root = JSONObject(bodyStr)
                        val arr = when {
                            root.optJSONArray("data") != null -> root.optJSONArray("data")
                            root.optJSONObject("data")?.optJSONArray("data") != null -> root.optJSONObject("data")?.optJSONArray("data")
                            root.optJSONArray("portfolios") != null -> root.optJSONArray("portfolios")
                            else -> JSONArray()
                        } ?: JSONArray()
                        val parsedList = mutableListOf<PortfolioItem>()

                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            android.util.Log.d("PhotographerPortfolio", "Portfolio item[$i] JSON: $obj")

                            val rawDesc = when {
                                obj.has("description") && !obj.isNull("description") -> obj.optString("description", "")
                                obj.has("deskripsi") && !obj.isNull("deskripsi") -> obj.optString("deskripsi", "")
                                obj.has("caption") && !obj.isNull("caption") -> obj.optString("caption", "")
                                obj.has("notes") && !obj.isNull("notes") -> obj.optString("notes", "")
                                else -> ""
                            }

                            parsedList.add(
                                PortfolioItem(
                                    idPortfolio = obj.optInt("id", obj.optInt("id_portfolio", i + 1)),
                                    idProfile = obj.optInt("photographer_profile_id", obj.optInt("id_profile", profileId)),
                                    title = obj.optString("title", "").trim(),
                                    category = obj.optString("category", "Umum").trim(),
                                    description = rawDesc.trim(),
                                    imageUrl = ApiClient.normalizeImageUrl(obj.optString("image_url", obj.optString("image_path", "")))
                                )
                            )
                        }

                        allPortfolios.clear()
                        allPortfolios.addAll(parsedList)
                        applyFilter()
                    } catch (e: Exception) {
                        updateEmptyState("Gagal memproses data portofolio.")
                    }
                }
            }
        })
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