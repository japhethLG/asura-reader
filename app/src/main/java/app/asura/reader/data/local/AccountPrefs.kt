package app.asura.reader.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AccountSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: Long,
    val username: String,
    val email: String,
    val avatarUrl: String,
    val role: String,
    val hasPremium: Boolean,
    val syncedAt: Long = 0L,
    val tokenFeaturesDisabled: Boolean = false,
    val emailVerified: Boolean = true,
)

class AccountPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("account_prefs", Context.MODE_PRIVATE)
    private val _session = MutableStateFlow(read())
    val session: StateFlow<AccountSession?> = _session.asStateFlow()

    val current: AccountSession? get() = _session.value

    private fun read(): AccountSession? {
        val access = prefs.getString(KEY_ACCESS, null).orEmpty()
        val refresh = prefs.getString(KEY_REFRESH, null).orEmpty()
        if (access.isBlank() && refresh.isBlank()) return null
        return AccountSession(
            accessToken = access,
            refreshToken = refresh,
            userId = prefs.getLong(KEY_USER_ID, 0L),
            username = prefs.getString(KEY_USERNAME, null).orEmpty(),
            email = prefs.getString(KEY_EMAIL, null).orEmpty(),
            avatarUrl = prefs.getString(KEY_AVATAR, null).orEmpty(),
            role = prefs.getString(KEY_ROLE, null).orEmpty(),
            hasPremium = prefs.getBoolean(KEY_PREMIUM, false),
            syncedAt = prefs.getLong(KEY_SYNCED_AT, 0L),
            tokenFeaturesDisabled = prefs.getBoolean(KEY_TOKEN_DISABLED, false),
            emailVerified = prefs.getBoolean(KEY_EMAIL_VERIFIED, true),
        )
    }

    fun save(session: AccountSession) {
        _session.value = session
        prefs.edit()
            .putString(KEY_ACCESS, session.accessToken)
            .putString(KEY_REFRESH, session.refreshToken)
            .putLong(KEY_USER_ID, session.userId)
            .putString(KEY_USERNAME, session.username)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_AVATAR, session.avatarUrl)
            .putString(KEY_ROLE, session.role)
            .putBoolean(KEY_PREMIUM, session.hasPremium)
            .putLong(KEY_SYNCED_AT, session.syncedAt)
            .putBoolean(KEY_TOKEN_DISABLED, session.tokenFeaturesDisabled)
            .putBoolean(KEY_EMAIL_VERIFIED, session.emailVerified)
            .apply()
    }

    fun markSynced(timestamp: Long = System.currentTimeMillis()) {
        val cur = _session.value ?: return
        save(cur.copy(syncedAt = timestamp))
    }

    fun clear() {
        _session.value = null
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        private const val KEY_EMAIL = "email"
        private const val KEY_AVATAR = "avatar_url"
        private const val KEY_ROLE = "role"
        private const val KEY_PREMIUM = "has_premium"
        private const val KEY_SYNCED_AT = "synced_at"
        private const val KEY_TOKEN_DISABLED = "token_features_disabled"
        private const val KEY_EMAIL_VERIFIED = "email_verified"
    }
}
