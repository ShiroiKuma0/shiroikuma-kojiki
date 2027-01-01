/*
 * Copyright 2026 RethinkDNS and its authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.celzero.bravedns.customui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.util.LruCache
import android.util.Size
import android.webkit.MimeTypeMap
import androidx.core.graphics.drawable.toBitmap
import androidx.documentfile.provider.DocumentFile
import com.celzero.bravedns.R
import java.io.File
import java.util.Locale

/**
 * Fork (白い熊 考直): what the file dialog ([KojikiFileDialog]) knows of the disk — paths and their
 * steps, the order of a list, the storages and the directories used last, the settings that stay as
 * they were left. After 白い熊 自由作業盤's `FileDialogPaths`.
 */
object KojikiFiles {

    enum class Form { DIRECTORY, OPEN, OPEN_SEVERAL, SAVE }

    /** How the list is laid out. The names are stored: never rename. */
    enum class Look(val label: Int, val icon: Int) {
        COLUMNS(R.string.kojiki_fd_look_columns, R.drawable.ic_kojiki_fd_look_columns),
        LIST(R.string.kojiki_fd_look_list, R.drawable.ic_kojiki_fd_look_list),
        COMPACT(R.string.kojiki_fd_look_compact, R.drawable.ic_kojiki_fd_look_compact),
        TILES(R.string.kojiki_fd_look_tiles, R.drawable.ic_kojiki_fd_look_tiles),
        LARGE_TILES(R.string.kojiki_fd_look_large_tiles, R.drawable.ic_kojiki_fd_look_large_tiles);

        val tiles: Boolean get() = this == TILES || this == LARGE_TILES
    }

    /** The order of the list; directories always come first. The names are stored: never rename. */
    enum class Order(val label: Int, val icon: Int) {
        NAME(R.string.kojiki_fd_order_name, R.drawable.ic_kojiki_fd_order_name),
        NEWEST(R.string.kojiki_fd_order_newest, R.drawable.ic_kojiki_fd_order_newest),
        SIZE(R.string.kojiki_fd_order_size, R.drawable.ic_kojiki_fd_order_size),
        KIND(R.string.kojiki_fd_order_kind, R.drawable.ic_kojiki_fd_order_kind)
    }

    /** What a file is, by the end of its name. */
    enum class Kind(val label: Int, val icon: Int, val role: String) {
        PICTURES(R.string.kojiki_fd_kind_pictures, R.drawable.ic_kojiki_fd_picture, "file_kind_picture"),
        VIDEOS(R.string.kojiki_fd_kind_videos, R.drawable.ic_kojiki_fd_video, "file_kind_video"),
        SOUND(R.string.kojiki_fd_kind_sound, R.drawable.ic_kojiki_fd_sound, "file_kind_sound"),
        DOCUMENTS(R.string.kojiki_fd_kind_documents, R.drawable.ic_kojiki_fd_text, "file_kind_document"),
        ARCHIVES(R.string.kojiki_fd_kind_archives, R.drawable.ic_kojiki_fd_archive, "file_kind_archive"),
        APPS(R.string.kojiki_fd_kind_apps, R.drawable.ic_kojiki_fd_package, "file_kind_package"),
        DIRECTORIES(R.string.kojiki_fd_kind_directories, R.drawable.ic_kojiki_fd_directory, "file_kind_directory"),
        OTHER(R.string.kojiki_fd_kind_other, R.drawable.ic_kojiki_fd_file, "file_kind_other")
    }

    /** One entry of the list. Date and size are asked for once, when they are first needed. */
    class Entry(val path: String, val name: String, val isDirectory: Boolean) {
        val modified: Long by lazy(LazyThreadSafetyMode.PUBLICATION) { File(path).lastModified() }
        val size: Long by lazy(LazyThreadSafetyMode.PUBLICATION) { if (isDirectory) 0L else File(path).length() }
        val kind: Kind get() = if (isDirectory) Kind.DIRECTORIES else kindOf(name)
    }

    /** A place to jump to: a storage, or a directory used lately. No name = the phone's own storage. */
    class Place(val path: String, val name: String, val storage: Boolean)

    class Storage(val total: Long, val free: Long)

    // ---- names and paths -----------------------------------------------------------------------

    private val EMULATED = Regex("^/storage/emulated/\\d+")
    private val VOLUME = Regex("^/storage/[^/]+")
    private const val HOME = "/sdcard"

