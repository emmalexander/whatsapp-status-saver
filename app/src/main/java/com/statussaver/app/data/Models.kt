package com.statussaver.app.data

import android.net.Uri
import androidx.compose.runtime.Immutable

/** The two WhatsApp flavours whose statuses we can read. */
enum class WaApp(val pkg: String, val label: String, private val mediaDir: String) {
    WHATSAPP("com.whatsapp", "WhatsApp", "WhatsApp"),
    BUSINESS("com.whatsapp.w4b", "WA Business", "WhatsApp Business");

    /** Scoped-storage location (WhatsApp 2.21+). Relative to primary external storage. */
    val scopedStatusPath: String get() = "Android/media/$pkg/$mediaDir/Media/.Statuses"

    /** Pre-2021 location, still present on some older installs. */
    val legacyStatusPath: String get() = "$mediaDir/Media/.Statuses"
}

enum class MediaFilter(val label: String) {
    ALL("All"), PHOTOS("Photos"), VIDEOS("Videos");

    fun matches(item: StatusItem): Boolean = when (this) {
        ALL -> true
        PHOTOS -> !item.isVideo
        VIDEOS -> item.isVideo
    }
}

@Immutable
data class StatusItem(
    /** Stable key for lists: the uri string. */
    val id: String,
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val lastModified: Long,
    val size: Long,
) {
    val mimeType: String
        get() = when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "3gp" -> "video/3gpp"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            else -> if (isVideo) "video/mp4" else "image/jpeg"
        }
}
