package id.ac.polbeng.erikaardini.photogoapp

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale

class PhotographerDetailActivity : AppCompatActivity() {

    private data class PortfolioUiItem(
        val title: String,
        val category: String,
        val imageUrl: String
    )

    private data class PackageUiItem(
        val id: Int,
        val name: String,
        val price: Long,
        val durationHours: String,
        val description: String
    )

    private val client = ApiClient.okHttpClient

    private lateinit var scrollView: NestedScrollView
    private lateinit var tvDetailTitle: TextView
    private lateinit var tvDetailAvatar: TextView
    private lateinit var tvProfileInitialCircle: TextView
    private lateinit var tvDetailName: TextView
    private lateinit var tvDetailMeta: TextView
    private lateinit var tvDetailExperience: TextView
    private lateinit var tvDetailBio: TextView
    private lateinit var tvHeroCaption: TextView
    private lateinit var tvHeroCounter: TextView
    private lateinit var ivHeroBanner: ImageView
    private lateinit var tvPortfolioCountBadge: TextView
    private lateinit var tvDetailPortfolios: TextView
    private lateinit var tvDetailPackages: TextView
    private lateinit var tvDetailReviews: TextView
    private lateinit var tvPriceLabel: TextView
    private lateinit var tvDetailPrice: TextView
    private lateinit var tvSelectedPackageSubtitle: TextView
    private lateinit var containerPackages: LinearLayout
    private lateinit var rvPortfolioGrid: RecyclerView
    private lateinit var sectionPortfolio: View
    private lateinit var sectionPackages: View
    private lateinit var sectionReviews: View
    private lateinit var btnTabPortfolio: MaterialButton
    private lateinit var btnTabPackages: MaterialButton
    private lateinit var btnTabReviews: MaterialButton

    private lateinit var tvReviewsCommentsList: TextView