    /** Where the steps of [path] begin: the phone's own storage, another volume, or the very top. */
    fun rootOf(path: String): String = when {
        path == HOME || path.startsWith("$HOME/") -> HOME
        else -> (EMULATED.find(path) ?: VOLUME.find(path).takeIf { !path.startsWith("/storage/emulated") })
            ?.value?.takeIf { path.length == it.length || path[it.length] == '/' } ?: "/"
    }

    fun isInternal(root: String): Boolean = root == HOME || EMULATED.matches(root)

    /** The steps below the root of [path], each with the path it leads to. */
    fun steps(path: String): List<Pair<String, String>> {
        val root = rootOf(path)
        var at = root.trimEnd('/')
        return path.removePrefix(root).split('/').filter { it.isNotEmpty() }.map { name -> at = "$at/$name"; name to at }
    }

    /** A size in the unit that keeps it short: “58.60 GB”. */
    fun size(bytes: Long): String {
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.coerceAtLeast(0).toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) { value /= 1024; unit++ }
        return if (unit == 0) "${bytes.coerceAtLeast(0)} B" else String.format(Locale.ROOT, "%.2f %s", value, units[unit])
    }

    /** What a name ends in, in small letters: “jpg”; empty where it ends in nothing. */
    fun ending(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    private val PICTURE = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "svg")
    private val VIDEO = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v")
    private val AUDIO = setOf("mp3", "flac", "ogg", "opus", "m4a", "wav", "aac", "wma")
    private val PACKAGE = setOf("apk", "apks", "xapk")
    private val ARCHIVE = setOf("zip", "7z", "rar", "tar", "gz", "xz", "bz2", "zst")
    private val FONT = setOf("ttf", "otf")
    private val TEXT = setOf(
        "txt", "md", "org", "json", "xml", "html", "htm", "csv", "tsv", "yaml", "yml", "ini", "conf", "srt")
    private val DOCUMENT = TEXT + setOf("pdf", "epub", "doc", "docx", "odt", "xls", "xlsx", "ods", "ppt", "pptx", "odp", "rtf", "djvu")

    fun kindOf(name: String): Kind = when (ending(name)) {
        in PICTURE -> Kind.PICTURES
        in VIDEO -> Kind.VIDEOS
        in AUDIO -> Kind.SOUND
        in PACKAGE -> Kind.APPS
        in ARCHIVE -> Kind.ARCHIVES
        in DOCUMENT -> Kind.DOCUMENTS
        else -> Kind.OTHER
    }

    /** The icon of a file, by what its name ends in. */
    fun iconOf(name: String): Int = when (val e = ending(name)) {
        "pdf" -> R.drawable.ic_kojiki_fd_pdf
        in FONT -> R.drawable.ic_kojiki_fd_font
        in TEXT -> R.drawable.ic_kojiki_fd_text
        in DOCUMENT -> if (e.isEmpty()) R.drawable.ic_kojiki_fd_file else R.drawable.ic_kojiki_fd_text
        else -> kindOf(name).icon
    }

    /** The MIME type of a file, by the end of its name; null where the phone knows none. */
    fun mimeOf(name: String): String? =
        ending(name).takeIf { it.isNotEmpty() }?.let(MimeTypeMap.getSingleton()::getMimeTypeFromExtension)

    /**
     * Whether a file may be taken: by its ending where [endings] are given, else by its MIME type
     * among [mimes]. A file whose type is not known is never held back by the types.
     */
    fun fits(name: String, mimes: List<String>, endings: List<String>): Boolean {
        if (endings.isNotEmpty()) return ending(name) in endings
        val mime = mimeOf(name) ?: return true
        return mimes.isEmpty() || mimes.any { it == "*/*" || it == mime || (it.endsWith("/*") && mime.startsWith(it.dropLast(1))) }
    }

    fun onlyPictures(mimes: List<String>): Boolean =
        mimes.isNotEmpty() && mimes.all { it.startsWith("image/") || it.startsWith("video/") }

    /** True where [name] can be the name of a file: something, in one piece. */
    fun isName(name: String): Boolean = name.isNotBlank() && '/' !in name && name.trim() != "." && name.trim() != ".."

    /** A path as it is typed or pasted, made plain: no blanks around it, no “file:” before it, no “/” after it. */
    fun typed(text: String): String = text.trim().removePrefix("file://").let { if (it.length > 1) it.trimEnd('/') else it }

    /** Directories first, then in [order]. */
    fun comparator(order: Order): Comparator<Entry> {
        val byName = compareBy<Entry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        val within = when (order) {
            Order.NAME -> byName
            Order.NEWEST -> compareByDescending<Entry> { it.modified }.then(byName)
            Order.SIZE -> compareByDescending<Entry> { it.size }.then(byName)
            Order.KIND -> compareBy<Entry> { if (it.isDirectory) "" else ending(it.name) }.then(byName)
        }
        return compareBy<Entry> { !it.isDirectory }.then(within)
    }

    // ---- the disk ------------------------------------------------------------------------------

    /** True where the app may read and write every path, which the dialog lives on. */
    fun allFiles(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /** The entries of [directory], dates and sizes read; null where it cannot be read. Off the main thread. */
    fun read(directory: File): List<Entry>? =
        directory.listFiles()?.map { f -> Entry(f.path, f.name, f.isDirectory).also { it.modified; it.size } }

    fun storage(directory: File): Storage? =
        runCatching { StatFs(directory.path).let { Storage(it.totalBytes, it.availableBytes) } }.getOrNull()?.takeIf { it.total > 0 }

    /** The directory to begin in: [start], or the nearest one above it that exists. */
    fun startIn(start: String): File {
        var at: File? = File(start.ifBlank { HOME })
        while (at != null && !at.isDirectory) at = at.parentFile
        return at?.takeIf { it.path != "/" } ?: File(HOME)
    }

    /** Every storage in the phone, its own first, then the directories used last that are still there. */
    fun places(context: Context, here: String): List<Place> {
        val storages = ArrayList<Place>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) runCatching {
            for (volume in context.getSystemService(StorageManager::class.java).storageVolumes) {
                if (volume.state != Environment.MEDIA_MOUNTED && volume.state != Environment.MEDIA_MOUNTED_READ_ONLY) continue
                val byId = volume.uuid?.let { "/storage/$it" }
                val path = when {
                    volume.isPrimary -> HOME
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> volume.directory?.path ?: byId
                    else -> byId
                } ?: continue
                storages += Place(path, if (volume.isPrimary) "" else volume.getDescription(context).orEmpty().ifBlank { path }, true)
            }
        }
        if (storages.isEmpty()) storages += Place(HOME, "", true)
        return storages + used(context).filter { it != here && File(it).isDirectory }.map { Place(it, File(it).name.ifEmpty { it }, false) }
    }

    /**
     * The path an address stands for: a `file:` one as it is, one of Android's picker through its
     * volume; null for a place without a path (a provider in the cloud).
     */
    fun pathOf(uri: Uri?, isTree: Boolean): String? {
        if (uri == null) return null
        if (uri.scheme == "file") return uri.path
        val id = runCatching {
            if (isTree) DocumentsContract.getTreeDocumentId(uri) else DocumentsContract.getDocumentId(uri)
        }.getOrNull() ?: return null
        val parts = id.split(':', limit = 2)
        if (parts.size != 2 || uri.authority != "com.android.externalstorage.documents") return null
        return ((if (parts[0] == "primary") HOME else "/storage/${parts[0]}") + "/" + parts[1]).trimEnd('/')
    }

    /** A chosen directory, whether it came from this dialog (`file:`) or from Android's picker. */
    fun directoryOf(context: Context, uri: Uri): DocumentFile? =
        if (uri.scheme == "file") uri.path?.let { DocumentFile.fromFile(File(it)) }
        else runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()

    /**
     * A new file named exactly [name] in [directory]. A `file:` directory is written to directly:
     * [DocumentFile.createFile] would put the ending of [mime] behind the name a second time.
     */
    fun createIn(directory: DocumentFile, mime: String, name: String): DocumentFile? {
        if (directory.uri.scheme != "file") return directory.createFile(mime, name)
        val file = File(directory.uri.path ?: return null, name)
        return if (runCatching { file.createNewFile() }.getOrDefault(false)) DocumentFile.fromFile(file) else null
    }

    // ---- what stays as it was left -------------------------------------------------------------

    private const val PREFS = "kojiki_file_dialog"
    private const val LAST = "last_directory"
    private const val USED = "used_directories"
    private const val ORDER = "order"
    private const val HIDDEN = "hidden"
    private const val MOST_USED = 6

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun last(context: Context): String = prefs(context).getString(LAST, null) ?: HOME

    private fun used(context: Context): List<String> =
        prefs(context).getString(USED, null).orEmpty().split('\n').filter { it.isNotEmpty() }

    /** The dialog was finished in [directory]: it begins there next time. */
    fun keep(context: Context, directory: String) {
        // one more than is shown: the open directory itself is left out of the menu
        val now = (listOf(directory) + used(context).filter { it != directory }).take(MOST_USED + 1)
        prefs(context).edit().putString(LAST, directory).putString(USED, now.joinToString("\n")).apply()
    }

    fun shownPlaces(places: List<Place>): List<Place> = places.filter { !it.storage }.take(MOST_USED)

    /** The look is kept apart for four uses: directories, saving, opening pictures, opening others. */
    fun group(form: Form, pictures: Boolean): String = when {
        form == Form.DIRECTORY -> "directory"
        form == Form.SAVE -> "save"
        pictures -> "pictures"
        else -> "open"
    }

    fun look(context: Context, group: String): Look {
        val kept = prefs(context).getString("look_$group", null)
        return Look.entries.firstOrNull { it.name == kept } ?: if (group == "pictures") Look.TILES else Look.COLUMNS
    }

    fun keepLook(context: Context, group: String, look: Look) = prefs(context).edit().putString("look_$group", look.name).apply()

    fun order(context: Context): Order {
        val kept = prefs(context).getString(ORDER, null)
        return Order.entries.firstOrNull { it.name == kept } ?: Order.NAME
    }

    fun keepOrder(context: Context, order: Order) = prefs(context).edit().putString(ORDER, order.name).apply()

    fun hidden(context: Context): Boolean = prefs(context).getBoolean(HIDDEN, false)

    fun keepHidden(context: Context, hidden: Boolean) = prefs(context).edit().putBoolean(HIDDEN, hidden).apply()

    // ---- the tag list --------------------------------------------------------------------------

    // In the UI page's own prefs, so that it travels in its export.
    private const val UI_PREFS = "kojiki_ui"
    private const val TAG_LIST = "kj_file_tag_list"
    private var tags: List<SkTag> = emptyList()
    private var tagsOf = ""

    fun tagListPath(context: Context): String =
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).getString(TAG_LIST, null).orEmpty()

    fun setTagListPath(context: Context, path: String) =
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).edit().putString(TAG_LIST, path).apply()

    /** The tags of the list, read again when the file has changed; empty without one. Off the main thread. */
    @Synchronized
    fun tags(context: Context): List<SkTag> {
        val path = tagListPath(context)
        if (path.isEmpty()) return emptyList()
        val file = File(path)
        val state = "$path|${file.length()}|${file.lastModified()}"
        if (state != tagsOf) {
            tags = runCatching { SkTagList.parse(file.readText()) }.getOrDefault(emptyList())
            tagsOf = state
        }
        return tags
    }

    // ---- small pictures ------------------------------------------------------------------------

    private const val EDGE = 360
    private val pictures = object : LruCache<String, Bitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun hasPicture(entry: Entry): Boolean =
        !entry.isDirectory && (entry.kind == Kind.PICTURES || entry.kind == Kind.VIDEOS || ending(entry.name) == "apk")

    fun keptPicture(entry: Entry): Bitmap? = pictures.get(entry.path + "|" + entry.modified)

    /** A picture or a video as it looks, a package by its icon. Off the main thread. */
    fun makePicture(context: Context, entry: Entry): Bitmap? = runCatching {
        val file = File(entry.path)
        val q = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val made = when (entry.kind) {
            Kind.PICTURES ->
                (if (q) runCatching { ThumbnailUtils.createImageThumbnail(file, Size(EDGE, EDGE), null) }.getOrNull() else null) ?: decode(entry.path)
            Kind.VIDEOS -> if (q) ThumbnailUtils.createVideoThumbnail(file, Size(EDGE, EDGE), null) else null
            Kind.APPS -> context.packageManager.getPackageArchiveInfo(entry.path, 0)?.applicationInfo?.let {
                it.sourceDir = entry.path
                it.publicSourceDir = entry.path
                it.loadIcon(context.packageManager).toBitmap(192, 192)
            }
            else -> null
        }
        made?.also { pictures.put(entry.path + "|" + entry.modified, it) }
    }.getOrNull()

    private fun decode(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= EDGE && bounds.outHeight / (sample * 2) >= EDGE) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
