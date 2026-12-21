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
        "cancelled", "canceled" -> "Dibatalkan"
        "expired" -> "Kedaluwarsa"
        else -> status.ifBlank { "Menunggu" }
    }

    val rawCode = bookingCode.ifBlank { "PG-$id" }
    val normalizedCode = if (rawCode.startsWith("#")) rawCode else "#$rawCode"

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
        totalPrice = totalAmount,
        status = statusNormalized
    )
}