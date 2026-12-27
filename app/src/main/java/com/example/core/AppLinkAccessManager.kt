package com.example.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.model.LatLon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLEncoder

data class DeepLinkDestination(
    val position: LatLon,
    val label: String,
    val zoom: Double
)

data class AppLinkAccessState(
    val hasAccess: Boolean = true,
    val strictLinkOnlyMode: Boolean = false,
    val unlockedViaLink: Boolean = false,
    val guestSessionActive: Boolean = false,
    val activeInviteCode: String = AppLinkAccessManager.DEFAULT_INVITE_CODE,
    val pendingDestination: DeepLinkDestination? = null,
    val lastVerifiedUrl: String? = null
)

object AppLinkAccessManager {
    const val SHARED_APP_URL = "https://ais-pre-4qt3e4fhbjpi253kykasse-304777719891.europe-west2.run.app"
    const val DEV_APP_URL = "https://ais-dev-4qt3e4fhbjpi253kykasse-304777719891.europe-west2.run.app"
    const val CUSTOM_SCHEME_BASE = "geomap://open"
    const val DEFAULT_INVITE_CODE = "GEOMAP-PASS"

    private const val PREFS_NAME = "geomap_link_access_prefs"
    private const val KEY_UNLOCKED_BY_LINK = "unlocked_by_link"
    private const val KEY_STRICT_LINK_ONLY = "strict_link_only"
    private const val KEY_GUEST_SESSION = "guest_session_active"
    private const val KEY_INVITE_CODE = "active_invite_code"
    private const val KEY_LAST_LINK = "last_verified_link"

    private val ALLOWED_HOSTS = setOf(
        "ais-pre-4qt3e4fhbjpi253kykasse-304777719891.europe-west2.run.app",
        "ais-dev-4qt3e4fhbjpi253kykasse-304777719891.europe-west2.run.app"
    )

    private val _state = MutableStateFlow(AppLinkAccessState())
    val state: StateFlow<AppLinkAccessState> = _state.asStateFlow()

    fun init(context: Context, launchIntent: Intent?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val strict = prefs.getBoolean(KEY_STRICT_LINK_ONLY, false)
        val unlockedViaLink = prefs.getBoolean(KEY_UNLOCKED_BY_LINK, false)
        val guestActive = prefs.getBoolean(KEY_GUEST_SESSION, false)
        val code = prefs.getString(KEY_INVITE_CODE, DEFAULT_INVITE_CODE) ?: DEFAULT_INVITE_CODE
        val lastUrl = prefs.getString(KEY_LAST_LINK, null)

        _state.value = AppLinkAccessState(
            hasAccess = !strict || unlockedViaLink,
            strictLinkOnlyMode = strict,
            unlockedViaLink = unlockedViaLink,
            guestSessionActive = guestActive,
            activeInviteCode = code,
            lastVerifiedUrl = lastUrl
        )

        handleIncomingIntent(context, launchIntent)
    }

