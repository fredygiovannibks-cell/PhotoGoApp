package id.ac.polbeng.erikaardini.photogoapp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.gson.annotations.SerializedName
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.Executors

data class PhotographerListResponse(
    val success: Boolean = false,
    val data: List<ClientPhotographer> = emptyList()
)

data class ClientPhotographer(
    @SerializedName("id_profile") val idProfile: Int = 0,
    @SerializedName("id") val idAlt: Int = 0,
    val name: String = "",
    val specialty: String = "",
    val category: String = "",
    val city: String = "",
    val rating: Double = 0.0,
    @SerializedName("review_count") val reviewCount: Int = 0,
    @SerializedName("price_per_hour") val pricePerHour: Long = 0L,
    @SerializedName("is_verified") val isVerified: Boolean = true,
    val photos: List<String> = emptyList(),
    val avatar: String? = null,
    val badge: String? = null
) {
    val id: Int get() = if (idProfile > 0) idProfile else idAlt
}

object SimpleImageLoader {
    private val executor = Executors.newFixedThreadPool(4)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val memoryCache = LruCache<String, Bitmap>(15 * 1024 * 1024)

    fun loadImage(url: String, imageView: ImageView) {
        if (url.isBlank()) return
        val cached = memoryCache.get(url)
        if (cached != null) {
            imageView.setImageBitmap(cached)
            return
        }
        imageView.tag = url
        executor.execute {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                conn.doInput = true
                conn.connect()
                val inputStream = conn.inputStream
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream.close()
                if (bitmap != null) {
                    memoryCache.put(url, bitmap)
                    mainHandler.post {
                        if (imageView.tag == url) {
                            imageView.setImageBitmap(bitmap)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }
}

class ClientPhotographerAdapter(
    private var items: List<ClientPhotographer>,
    private val onDetailClick: (ClientPhotographer) -> Unit
) : RecyclerView.Adapter<ClientPhotographerAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivPhotographerAvatar: ImageView = view.findViewById(R.id.ivPhotographerAvatar)
        val tvAvatarInitial: TextView = view.findViewById(R.id.tvAvatarInitial)
        val viewOnlineStatus: View = view.findViewById(R.id.viewOnlineStatus)
        val tvPhotographerName: TextView = view.findViewById(R.id.tvPhotographerName)
        val tvPhotographerBadge: TextView = view.findViewById(R.id.tvPhotographerBadge)
        val tvPhotographerCategory: TextView = view.findViewById(R.id.tvPhotographerCategory)
        val tvPhotographerRating: TextView = view.findViewById(R.id.tvPhotographerRating)
        val tvPhotographerCity: TextView = view.findViewById(R.id.tvPhotographerCity)
        val ivPortfolio1: ImageView = view.findViewById(R.id.ivPortfolio1)
        val ivPortfolio2: ImageView = view.findViewById(R.id.ivPortfolio2)
        val ivPortfolio3: ImageView = view.findViewById(R.id.ivPortfolio3)
        val tvPhotographerPrice: TextView = view.findViewById(R.id.tvPhotographerPrice)
        val btnBookPhotographer: MaterialButton = view.findViewById(R.id.btnBookPhotographer)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_client_photographer, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]

        val baseName = item.name.trim().ifBlank { "Fotografer" }
        holder.tvPhotographerName.text = baseName
        holder.viewOnlineStatus.visibility = View.VISIBLE

        // Badge Handling
        val badgeText = when {
            !item.badge.isNullOrBlank() -> item.badge
            item.isVerified -> "✔ Mitra Terverifikasi"
            item.rating >= 4.9 -> "🔥 Top Rated"
            else -> null
        }

        if (badgeText != null) {
            holder.tvPhotographerBadge.visibility = View.VISIBLE
            holder.tvPhotographerBadge.text = badgeText
            when {
                badgeText.contains("Top Rated", ignoreCase = true) -> {
                    holder.tvPhotographerBadge.setBackgroundColor(Color.parseColor("#FFEDD5"))
                    holder.tvPhotographerBadge.setTextColor(Color.parseColor("#C2410C"))
                }
                badgeText.contains("Katalog", ignoreCase = true) -> {
                    holder.tvPhotographerBadge.setBackgroundColor(Color.parseColor("#E0E7FF"))
                    holder.tvPhotographerBadge.setTextColor(Color.parseColor("#3730A3"))
                }
                else -> {
                    holder.tvPhotographerBadge.setBackgroundColor(Color.parseColor("#DBEAFE"))
                    holder.tvPhotographerBadge.setTextColor(Color.parseColor("#1D4ED8"))
                }
            }
        } else {
            holder.tvPhotographerBadge.visibility = View.GONE
        }

        // Avatar Initials or Network Image
        val initials = makeInitials(baseName)
        holder.tvAvatarInitial.text = initials
        val normalizedAvatar = normalizeImageUrl(item.avatar)
        if (normalizedAvatar.isNotEmpty()) {
            holder.ivPhotographerAvatar.visibility = View.VISIBLE
            holder.tvAvatarInitial.visibility = View.GONE
            SimpleImageLoader.loadImage(normalizedAvatar, holder.ivPhotographerAvatar)
        } else {
            holder.ivPhotographerAvatar.visibility = View.GONE
            holder.tvAvatarInitial.visibility = View.VISIBLE
        }

        // Specialty & Rating & City
        val categoryText = item.specialty.trim()
            .ifBlank { item.category.trim().ifBlank { "Wisuda & Portrait Specialist" } }
        holder.tvPhotographerCategory.text = categoryText

        // Rating
        if (item.rating > 0.0) {
            val ratingFormatted = String.format(Locale.US, "%.1f", item.rating)
            holder.tvPhotographerRating.text = "⭐ $ratingFormatted (${item.reviewCount} ulasan)"
        } else {
            holder.tvPhotographerRating.text = "⭐ Baru (0 ulasan)"
        }

        val cityText = item.city.trim().ifBlank { "Bengkalis" }
        holder.tvPhotographerCity.text = "📍 $cityText"

        // Price Formatting
        val localeId = Locale.forLanguageTag("id-ID")
        val formattedPrice = NumberFormat.getNumberInstance(localeId).format(
            if (item.pricePerHour > 0L) item.pricePerHour else 350000L
        )
        holder.tvPhotographerPrice.text = "Rp $formattedPrice /jam"

        // Portfolio Images (3 items) with fallback if empty
        val portfolioViews = listOf(holder.ivPortfolio1, holder.ivPortfolio2, holder.ivPortfolio3)
        portfolioViews.forEachIndexed { idx, imageView ->
            val photoUrl = item.photos.getOrNull(idx)
            val normalizedPhoto = normalizeImageUrl(photoUrl)
            val targetUrl = if (normalizedPhoto.isNotEmpty()) {
                normalizedPhoto
            } else {
                getFallbackPhotoForCategory(categoryText, idx)
            }
            SimpleImageLoader.loadImage(targetUrl, imageView)
        }

        // Click listeners
        holder.itemView.setOnClickListener { onDetailClick(item) }
        holder.btnBookPhotographer.setOnClickListener { onDetailClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<ClientPhotographer>) {
        items = newItems
        notifyDataSetChanged()
    }

    private fun normalizeImageUrl(rawUrl: String?): String {
        return ApiClient.normalizeImageUrl(rawUrl)
    }

    private fun getFallbackPhotoForCategory(category: String, index: Int): String {
        val wisudaPhotos = listOf(
            "https://images.unsplash.com/photo-1523050854058-8df90110c9f1?w=400",
            "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=400",
            "https://images.unsplash.com/photo-1517841905240-472988babdf9?w=400"
        )
        val pernikahanPhotos = listOf(
            "https://images.unsplash.com/photo-1519741497674-611481863552?w=400",
            "https://images.unsplash.com/photo-1511285560929-80b456fea0bc?w=400",
            "https://images.unsplash.com/photo-1465495976277-4387d4b0b4c6?w=400"
        )
        val produkPhotos = listOf(
            "https://images.unsplash.com/photo-1504674900247-0877df9cc836?w=400",
            "https://images.unsplash.com/photo-1555396273-367ea4eb4db5?w=400",
            "https://images.unsplash.com/photo-1544441893-675973e31985?w=400"
        )

        val list = when {
            category.contains("Pernikahan", ignoreCase = true) || category.contains("Wedding", ignoreCase = true) -> pernikahanPhotos
            category.contains("Produk", ignoreCase = true) || category.contains("Brand", ignoreCase = true) -> produkPhotos
            else -> wisudaPhotos
        }
        return list.getOrElse(index % list.size) { list[0] }
    }

    private fun makeInitials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "FG"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.ROOT)
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.ROOT)
        }
    }
}
