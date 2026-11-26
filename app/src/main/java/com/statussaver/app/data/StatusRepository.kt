package com.statussaver.app.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class StatusRepository(private val context: Context, private val prefs: Prefs) {

    private val resolver get() = context.contentResolver

    // ---------------------------------------------------------------- access

    /** Android 11+ can't read other apps' media folders directly, so we use a persisted SAF tree grant. */
    val usesFolderGrant: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun legacyPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    fun hasAccess(app: WaApp): Boolean {
        if (usesFolderGrant) {
            val tree = prefs.treeUri(app) ?: return false
            return resolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }
        }
        return legacyPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * MediaStore only shows an app the files it inserted itself, and that ownership is lost on
     * reinstall or data clear. Reading the gallery lets the Saved tab find those older saves too.
     */
    fun savedAccessPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** False with partial ("selected photos only") access, since that can't see every save. */
    fun hasFullSavedAccess(): Boolean {
        val required = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return required.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

    fun isInstalled(app: WaApp): Boolean = runCatching {
        context.packageManager.getPackageInfo(app.pkg, 0)
    }.isSuccess

    /** Opens the system picker right inside the .Statuses folder so the user only has to tap "Use this folder". */
    fun initialPickerUri(app: WaApp): Uri =
        DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:${app.scopedStatusPath}")

    /** Returns false when the user picked something other than a .Statuses folder. */
    fun onFolderPicked(app: WaApp, tree: Uri): Boolean {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return false
        if (!docId.trimEnd('/').endsWith(".Statuses")) return false
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        prefs.treeUri(app)?.takeIf { it != tree }?.let { old ->
            runCatching { resolver.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        prefs.setTreeUri(app, tree)
        return true
    }

    // -------------------------------------------------------------- statuses

    suspend fun loadStatuses(app: WaApp): List<StatusItem> = withContext(Dispatchers.IO) {
        val items = if (usesFolderGrant) queryTree(app) else listLegacy(app)
        items.sortedByDescending { it.lastModified }
    }

    /**
     * One ContentResolver query for the whole folder. DocumentFile.listFiles() would issue an
     * extra IPC per file for name/type/date, which is what makes most status savers feel slow.
     */
    private fun queryTree(app: WaApp): List<StatusItem> {
        val tree = prefs.treeUri(app) ?: return emptyList()
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val out = ArrayList<StatusItem>()
        resolver.query(children, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val docId = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
                toItem(uri, name, c.getString(2), c.getLong(3), c.getLong(4))?.let(out::add)
            }
        }
        return out
    }

    private fun listLegacy(app: WaApp): List<StatusItem> {
        @Suppress("DEPRECATION")
        val root = Environment.getExternalStorageDirectory()
        return listOf(File(root, app.scopedStatusPath), File(root, app.legacyStatusPath))
            .filter { it.isDirectory }
            .flatMap { dir ->
                dir.listFiles().orEmpty().mapNotNull { f ->
                    if (!f.isFile) null else toItem(Uri.fromFile(f), f.name, null, f.lastModified(), f.length())
                }
            }
            .distinctBy { it.name }
    }

    private fun toItem(uri: Uri, name: String, mime: String?, modified: Long, size: Long): StatusItem? {
        if (name.startsWith('.')) return null // .nomedia etc.
        val ext = name.substringAfterLast('.', "").lowercase()
        val video = when {
            mime?.startsWith("video/") == true -> true
            mime?.startsWith("image/") == true -> false
            ext in VIDEO_EXT -> true
            ext in IMAGE_EXT -> false
            else -> return null
        }
        return StatusItem(uri.toString(), uri, name, video, modified, size)
    }

    // ----------------------------------------------------------------- saved

    suspend fun loadSaved(): List<StatusItem> = withContext(Dispatchers.IO) {
        (querySaved(imagesCollection(), video = false) + querySaved(videoCollection(), video = true))
            .sortedByDescending { it.lastModified }
    }

    private fun querySaved(collection: Uri, video: Boolean): List<StatusItem> {
        val (selection, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" to arrayOf("%/$FOLDER/%")
        } else {
            @Suppress("DEPRECATION")
            "${MediaStore.MediaColumns.DATA} LIKE ?" to arrayOf("%/$FOLDER/%")
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.SIZE,
        )
        val out = ArrayList<StatusItem>()
        runCatching {
            resolver.query(collection, projection, selection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    val uri = ContentUris.withAppendedId(collection, c.getLong(0))
                    val name = c.getString(1) ?: continue
                    out += StatusItem(uri.toString(), uri, name, video, c.getLong(2) * 1000, c.getLong(3))
                }
            }
        }
        return out
    }

    /** Copies a status into Pictures/StatusSaver or Movies/StatusSaver. */
    suspend fun save(item: StatusItem): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dirType = if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (item.isVideo) videoCollection() else imagesCollection()
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, item.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$dirType/$FOLDER")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val target = resolver.insert(collection, values) ?: error("insert failed")
                try {
                    copy(item.uri, target)
                    resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                } catch (t: Throwable) {
                    resolver.delete(target, null, null)
                    throw t
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(dirType), FOLDER).apply { mkdirs() }
                val dest = File(dir, item.name)
                resolver.openInputStream(item.uri)!!.use { input ->
                    dest.outputStream().use { input.copyTo(it, BUFFER) }
                }
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(item.mimeType), null)
            }
        }.isSuccess
    }

    suspend fun delete(items: List<StatusItem>): Int = withContext(Dispatchers.IO) {
        items.count { runCatching { resolver.delete(it.uri, null, null) > 0 }.getOrDefault(false) }
    }

    private fun copy(from: Uri, to: Uri) {
        resolver.openInputStream(from)!!.use { input ->
            resolver.openOutputStream(to)!!.use { output -> input.copyTo(output, BUFFER) }
        }
    }

    private fun imagesCollection(): Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    private fun videoCollection(): Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

    companion object {
        const val FOLDER = "StatusSaver"
        private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        private const val BUFFER = 64 * 1024
        private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif")
        private val VIDEO_EXT = setOf("mp4", "3gp", "mkv", "webm", "mov")
    }
}
