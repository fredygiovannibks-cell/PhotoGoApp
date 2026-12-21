package id.ac.polbeng.erikaardini.photogoapp

import com.google.gson.annotations.SerializedName

data class LoginRequest(
    @SerializedName("email")
    val email: String,
    @SerializedName("password")
    val password: String
)

data class RegisterRequest(
    @SerializedName("name")
    val name: String,
    @SerializedName("email")
    val email: String,
    @SerializedName("password")
    val password: String,
    @SerializedName("phone")
    val phone: String,
    @SerializedName("role")
    val role: String = "client"
)

data class AuthResponse(
    @SerializedName("success")
    val success: Boolean = false,
    @SerializedName("status")
    val status: Boolean? = null,
    @SerializedName("message")
    val message: String? = null,
    @SerializedName(value = "token", alternate = ["access_token", "plainTextToken"])
    val token: String? = null,
    @SerializedName("data")
    val data: AuthData? = null
)

data class AuthData(
    @SerializedName(value = "token", alternate = ["access_token", "plainTextToken"])
    val token: String? = null,
    @SerializedName("token_type")
    val tokenType: String? = null,
    @SerializedName("user")
    val user: UserData? = null,
    @SerializedName("verification_status")
    val verificationStatus: String? = null,
    @SerializedName("photographer_profile")
    val photographerProfile: PhotographerProfileData? = null
)

data class PhotographerProfileData(
    @SerializedName("id")
    val id: Int? = null,
    @SerializedName("user_id")
    val userId: Int? = null,
    @SerializedName("verification_status")
    val verificationStatus: String? = null
)

data class UserData(
    @SerializedName("id")
    val id: Int? = null,
    @SerializedName("id_user")
    val idUserAlt: Int? = null,
    @SerializedName("name")
    val name: String? = null,
    @SerializedName("email")
    val email: String? = null,
    @SerializedName("role")
    val role: String? = null,
    @SerializedName("phone")
    val phone: String? = null,
    @SerializedName("avatar_url")
    val avatarUrl: String? = null
) {
    val idResolved: Int get() = id ?: idUserAlt ?: -1
}
