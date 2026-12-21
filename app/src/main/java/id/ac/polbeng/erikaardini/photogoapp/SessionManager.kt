package id.ac.polbeng.erikaardini.photogoapp

import android.app.Activity
import android.content.Context
import android.content.Intent

object SessionManager {
    private const val PREFS_NAME = "photogo_prefs"
    private const val KEY_PROFILE_ID = "profile_id"
    private const val KEY_USER_NAME = "user_name"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_ROLE = "role"
    private const val KEY_AUTH_TOKEN = "auth_token"
    private const val KEY_LEGACY_TOKEN = "token"

    @Volatile
    private var cachedToken: String? = null

    private fun normalizeToken(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val withoutPrefix = if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            trimmed
        }
        return withoutPrefix.takeIf { it.isNotEmpty() }
    }

    fun saveAuthToken(context: Context, token: String?) {
        val normalized = normalizeToken(token) ?: return
        cachedToken = normalized
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_AUTH_TOKEN, normalized)
            .remove(KEY_LEGACY_TOKEN)
            .apply()
    }

    fun getAuthToken(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = normalizeToken(
            prefs.getString(KEY_AUTH_TOKEN, null)
                ?: prefs.getString(KEY_LEGACY_TOKEN, null)
        )
        if (stored != null) {
            cachedToken = stored
            return stored
        }
        return cachedToken
    }

    fun getCachedToken(): String? = cachedToken

    fun savePhotographerSession(
        context: Context,
        profileId: Int,
        userName: String,
        userId: Int = -1,
        role: String = "photographer",
        token: String? = null
    ) {
        val validProfileId = if (profileId > 0) profileId else -1
        val validName = userName.trim().ifBlank { "Fotografer" }

        val editor = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_PROFILE_ID, validProfileId)
            .putString(KEY_USER_NAME, validName)
            .putString(KEY_ROLE, role)

        if (userId > 0) {
            editor.putInt(KEY_USER_ID, userId)
        }
        val normalized = normalizeToken(token)
        if (normalized != null) {
            cachedToken = normalized
            editor.putString(KEY_AUTH_TOKEN, normalized)
            editor.remove(KEY_LEGACY_TOKEN)
        }

        editor.apply()
    }

    fun saveUserSession(
        context: Context,
        userName: String,
        userId: Int = -1,
        role: String = "client",
        token: String? = null
    ) {
        val cleanName = userName.trim()
        val editor = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ROLE, role)

        if (cleanName.isNotEmpty()) {
            editor.putString(KEY_USER_NAME, cleanName)
        }
        if (userId > 0) {
            editor.putInt(KEY_USER_ID, userId)
        }
        val normalized = normalizeToken(token)
        if (normalized != null) {
            cachedToken = normalized
            editor.putString(KEY_AUTH_TOKEN, normalized)
            editor.remove(KEY_LEGACY_TOKEN)
        }

        editor.apply()
    }

    fun getProfileId(context: Context, intentProfileId: Int = -1): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (intentProfileId > 0) {
            prefs.edit().putInt(KEY_PROFILE_ID, intentProfileId).apply()
            return intentProfileId
        }
        val saved = prefs.getInt(KEY_PROFILE_ID, -1)
        return if (saved > 0) saved else -1
    }

    fun getUserName(context: Context, intentUserName: String? = null): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fromIntent = intentUserName?.trim()?.takeIf { it.isNotEmpty() }
        if (fromIntent != null) {
            prefs.edit().putString(KEY_USER_NAME, fromIntent).apply()
            return fromIntent
        }

        val saved = prefs.getString(KEY_USER_NAME, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        return saved ?: "Fotografer"
    }

    fun navigateToPhotographerTab(
        activity: Activity,
        targetActivity: Class<out Activity>,
        profileId: Int,
        userName: String
    ) {
        val resolvedId = getProfileId(activity, profileId)
        val resolvedName = getUserName(activity, userName)
        if (resolvedId > 0) {
            savePhotographerSession(activity, resolvedId, resolvedName)
        }

        val intent = Intent(activity, targetActivity).apply {
            putExtra("EXTRA_PROFILE_ID", resolvedId)
            putExtra("EXTRA_USER_NAME", resolvedName)
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        activity.startActivity(intent)
        activity.overridePendingTransition(0, 0)
    }

    fun clearSession(context: Context) {
        cachedToken = null
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
