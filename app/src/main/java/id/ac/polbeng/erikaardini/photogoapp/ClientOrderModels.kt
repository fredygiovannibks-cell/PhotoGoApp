package id.ac.polbeng.erikaardini.photogoapp

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.gson.annotations.SerializedName
import java.text.NumberFormat
import java.util.Locale

data class ClientOrder(
    val id: Int = 0,
    @SerializedName("order_code") val orderCode: String = "",
    @SerializedName("profile_id") val photographerId: Int = 0,
    @SerializedName("photographer_name") val photographerName: String = "",
    @SerializedName("photographer_avatar") val photographerAvatar: String? = null,
    val category: String = "",
    @SerializedName("event_date") val eventDate: String = "",
    @SerializedName("time_slot") val timeSlot: String = "",
    val location: String = "",
    val notes: String = "",
    @SerializedName("payment_method") val paymentMethod: String = "",
    @SerializedName("total_price") val totalPrice: Long = 0L,
    val status: String = "Menunggu", // "Menunggu", "Dijadwalkan", "Pemotretan Berlangsung", "Foto Terkirim", "Selesai", "Ditolak", "Dibatalkan"
    @SerializedName("rejection_reason") val rejectionReason: String? = null
)

class ClientOrderAdapter(
    private var items: List<ClientOrder>,
    private val onCancelClick: (ClientOrder) -> Unit,
    private val onAction1Click: (ClientOrder) -> Unit,
    private val onAction2Click: (ClientOrder) -> Unit,
    private val onDeleteHistoryClick: ((ClientOrder) -> Unit)? = null
) : RecyclerView.Adapter<ClientOrderAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvOrderCode: TextView = view.findViewById(R.id.tvCardOrderCode)
        val tvStatusBadge: TextView = view.findViewById(R.id.tvCardStatusBadge)
        val btnDeleteHistory: ImageButton = view.findViewById(R.id.btnCardDeleteHistory)
        val ivPhotographerAvatar: ImageView = view.findViewById(R.id.ivCardPhotographerAvatar)
        val tvAvatarInitial: TextView = view.findViewById(R.id.tvCardAvatarInitial)
        val viewOnlineStatus: View = view.findViewById(R.id.viewCardOnlineStatus)
        val tvPhotographerName: TextView = view.findViewById(R.id.tvCardPhotographerName)
        val tvCategory: TextView = view.findViewById(R.id.tvCardCategory)
        val tvSchedule: TextView = view.findViewById(R.id.tvCardSchedule)
        val tvLocation: TextView = view.findViewById(R.id.tvCardLocation)
        val tvRejectionReason: TextView = view.findViewById(R.id.tvCardRejectionReason)
        val tvPaymentLabel: TextView = view.findViewById(R.id.tvCardPaymentLabel)
        val tvTotalPrice: TextView = view.findViewById(R.id.tvCardTotalPrice)
        val btnCardCancel: MaterialButton = view.findViewById(R.id.btnCardCancel)
        val btnAction1: MaterialButton = view.findViewById(R.id.btnCardAction1)
        val btnCardAction2: MaterialButton = view.findViewById(R.id.btnCardAction2)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_client_order_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]

        val codeDisplay = item.orderCode.ifBlank { "#PG-${1000 + (item.id % 9000)}" }
        holder.tvOrderCode.text = codeDisplay

        val pName = item.photographerName.ifBlank { "Rian Ardiansyah" }
        holder.tvPhotographerName.text = pName
        holder.tvAvatarInitial.text = makeInitials(pName)

        if (!item.photographerAvatar.isNullOrBlank()) {
            holder.ivPhotographerAvatar.visibility = View.VISIBLE
            holder.tvAvatarInitial.visibility = View.GONE
            SimpleImageLoader.loadImage(item.photographerAvatar, holder.ivPhotographerAvatar)
        } else {
            holder.ivPhotographerAvatar.visibility = View.GONE
            holder.tvAvatarInitial.visibility = View.VISIBLE
        }

        holder.tvCategory.text = item.category.ifBlank { "Wisuda & Portrait Specialist" }
        val dateVal = item.eventDate.ifBlank { "22 Des 2026" }
        val slotVal = item.timeSlot.ifBlank { "13:00 - 15:00" }
        holder.tvSchedule.text = "📅 $dateVal ($slotVal)"
        holder.tvLocation.text = "📍 ${item.location.ifBlank { "Bengkalis" }}"

        val isRejected = item.status.contains("Ditolak", ignoreCase = true) ||
                item.status.equals("rejected", ignoreCase = true)
        val isCancelled = isRejected ||
                item.status.contains("Dibatalkan", ignoreCase = true) ||
                item.status.contains("Batal", ignoreCase = true) ||
                item.status.equals("cancelled", ignoreCase = true) ||
                item.status.equals("canceled", ignoreCase = true) ||
                item.status.equals("expired", ignoreCase = true) ||
                item.status.contains("Kedaluwarsa", ignoreCase = true)

        val isCompleted = item.status.contains("Selesai", ignoreCase = true) ||
                item.status.equals("completed", ignoreCase = true)

        val isHistoryItem = isCancelled || isCompleted

        val cleanReason = item.rejectionReason
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

        if (isCancelled) {
            val reasonText = cleanReason ?: if (isRejected) {
                "Ditolak oleh fotografer"
            } else {
                "Pesanan dibatalkan"
            }
            holder.tvRejectionReason.visibility = View.VISIBLE
            holder.tvRejectionReason.text = "⚠️ Alasan: $reasonText"
        } else {
            holder.tvRejectionReason.visibility = View.GONE
        }

        val payMethod = item.paymentMethod.ifBlank { "QRIS Instant" }
        holder.tvPaymentLabel.text = "Lunas ($payMethod)"

        val localeId = Locale.forLanguageTag("id-ID")
        val formattedPrice = NumberFormat.getNumberInstance(localeId).format(if (item.totalPrice > 0) item.totalPrice else 665000L)
        holder.tvTotalPrice.text = "Rp $formattedPrice"

        when {
            isCancelled -> {
                holder.tvStatusBadge.text = if (isRejected) "Ditolak" else "Dibatalkan"
                holder.tvStatusBadge.setBackgroundColor(Color.parseColor("#FEE2E2"))
                holder.tvStatusBadge.setTextColor(Color.parseColor("#991B1B"))

                holder.btnCardCancel.visibility = View.GONE
                holder.btnAction1.visibility = View.GONE
                holder.btnCardAction2.visibility = View.VISIBLE
                holder.btnCardAction2.text = "Cari Fotografer"
                holder.btnCardAction2.setBackgroundColor(Color.parseColor("#1D4ED8"))
            }
            item.status.contains("Foto Terkirim", ignoreCase = true) ||
                    item.status.contains("Hasil Foto Dikirim", ignoreCase = true) ||
                    item.status.equals("delivered", ignoreCase = true) -> {
                holder.tvStatusBadge.text = "Hasil Foto Dikirim"
                holder.tvStatusBadge.setBackgroundColor(Color.parseColor("#E0F2FE"))
                holder.tvStatusBadge.setTextColor(Color.parseColor("#0369A1"))

                holder.btnCardCancel.visibility = View.GONE
                holder.btnAction1.visibility = View.VISIBLE
                holder.btnCardAction2.visibility = View.VISIBLE

                holder.btnAction1.text = "Lihat Foto"
                holder.btnAction1.setTextColor(Color.parseColor("#0284C7"))
                holder.btnAction1.setStrokeColorResource(android.R.color.transparent)

                holder.btnCardAction2.text = "Selesaikan Pesanan"
                holder.btnCardAction2.setBackgroundColor(Color.parseColor("#15803D"))
            }
            isCompleted -> {
                holder.tvStatusBadge.text = "Selesai"
                holder.tvStatusBadge.setBackgroundColor(Color.parseColor("#DCFCE7"))
                holder.tvStatusBadge.setTextColor(Color.parseColor("#15803D"))

                holder.btnCardCancel.visibility = View.GONE
                holder.btnAction1.visibility = View.VISIBLE
                holder.btnCardAction2.visibility = View.VISIBLE

                holder.btnAction1.text = "Beri Ulasan"
                holder.btnAction1.setTextColor(Color.parseColor("#D97706"))
                holder.btnAction1.setStrokeColorResource(android.R.color.transparent)

                holder.btnCardAction2.text = "Unduh Foto"
                holder.btnCardAction2.setBackgroundColor(Color.parseColor("#15803D"))
            }
            else -> {
                val isInProgress = item.status.contains("in_progress", ignoreCase = true) ||
                        item.status.contains("Berlangsung", ignoreCase = true) ||
                        item.status.contains("Proses Pemotretan", ignoreCase = true)

                val isScheduled = isInProgress ||
                        item.status.contains("Jadwal", ignoreCase = true) ||
                        item.status.contains("Terkonfirmasi", ignoreCase = true) ||
                        item.status.equals("confirmed", ignoreCase = true)

                val badgeText = when {
                    isInProgress -> "Pemotretan Berlangsung"
                    isScheduled -> "Terkonfirmasi"
                    else -> "Menunggu Konfirmasi"
                }

                holder.tvStatusBadge.text = badgeText
                holder.tvStatusBadge.setBackgroundColor(Color.parseColor(if (isScheduled) "#DBEAFE" else "#FEF3C7"))
                holder.tvStatusBadge.setTextColor(Color.parseColor(if (isScheduled) "#1D4ED8" else "#92400E"))

                holder.btnCardCancel.visibility = View.VISIBLE
                holder.btnAction1.visibility = View.VISIBLE
                holder.btnCardAction2.visibility = View.VISIBLE

                holder.btnCardCancel.text = "Batalkan"
                holder.btnAction1.text = "Chat"
                holder.btnAction1.setTextColor(Color.parseColor("#1D4ED8"))

                holder.btnCardAction2.text = "Lihat Rute"
                holder.btnCardAction2.setBackgroundColor(Color.parseColor("#1D4ED8"))
            }
        }

        holder.btnDeleteHistory.visibility = if (isHistoryItem && onDeleteHistoryClick != null) {
            View.VISIBLE
        } else {
            View.GONE
        }

        holder.btnDeleteHistory.setOnClickListener {
            onDeleteHistoryClick?.invoke(item)
        }
        holder.btnCardCancel.setOnClickListener { onCancelClick(item) }
        holder.btnAction1.setOnClickListener { onAction1Click(item) }
        holder.btnCardAction2.setOnClickListener { onAction2Click(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<ClientOrder>) {
        items = newItems
        notifyDataSetChanged()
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