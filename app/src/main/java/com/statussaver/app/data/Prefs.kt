package com.statussaver.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("status_saver", Context.MODE_PRIVATE)

    fun treeUri(app: WaApp): Uri? = sp.getString("tree_${app.name}", null)?.let(Uri::parse)

    fun setTreeUri(app: WaApp, uri: Uri) = sp.edit { putString("tree_${app.name}", uri.toString()) }

    var selectedApp: WaApp
        get() = runCatching { WaApp.valueOf(sp.getString("app", null) ?: "") }
            .getOrDefault(WaApp.WHATSAPP)
        set(value) = sp.edit { putString("app", value.name) }

    var savedBannerDismissed: Boolean
        get() = sp.getBoolean("saved_banner_dismissed", false)
        set(value) = sp.edit { putBoolean("saved_banner_dismissed", value) }

    var dynamicColor: Boolean
        get() = sp.getBoolean("dynamic_color", false)
        set(value) = sp.edit { putBoolean("dynamic_color", value) }
}
