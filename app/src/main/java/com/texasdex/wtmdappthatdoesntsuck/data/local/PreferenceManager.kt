package com.texasdex.wtmdappthatdoesntsuck.data.local

import android.content.Context
import com.texasdex.wtmdappthatdoesntsuck.data.api.WTMDService

class PreferenceManager(context: Context) {
    private val prefs = context.getSharedPreferences("wtmd_prefs", Context.MODE_PRIVATE)

    fun getApiUrl(): String {
        return prefs.getString("api_url", WTMDService.DEFAULT_URL) ?: WTMDService.DEFAULT_URL
    }

    fun setApiUrl(url: String) {
        prefs.edit().putString("api_url", url).apply()
    }

    fun getPreferredService(): String {
        return prefs.getString("preferred_service", "NOT_SET") ?: "NOT_SET"
    }

    fun setPreferredService(service: String) {
        prefs.edit().putString("preferred_service", service).apply()
    }

    fun getWebDavUrl(): String = prefs.getString("webdav_url", "") ?: ""
    fun setWebDavUrl(url: String) = prefs.edit().putString("webdav_url", url).apply()

    fun getWebDavUser(): String = prefs.getString("webdav_user", "") ?: ""
    fun setWebDavUser(user: String) = prefs.edit().putString("webdav_user", user).apply()

    fun getWebDavPass(): String = prefs.getString("webdav_pass", "") ?: ""
    fun setWebDavPass(pass: String) = prefs.edit().putString("webdav_pass", pass).apply()

    fun getWebDavEncryptionKey(): String = prefs.getString("webdav_enc_key", "") ?: ""
    fun setWebDavEncryptionKey(key: String) = prefs.edit().putString("webdav_enc_key", key).apply()

    fun getWebDavCertAlias(): String? = prefs.getString("webdav_cert_alias", null)
    fun setWebDavCertAlias(alias: String?) {
        if (alias == null) {
            prefs.edit().remove("webdav_cert_alias").apply()
        } else {
            prefs.edit().putString("webdav_cert_alias", alias).apply()
        }
    }

    fun isWebDavEnabled(): Boolean = prefs.getBoolean("webdav_enabled", false)
    fun setWebDavEnabled(enabled: Boolean) = prefs.edit().putBoolean("webdav_enabled", enabled).apply()

    fun isWebDavInfoExpanded(): Boolean = prefs.getBoolean("webdav_info_expanded", true)
    fun setWebDavInfoExpanded(expanded: Boolean) = prefs.edit().putBoolean("webdav_info_expanded", expanded).apply()

    fun getWebDavError(): String? = prefs.getString("webdav_error", null)
    fun setWebDavError(error: String?) = prefs.edit().putString("webdav_error", error).apply()

    fun hasAcceptedUrlLookupWarning(): Boolean = prefs.getBoolean("accepted_url_lookup_warning", false)
    fun setHasAcceptedUrlLookupWarning(accepted: Boolean) = prefs.edit().putBoolean("accepted_url_lookup_warning", accepted).apply()
}
