package com.statussaver.app.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object Sharing {

    /** Shares items via the system sheet, or straight to [targetPackage] (e.g. WhatsApp for reposting). */
    fun share(context: Context, items: List<StatusItem>, targetPackage: String? = null) {
        if (items.isEmpty()) return
        val uris = items.map { shareableUri(context, it.uri) }
        val mime = when {
            items.all { it.isVideo } -> "video/*"
            items.none { it.isVideo } -> "image/*"
            else -> "*/*"
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }.apply {
            type = mime
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (targetPackage != null) {
            try {
                context.startActivity(Intent(intent).setPackage(targetPackage))
                return
            } catch (_: ActivityNotFoundException) {
                // Fall through to the chooser.
            }
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    private fun shareableUri(context: Context, uri: Uri): Uri =
        if (uri.scheme == "file") {
            FileProvider.getUriForFile(context, "${context.packageName}.files", File(uri.path!!))
        } else {
            uri
        }
}