    private var currentProfileId: Int = -1
    private var currentCity: String = "Bengkalis"
    private var currentRating: Double = 4.9
    private var currentReviewCount: Int = 120
    private var avatarUrlFromIntent: String? = null
    private var basePricePerHour: Long = 0L
    private var selectedPackage: PackageUiItem? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photographer_detail)

        currentProfileId = intent.getIntExtra("id_profile", -1)
        val nameFromIntent = intent.getStringExtra("name").orEmpty()
        currentCity = intent.getStringExtra("city").orEmpty().ifEmpty { "Bengkalis" }
        val specialtyFromIntent = intent.getStringExtra("specialty").orEmpty()
        currentRating = intent.getDoubleExtra("rating", 4.9)
        if (currentRating <= 0.0) currentRating = 4.9
        currentReviewCount = intent.getIntExtra("review_count", 120)
        if (currentReviewCount <= 0) currentReviewCount = 120
        basePricePerHour = intent.getLongExtra("price_per_hour", 350000L)
        avatarUrlFromIntent = intent.getStringExtra("avatar")

        scrollView = findViewById(R.id.scrollDetailContent)
        val btnBack = findViewById<ImageButton>(R.id.btnBackDetail)
        tvDetailTitle = findViewById(R.id.tvDetailTitle)
        tvDetailAvatar = findViewById(R.id.tvDetailAvatar)
        tvProfileInitialCircle = findViewById(R.id.tvProfileInitialCircle)
        tvDetailName = findViewById(R.id.tvDetailName)
        tvDetailMeta = findViewById(R.id.tvDetailMeta)
        tvDetailExperience = findViewById(R.id.tvDetailExperience)
        tvDetailBio = findViewById(R.id.tvDetailBio)
        tvHeroCaption = findViewById(R.id.tvHeroCaption)
        tvHeroCounter = findViewById(R.id.tvHeroCounter)
        ivHeroBanner = findViewById(R.id.ivHeroBanner)
        tvPortfolioCountBadge = findViewById(R.id.tvPortfolioCountBadge)
        tvDetailPortfolios = findViewById(R.id.tvDetailPortfolios)
        tvDetailPackages = findViewById(R.id.tvDetailPackages)
        tvDetailReviews = findViewById(R.id.tvDetailReviews)
        tvPriceLabel = findViewById(R.id.tvPriceLabel)
        tvDetailPrice = findViewById(R.id.tvDetailPrice)
        tvSelectedPackageSubtitle = findViewById(R.id.tvSelectedPackageSubtitle)
        containerPackages = findViewById(R.id.containerPackages)
        rvPortfolioGrid = findViewById(R.id.rvPortfolioGrid)
        sectionPortfolio = findViewById(R.id.sectionPortfolio)
        sectionPackages = findViewById(R.id.sectionPackages)
        sectionReviews = findViewById(R.id.sectionReviews)
        btnTabPortfolio = findViewById(R.id.btnTabPortfolio)
        btnTabPackages = findViewById(R.id.btnTabPackages)
        btnTabReviews = findViewById(R.id.btnTabReviews)
        val btnBook = findViewById<MaterialButton>(R.id.btnBookPhotographer)

        setupReviewsCommentsView()
        rvPortfolioGrid.layoutManager = GridLayoutManager(this, 2)

        btnBack.setOnClickListener { finish() }

        setupSectionTabs()

        if (nameFromIntent.isNotEmpty()) {
            applyNameAndInitials(nameFromIntent)
        }
        tvDetailMeta.text =
            "★ ${String.format(Locale.US, "%.1f", currentRating)} ($currentReviewCount ulasan) • $currentCity"
        if (specialtyFromIntent.isNotEmpty()) {
            tvDetailBio.text = specialtyFromIntent
            tvHeroCaption.text = specialtyFromIntent
        }
        updateBottomBarForHourly()

        btnBook.setOnClickListener {
            val intent = Intent(this, BookingCheckoutActivity::class.java).apply {
                putExtra("id_profile", currentProfileId)
                putExtra("name", tvDetailName.text.toString())
                putExtra("city", currentCity)
                putExtra("specialty", tvDetailBio.text.toString())
                putExtra("rating", currentRating)
                putExtra("review_count", currentReviewCount)
                putExtra("price_per_hour", basePricePerHour)
                putExtra("avatar", avatarUrlFromIntent)

                val pkg = selectedPackage
                if (pkg != null && pkg.id > 0) {
                    putExtra("id_package", pkg.id)
                    putExtra("package_id", pkg.id)
                    putExtra("package_name", pkg.name)
                    putExtra("package_price", pkg.price)
                    putExtra("package_duration", if (pkg.durationHours.isNotEmpty()) "Durasi ${pkg.durationHours} jam • Termasuk Edit Foto" else null)
                }
            }
            startActivity(intent)
        }

        if (currentProfileId > 0) {
            fetchPhotographerDetail(currentProfileId)
            fetchPhotographerReviews(currentProfileId)
        } else {
            renderPortfolios(JSONArray())
            renderPackages(JSONArray())
            tvReviewsCommentsList.text = "Belum ada ulasan."
        }
    }

    private fun setupReviewsCommentsView() {
        val density = resources.displayMetrics.density
        val commentCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (10 * density).toInt()
            }
            radius = 14 * density
            cardElevation = 0f
            setCardBackgroundColor(Color.parseColor("#F8FAFC"))
            strokeColor = Color.parseColor("#E5E7EB")
            strokeWidth = (1 * density).toInt()
        }

        val commentView = TextView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            text = "Memuat komentar ulasan..."
            setTextColor(Color.parseColor("#111827"))
            textSize = 13f
            setLineSpacing(6f, 1.15f)
            setPadding(
                (14 * density).toInt(),
                (12 * density).toInt(),
                (14 * density).toInt(),
                (12 * density).toInt()
            )
        }

        commentCard.addView(commentView)

        val summaryParent = tvDetailReviews.parent as? ViewGroup
        val summaryCard = findAncestorCardView(summaryParent)
        val targetContainer = summaryCard?.parent as? ViewGroup ?: summaryParent

        if (targetContainer != null) {
            val anchorView = summaryCard ?: tvDetailReviews
            val idx = targetContainer.indexOfChild(anchorView)
            if (idx >= 0) {
                targetContainer.addView(commentCard, idx + 1)
            } else {
                targetContainer.addView(commentCard)
            }
        } else if (sectionReviews is ViewGroup) {
            (sectionReviews as ViewGroup).addView(commentCard)
        }

        tvReviewsCommentsList = commentView
    }

    private fun findAncestorCardView(view: View?): MaterialCardView? {
        var current = view
        while (current != null) {
            if (current is MaterialCardView) return current
            current = current.parent as? View
        }
        return null
    }

    private fun fetchPhotographerReviews(profileId: Int) {
        val baseUrl = ApiClient.BASE_URL.removeSuffix("/")
        val url = "$baseUrl/photographers/$profileId/reviews"
        val request = Request.Builder().url(url).get().build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    tvReviewsCommentsList.text = "Gagal memuat komentar ulasan."
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val isOk = response.isSuccessful
                val bodyStr = response.body?.string().orEmpty()

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (!isOk || bodyStr.isBlank()) {
                        tvReviewsCommentsList.text = "Belum ada komentar ulasan."
                        return@runOnUiThread
                    }

                    try {
                        val root = JSONObject(bodyStr)
                        val dataObj = root.optJSONObject("data")
                        val arr = when {
                            dataObj?.optJSONArray("data") != null -> dataObj.optJSONArray("data")
                            root.optJSONArray("data") != null -> root.optJSONArray("data")
                            else -> JSONArray()
                        } ?: JSONArray()

                        if (arr.length() == 0) {
                            tvReviewsCommentsList.text = "Belum ada komentar ulasan dari klien."
                            return@runOnUiThread
                        }

                        val sb = StringBuilder()
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val ratingVal = item.optInt("rating", 0)
                            val commentVal = item.optString("comment", "").trim()
                                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                            val clientObj = item.optJSONObject("client")
                            val rawName = clientObj?.optString("name", "")?.trim()
                                .orEmpty()
                                .ifBlank { "Klien" }
                            val clientName = rawName.replaceFirstChar {
                                if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                            }

                            sb.append("★ $ratingVal/5 • $clientName")
                            if (commentVal != null) {
                                sb.append("\n\"$commentVal\"")
                            }
                            if (i < arr.length() - 1) {
                                sb.append("\n\n")
                            }
                        }

                        tvReviewsCommentsList.text = sb.toString().trim()
                    } catch (_: Exception) {
                        tvReviewsCommentsList.text = "Gagal memproses komentar ulasan."
                    }
                }
            }
        })
    }

    private fun setupSectionTabs() {
        btnTabPortfolio.setOnClickListener {
            highlightTab(activeTab = 0)
            scrollView.smoothScrollTo(0, sectionPortfolio.top)
        }
        btnTabPackages.setOnClickListener {
            highlightTab(activeTab = 1)
            scrollView.smoothScrollTo(0, sectionPackages.top)
        }
        btnTabReviews.setOnClickListener {
            highlightTab(activeTab = 2)
            scrollView.smoothScrollTo(0, sectionReviews.top)
        }
        highlightTab(activeTab = 0)
    }

    private fun highlightTab(activeTab: Int) {
        val tabs = listOf(btnTabPortfolio, btnTabPackages, btnTabReviews)
        tabs.forEachIndexed { index, button ->
            if (index == activeTab) {
                button.setBackgroundColor(Color.parseColor("#1E3A8A"))
                button.setTextColor(Color.WHITE)
            } else {
                button.setBackgroundColor(Color.TRANSPARENT)
                button.setTextColor(Color.parseColor("#374151"))
            }
        }
    }

    private fun applyNameAndInitials(name: String) {
        val initials = makeInitials(name)
        tvDetailTitle.text = name
        tvDetailName.text = name
        tvDetailAvatar.text = initials
        tvProfileInitialCircle.text = initials
    }

    private fun updateBottomBarForHourly() {
        selectedPackage = null
        tvPriceLabel.text = "Mulai dari"
        tvDetailPrice.text = "Rp ${formatRupiah(basePricePerHour)} /jam"
        tvSelectedPackageSubtitle.text = "Tarif per jam"
    }

    private fun updateBottomBarForPackage(pkg: PackageUiItem) {
        selectedPackage = pkg
        tvPriceLabel.text = "Total Investasi"
        tvDetailPrice.text = "Rp ${formatRupiah(pkg.price)}"
        val durationPart = if (pkg.durationHours.isNotEmpty() && pkg.durationHours != "null") {
            " • ${pkg.durationHours} jam"
        } else {
            ""
        }
        tvSelectedPackageSubtitle.text = "${pkg.name}$durationPart"
    }

    private fun fetchPhotographerDetail(profileId: Int) {
        val url = "${ApiClient.BASE_URL}photographers/$profileId"
        val request = Request.Builder().url(url).get().build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                android.util.Log.e("PhotographerDetail", "Failed fetching photographer detail: ${e.message}", e)
                runOnUiThread {
                    tvDetailPackages.text = "Gagal memuat paket layanan."
                    tvDetailPortfolios.text = "Gagal memuat portofolio."
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val bodyStr = response.body?.string().orEmpty()
                android.util.Log.d("PhotographerDetail", "Response code: ${response.code}, body: $bodyStr")
                if (!response.isSuccessful || bodyStr.isEmpty()) {
                    runOnUiThread {
                        tvDetailPackages.text = "Belum ada paket yang ditambahkan."
                        tvDetailPortfolios.text = "Belum ada portofolio yang diunggah."
                    }
                    return
                }

                try {
                    val root = JSONObject(bodyStr)
                    val data = if (root.has("data")) root.optJSONObject("data") ?: root else root

                    val name = data.optString("name", "Fotografer")
                    val city = data.optString("city", "Bengkalis")
                    val bio = data.optString("bio", "")
                    val rating = data.optDouble("rating", 0.0)
                    val reviewCount = data.optInt("review_count", 0)
                    val expYears = data.optInt("experience_years", 0)
                    val pricePerHour = data.optLong("price_per_hour", 0L)
                    val pkgArray = data.optJSONArray("packages") ?: JSONArray()
                    val portArray = data.optJSONArray("portfolios") ?: JSONArray()

                    runOnUiThread {
                        currentCity = city
                        if (pricePerHour > 0L) basePricePerHour = pricePerHour
                        if (rating > 0.0) currentRating = rating
                        if (reviewCount > 0) currentReviewCount = reviewCount

                        applyNameAndInitials(name)
                        tvDetailMeta.text =
                            "★ ${String.format(Locale.US, "%.1f", currentRating)} ($currentReviewCount ulasan) • $city"
                        tvDetailExperience.text = if (expYears > 0) "$expYears+ Thn" else "Mitra"
                        if (bio.isNotEmpty() && bio != "null") {
                            tvDetailBio.text = bio
                            tvHeroCaption.text = bio
                        }
                        tvDetailReviews.text =
                            "Rating rata-rata ★ ${String.format(Locale.US, "%.1f", currentRating)} dari $currentReviewCount ulasan klien di $city."

                        renderPortfolios(portArray)
                        renderPackages(pkgArray)
                    }
                } catch (e: Exception) {
                    android.util.Log.e("PhotographerDetail", "Error parsing photographer detail: ${e.message}", e)
                    runOnUiThread {
                        tvDetailPackages.text = "Gagal memproses data paket."
                        tvDetailPortfolios.text = "Gagal memproses data portofolio."
                    }
                }
            }
        })
    }

    private fun renderPortfolios(portArray: JSONArray) {
        val items = mutableListOf<PortfolioUiItem>()
        for (i in 0 until portArray.length()) {
            val obj = portArray.optJSONObject(i) ?: continue
            val title = obj.optString("title", "Portofolio")
            val category = obj.optString("category", "Umum")
            val rawImgUrl = obj.optString("image_url", "")
            val normalized = normalizeImageUrl(rawImgUrl)
            items.add(
                PortfolioUiItem(
                    title = if (title.isNotEmpty() && title != "null") title else "Portofolio",
                    category = if (category.isNotEmpty() && category != "null") category else "Umum",
                    imageUrl = normalized
                )
            )
        }

        tvPortfolioCountBadge.text = if (items.isNotEmpty()) "${items.size} Karya" else "0 Karya"
        tvHeroCounter.text = if (items.isNotEmpty()) "1/${items.size}" else "0/0"

        val firstImage = items.firstOrNull { it.imageUrl.isNotEmpty() }?.imageUrl
        if (!firstImage.isNullOrEmpty()) {
            SimpleImageLoader.loadImage(firstImage, ivHeroBanner)
        }

        if (items.isEmpty()) {
            rvPortfolioGrid.visibility = View.GONE
            tvDetailPortfolios.visibility = View.VISIBLE
            tvDetailPortfolios.text = "Belum ada portofolio yang diunggah."
        } else {
            rvPortfolioGrid.visibility = View.VISIBLE
            tvDetailPortfolios.visibility = View.GONE
            rvPortfolioGrid.adapter = PortfolioGridAdapter(items) { clicked ->
                Toast.makeText(this, "${clicked.title} (${clicked.category})", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderPackages(pkgArray: JSONArray) {
        containerPackages.removeAllViews()
        val packages = mutableListOf<PackageUiItem>()

        for (i in 0 until pkgArray.length()) {
            val pkg = pkgArray.optJSONObject(i) ?: continue
            val id = if (pkg.has("id") && !pkg.isNull("id")) {
                pkg.optInt("id", -1)
            } else {
                pkg.optInt("id_package", -1)
            }
            val pkgName = pkg.optString("package_name", pkg.optString("title", "Paket Layanan"))
            val pkgPrice = pkg.optDouble("price", 0.0).toLong()
            val duration = pkg.optString("duration_hours", pkg.optString("duration_minutes", ""))
            val desc = pkg.optString("description", "")
            packages.add(
                PackageUiItem(
                    id = id,
                    name = if (pkgName.isNotEmpty() && pkgName != "null") pkgName else "Paket Layanan",
                    price = pkgPrice,
                    durationHours = duration,
                    description = if (desc.isNotEmpty() && desc != "null") desc else ""
                )
            )
        }

        if (packages.isEmpty()) {
            tvDetailPackages.visibility = View.VISIBLE
            tvDetailPackages.text = "Belum ada paket yang ditambahkan."
            updateBottomBarForHourly()
            return
        }

        tvDetailPackages.visibility = View.GONE
        val cards = mutableListOf<Pair<MaterialCardView, PackageUiItem>>()

        packages.forEachIndexed { index, pkg ->
            val card = MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (index > 0) topMargin = 10
                }
                radius = 28f
                cardElevation = 1f
                strokeWidth = 3
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(36, 30, 36, 30)
            }

            val tvPkgTitle = TextView(this).apply {
                text = "${pkg.name}  •  Rp ${formatRupiah(pkg.price)}"
                setTextColor(Color.parseColor("#111827"))
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            val durationLabel = if (pkg.durationHours.isNotEmpty() && pkg.durationHours != "null") {
                "Durasi ${pkg.durationHours} jam"
            } else {
                "Paket sesi foto"
            }
            val detailLine = if (pkg.description.isNotEmpty()) {
                "$durationLabel • ${pkg.description}"
            } else {
                durationLabel
            }

            val tvPkgDesc = TextView(this).apply {
                text = detailLine
                setTextColor(Color.parseColor("#4B5563"))
                textSize = 12f
                setPadding(0, 8, 0, 0)
            }

            row.addView(tvPkgTitle)
            row.addView(tvPkgDesc)
            card.addView(row)
            containerPackages.addView(card)
            cards.add(card to pkg)
        }

        fun selectPackageAt(selectedIndex: Int) {
            cards.forEachIndexed { idx, (card, pkg) ->
                val isSelected = idx == selectedIndex
                card.setCardBackgroundColor(
                    Color.parseColor(if (isSelected) "#EFF6FF" else "#FFFFFF")
                )
                card.strokeColor = Color.parseColor(
                    if (isSelected) "#1D4ED8" else "#E5E7EB"
                )
                if (isSelected) {
                    updateBottomBarForPackage(pkg)
                }
            }
        }

        cards.forEachIndexed { idx, (card, _) ->
            card.setOnClickListener { selectPackageAt(idx) }
        }

        selectPackageAt(0)
    }

    private fun normalizeImageUrl(rawUrl: String?): String {
        return ApiClient.normalizeImageUrl(rawUrl)
    }

    private fun makeInitials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "FG"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.ROOT)
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.ROOT)
        }
    }

    private fun formatRupiah(amount: Long): String {
        val formatter = NumberFormat.getInstance(Locale.forLanguageTag("id-ID"))
        return formatter.format(amount)
    }

    private class PortfolioGridAdapter(
        private val items: List<PortfolioUiItem>,
        private val onClick: (PortfolioUiItem) -> Unit
    ) : RecyclerView.Adapter<PortfolioGridAdapter.PortfolioViewHolder>() {

        class PortfolioViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val ivThumb: ImageView = view.findViewById(R.id.ivPortfolioThumb)
            val tvTag: TextView = view.findViewById(R.id.tvPortfolioCategoryTag)
            val tvTitle: TextView = view.findViewById(R.id.tvPortfolioTitle)
            val tvSubtitle: TextView = view.findViewById(R.id.tvPortfolioSubtitle)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PortfolioViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_portfolio_card, parent, false)
            return PortfolioViewHolder(view)
        }

        override fun onBindViewHolder(holder: PortfolioViewHolder, position: Int) {
            val item = items[position]
            holder.tvTag.text = item.category.ifBlank { "Karya" }
            holder.tvTitle.text = item.title.ifBlank { "Portofolio" }
            holder.tvSubtitle.text = item.category.ifBlank { "Dokumentasi" }

            if (item.imageUrl.isNotEmpty()) {
                SimpleImageLoader.loadImage(item.imageUrl, holder.ivThumb)
            } else {
                holder.ivThumb.setImageResource(R.drawable.bg_portfolio_placeholder)
            }

            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size
    }
}