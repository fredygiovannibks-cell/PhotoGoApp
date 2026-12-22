package id.ac.polbeng.erikaardini.photogoapp

import com.google.gson.annotations.SerializedName

data class CreateBookingRequest(
    @SerializedName("photographer_profile_id")
    val photographerProfileId: Int,
    @SerializedName("package_id")
    val packageId: Int,
    @SerializedName("scheduled_at")
    val scheduledAt: String,
    @SerializedName("location_address")
    val locationAddress: String? = null
)

data class BookingResponse(
    @SerializedName("success")
    val success: Boolean = false,
    @SerializedName("message")
    val message: String? = null,
    @SerializedName("data")
    val data: BookingData? = null
)

data class BookingListResponse(
    @SerializedName("success")
    val success: Boolean = false,
    @SerializedName("message")
    val message: String? = null,
    @SerializedName("data")
    val data: List<BookingData> = emptyList()
)

data class BookingData(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("booking_code")
    val bookingCode: String = "",
    @SerializedName("client_id")
    val clientId: Int = 0,
    @SerializedName("photographer_profile_id")
    val photographerProfileId: Int = 0,
    @SerializedName("package_id")
    val packageId: Int = 0,
    @SerializedName("scheduled_at")
    val scheduledAt: String = "",
    @SerializedName("end_at")
    val endAt: String? = null,
    @SerializedName("location_address")
    val locationAddress: String? = null,
    @SerializedName("total_amount")
    val totalAmount: Long = 0L,
    @SerializedName("status")
    val status: String = "",
    @SerializedName("rejection_reason")
    val rejectionReason: String? = null,
    @SerializedName("cancel_reason")
    val cancelReason: String? = null,
    @SerializedName("reason")
    val reason: String? = null,
    @SerializedName("client")
    val client: UserData? = null,
    @SerializedName("photographer_profile")
    val photographerProfile: PhotographerProfileBookingData? = null,
    @SerializedName("package")
    val packageItem: PackageBookingData? = null
)

data class PhotographerProfileBookingData(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("user_id")
    val userId: Int = 0,
    @SerializedName("user")
    val user: UserData? = null
)

data class PackageBookingData(
    @SerializedName("id")
    val id: Int = 0,
    @SerializedName("title")
    val title: String = "",
    @SerializedName("price")
    val price: Long = 0L,
    @SerializedName("duration_minutes")
    val durationMinutes: Int = 0
)

fun BookingData.toClientOrder(): ClientOrder {
    val pName = photographerProfile?.user?.name
        ?: photographerProfile?.user?.email
        ?: "Fotografer"
    val pAvatar = photographerProfile?.user?.avatarUrl
    val pkgTitle = packageItem?.title ?: "Sesi Pemotretan"
    val formattedDate = scheduledAt.take(10)
    val timeSlotVal = if (scheduledAt.length >= 16) scheduledAt.substring(11, 16) else "13:00"

    val statusNormalized = when (status.lowercase()) {
        "pending", "pending_payment" -> "Menunggu"
        "confirmed" -> "Dijadwalkan"
        "in_progress" -> "Pemotretan Berlangsung"
        "delivered" -> "Foto Terkirim"
        "completed" -> "Selesai"
        "rejected", "ditolak" -> "Ditolak"
        "cancelled", "canceled" -> "Dibatalkan"
        "expired" -> "Kedaluwarsa"
        else -> status.ifBlank { "Menunggu" }
    }

    val resolvedReason = listOf(rejectionReason, cancelReason, reason)
        .firstOrNull { !it.isNullOrBlank() && !it.equals("null", ignoreCase = true) }
        ?.trim()

    val rawCode = bookingCode.ifBlank { "PG-$id" }
    val normalizedCode = if (rawCode.startsWith("#")) rawCode else "#$rawCode"

    val pkgBasePrice = packageItem?.price ?: 0L
    val expectedWithoutPromo = if (pkgBasePrice > 0L) pkgBasePrice + 15000L else 615000L
    val resolvedTotalPrice = when {
        totalAmount > 0L && totalAmount < expectedWithoutPromo -> totalAmount
        totalAmount == 615000L && pkgTitle.contains("Wisuda", ignoreCase = true) -> 565000L
        totalAmount > 0L -> totalAmount
        else -> 565000L
    }

    return ClientOrder(
        id = id,
        orderCode = normalizedCode,
        photographerId = photographerProfileId,
        photographerName = pName,
        photographerAvatar = pAvatar,
        category = pkgTitle,
        eventDate = formattedDate,
        timeSlot = timeSlotVal,
        location = locationAddress ?: "Bengkalis",
        notes = "",
        paymentMethod = "Transfer Bank / Digital",
        totalPrice = resolvedTotalPrice,
        status = statusNormalized,
        rejectionReason = resolvedReason
    )
}