    fun enterGuestMode(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_GUEST_SESSION, true).apply()
        _state.value = _state.value.copy(guestSessionActive = true)
    }

    fun exitGuestMode(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_GUEST_SESSION, false).apply()
        _state.value = _state.value.copy(guestSessionActive = false)
    }

    fun handleIncomingIntent(context: Context, intent: Intent?): Boolean {
        val data = intent?.data ?: return false
        return verifyAndApplyUri(context, data)
    }

    fun verifyInputLinkOrCode(context: Context, rawInput: String): Result<String> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Paste the GeoMap AI app link or invite code."))
        }

        // Direct invite code match
        if (trimmed.equals(_state.value.activeInviteCode, ignoreCase = true) ||
            trimmed.equals(DEFAULT_INVITE_CODE, ignoreCase = true)
        ) {
            markUnlockedViaLink(context, SHARED_APP_URL)
            return Result.success("Access unlocked with GeoMap AI pass.")
        }

        val normalized = if (!trimmed.contains("://")) "https://$trimmed" else trimmed
        val uri = try {
            Uri.parse(normalized)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("Unrecognized link format."))
        }

        return if (verifyAndApplyUri(context, uri)) {
            Result.success("App link verified — welcome to GeoMap AI!")
        } else {
            Result.failure(IllegalArgumentException("This link is not an authorized GeoMap AI app link."))
        }
    }

    private fun verifyAndApplyUri(context: Context, uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val inviteParam = uri.getQueryParameter("invite") ?: uri.getQueryParameter("access")

        val isAuthorizedScheme = scheme == "geomap" && (host == "open" || host == "app")
        val isAuthorizedWebHost = (scheme == "https" || scheme == "http") && host in ALLOWED_HOSTS
        val hasValidInviteToken = !inviteParam.isNullOrBlank() && (
            inviteParam.equals(_state.value.activeInviteCode, ignoreCase = true) ||
                inviteParam.equals(DEFAULT_INVITE_CODE, ignoreCase = true)
            )

        if (!isAuthorizedScheme && !isAuthorizedWebHost && !hasValidInviteToken) {
            return false
        }

        val lat = uri.getQueryParameter("lat")?.toDoubleOrNull()
        val lon = uri.getQueryParameter("lon")?.toDoubleOrNull()
        val zoom = uri.getQueryParameter("z")?.toDoubleOrNull()?.coerceIn(2.0, 18.5) ?: 15.0
        val label = uri.getQueryParameter("label")?.take(80)?.ifBlank { "Shared Spot" } ?: "Shared Spot"

        val destination = if (lat != null && lon != null && lat in -85.0..85.0 && lon in -180.0..180.0) {
            DeepLinkDestination(LatLon(lat, lon), label, zoom)
        } else {
            null
        }

        markUnlockedViaLink(context, uri.toString(), destination)
        return true
    }

    private fun markUnlockedViaLink(
        context: Context,
        verifiedUrl: String,
        destination: DeepLinkDestination? = null
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_UNLOCKED_BY_LINK, true)
            .putString(KEY_LAST_LINK, verifiedUrl)
            .apply()

        _state.value = _state.value.copy(
            hasAccess = true,
            unlockedViaLink = true,
            lastVerifiedUrl = verifiedUrl,
            pendingDestination = destination ?: _state.value.pendingDestination
        )
    }

    fun setStrictLinkOnlyMode(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_STRICT_LINK_ONLY, enabled).apply()
        val unlocked = _state.value.unlockedViaLink
        _state.value = _state.value.copy(
            strictLinkOnlyMode = enabled,
            hasAccess = !enabled || unlocked
        )
    }

    fun lockForLinkVerification(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_STRICT_LINK_ONLY, true)
            .putBoolean(KEY_UNLOCKED_BY_LINK, false)
            .apply()
        _state.value = _state.value.copy(
            strictLinkOnlyMode = true,
            unlockedViaLink = false,
            hasAccess = false
        )
    }

    fun consumePendingDestination(): DeepLinkDestination? {
        val dest = _state.value.pendingDestination ?: return null
        _state.value = _state.value.copy(pendingDestination = null)
        return dest
    }

    fun buildAppInviteLink(
        position: LatLon? = null,
        label: String? = null,
        zoom: Double? = null
    ): String {
        val code = _state.value.activeInviteCode
        return if (position != null) {
            val encodedLabel = URLEncoder.encode(label.orEmpty().ifBlank { "Shared Location" }, "UTF-8")
            val zStr = String.format(java.util.Locale.US, "%.1f", zoom ?: 14.8)
            "$SHARED_APP_URL/?invite=$code&lat=${position.lat}&lon=${position.lon}&z=$zStr&label=$encodedLabel"
        } else {
            "$SHARED_APP_URL/?invite=$code"
        }
    }

    fun buildDirectAppDeepLink(
        position: LatLon? = null,
        label: String? = null,
        zoom: Double? = null
    ): String {
        val code = _state.value.activeInviteCode
        return if (position != null) {
            val encodedLabel = URLEncoder.encode(label.orEmpty().ifBlank { "Shared Location" }, "UTF-8")
            val zStr = String.format(java.util.Locale.US, "%.1f", zoom ?: 14.8)
            "$CUSTOM_SCHEME_BASE?invite=$code&lat=${position.lat}&lon=${position.lon}&z=$zStr&label=$encodedLabel"
        } else {
            "$CUSTOM_SCHEME_BASE?invite=$code"
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareInviteLink(
        context: Context,
        position: LatLon? = null,
        spotLabel: String? = null,
        zoom: Double? = null
    ) {
        val webLink = buildAppInviteLink(position, spotLabel, zoom)
        val appDeepLink = buildDirectAppDeepLink(position, spotLabel, zoom)
        val message = buildString {
            if (spotLabel != null && position != null) {
                append("Open \"$spotLabel\" in GeoMap AI:\n$webLink\n\nDirect App Link:\n$appDeepLink")
            } else {
                append("You're invited to open GeoMap AI! Anyone with this link can open the app:\n$webLink\n\nDirect App Link:\n$appDeepLink")
            }
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "GeoMap AI Invite Link")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(shareIntent, "Share GeoMap AI Link").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
