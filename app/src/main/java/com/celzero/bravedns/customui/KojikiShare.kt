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

import android.app.Activity
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import com.celzero.bravedns.R
import com.celzero.bravedns.scheduler.BugReportZipper
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Fork (白い熊 考直): sharing — black-yellow skill, "Share dialog — our own, in every app that shares"
 * (2026-12-31). [show] opens [KojikiShareDialog] in the place of Android's sheet; what it keeps (the
 * order, the direct targets, what was changed on a pill, the hidden apps) is here, in the prefs `kojiki_ui`, so the export of the
 * appearance carries it. Modelled on 書類管理's SkShare and SkShareDestination.
 */
object KojikiShare {
    /** The protocol of the direct targets, the same in all our apps. */
    const val ACTION_PICK = "shiroikuma.action.PICK_SHARE_DESTINATION"
    private const val ACTION_SEND_TO = "shiroikuma.action.SEND_TO_DESTINATION"
    private const val EXTRA_DESTINATION = "shiroikuma.extra.SHARE_DESTINATION"
    private const val EXTRA_DESTINATION_LABEL = "shiroikuma.extra.SHARE_DESTINATION_LABEL"
    private const val EXTRA_DESTINATION_ICON = "shiroikuma.extra.SHARE_DESTINATION_ICON"
    private const val EXTRA_DESTINATION_PROTECTED = "shiroikuma.extra.SHARE_DESTINATION_PROTECTED"
    /** Said by the activity for [ACTION_SEND_TO]: it takes text without a file. Its filter's type does not tell. */
    private const val META_TEXT = "shiroikuma.share.TEXT"
    private const val PICTURE_PX = 96
    private const val PICTURE_BYTES = 128 * 1024

    private const val PREFS = "kojiki_ui"
    private const val KEY_ORDER = "kj_share_order"
    private const val KEY_LINKS = "kj_share_links"
    private const val KEY_HIDDEN = "kj_share_hidden"
    private const val KEY_EDITS = "kj_share_edits"
    private const val DAY = 24 * 60 * 60 * 1000L

    /** Share [intent] through our dialog; Android's sheet only where there is no screen to show it on. */
    fun show(context: Context, intent: Intent, title: CharSequence? = null) {
        var c: Context? = context
        while (c is ContextWrapper && c !is FragmentActivity) c = c.baseContext
        val activity = c as? FragmentActivity
        if (activity == null || activity.supportFragmentManager.isStateSaved) {
            context.startActivity(Intent.createChooser(intent, title).addFlags(if (activity == null) Intent.FLAG_ACTIVITY_NEW_TASK else 0))
            return
        }
        KojikiShareDialog.show(activity.supportFragmentManager, intent)
    }

    // ---- what is kept --------------------------------------------------------------------------

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun list(context: Context, key: String): List<String> =
        try {
            val a = JSONArray(prefs(context).getString(key, "[]"))
            (0 until a.length()).map { a.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }

    private fun keep(context: Context, key: String, value: List<String>) =
        prefs(context).edit().putString(key, JSONArray(value).toString()).apply()

    fun order(context: Context): List<String> = list(context, KEY_ORDER)
    fun hidden(context: Context): List<String> = list(context, KEY_HIDDEN)

    fun setHidden(context: Context, key: String, on: Boolean) {
        val rest = hidden(context) - key
        keep(context, KEY_HIDDEN, if (on) rest + key else rest)
    }

    fun clearOrder(context: Context) = prefs(context).edit().remove(KEY_ORDER).apply()

    /** What the order does not know keeps its place among its like, after the ordered ones. */
    fun <T> sorted(context: Context, items: List<T>, key: (T) -> String): List<T> {
        val place = order(context).withIndex().associate { (i, k) -> k to i }
        return if (place.isEmpty()) items else items.sortedBy { place[key(it)] ?: Int.MAX_VALUE }
    }

    /**
     * Keep the order of [visible], the rows just rearranged. A row that is not there now (an app that
     * takes other files) stays behind the one it used to follow.
     */
    fun keepOrder(context: Context, visible: List<String>) {
        val shown = visible.toSet()
        val leading = mutableListOf<String>()
        val behind = HashMap<String, MutableList<String>>()
        var after: String? = null
        for (k in order(context)) {
            val a = after
            if (k in shown) after = k else if (a == null) leading += k else behind.getOrPut(a) { mutableListOf() } += k
        }
        keep(context, KEY_ORDER, leading + visible.flatMap { listOf(it) + behind[it].orEmpty() })
    }

    /**
     * A direct target. [destination] is the other app's own text and is never read here; [name] is the
     * label it came with; [picture] the PNG it came with, as Base64, or empty.
     */
    class Link(val app: String, val destination: String, val name: String, val picture: String = "") {
        val key: String get() = "link:$app:$destination"

        fun json(): JSONObject = JSONObject().put("app", app).put("destination", destination).put("name", name)
            .apply { if (picture.isNotEmpty()) put("picture", picture) }

        companion object {
            fun of(j: JSONObject): Link? =
                Link(j.optString("app"), j.optString("destination"), j.optString("name"), j.optString("picture"))
                    .takeIf { it.app.isNotEmpty() && it.destination.isNotEmpty() }

            fun of(context: Context, app: String, picked: Picked) =
                Link(app, picked.destination, picked.label ?: context.getString(R.string.kojiki_share_link_unnamed), picked.picture)
        }
    }

    fun links(context: Context): List<Link> =
        try {
            val a = JSONArray(prefs(context).getString(KEY_LINKS, "[]"))
            (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { Link.of(it) } }
        } catch (_: Exception) {
            emptyList()
        }

    /**
     * What was changed on a pill in its editor, only what differs from the pill as it is by itself.
     * [icon] is a key of [KojikiSharePill.GLYPHS]; [picture] stands in its place, a PNG in Base64
     * ([KojikiSharePicture]) of an app's icon ([ofApp]) or of a picture of one's own.
     */
    class Edit(
        val name: String?, val icon: String?, val color: Int?, val frame: Boolean, val text: Boolean,
        val picture: String?, val ofApp: Boolean
    ) {
        val isChanged: Boolean get() = name != null || icon != null || color != null || picture != null
    }

    /** The edits by the key of their pill. That of an app that is gone stays: it may come back. */
    fun edits(context: Context): Map<String, Edit> =
        try {
            val all = JSONObject(prefs(context).getString(KEY_EDITS, null) ?: "{}")
            val out = LinkedHashMap<String, Edit>()
            for (key in all.keys()) {
                val j = all.optJSONObject(key) ?: continue
                out[key] = Edit(
                    j.optString("name").ifEmpty { null }, j.optString("icon").ifEmpty { null },
                    if (j.has("color")) j.optInt("color") else null, j.optBoolean("frame"), j.optBoolean("text"),
                    j.optString("picture").ifEmpty { null }, j.optBoolean("appIcon"))
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }

    private fun SharedPreferences.Editor.putEdits(edits: Map<String, Edit>): SharedPreferences.Editor {
        val all = JSONObject()
        for ((key, e) in edits) {
            val j = JSONObject()
            e.name?.let { j.put("name", it) }
            e.icon?.let { j.put("icon", it) }
            e.color?.let { j.put("color", it) }
            if (e.frame) j.put("frame", true)
            if (e.text) j.put("text", true)
            e.picture?.let { j.put("picture", it) }
            if (e.picture != null && e.ofApp) j.put("appIcon", true)
            all.put(key, j)
        }
        return putString(KEY_EDITS, all.toString())
    }

    private fun SharedPreferences.Editor.putLinks(links: List<Link>) =
        putString(KEY_LINKS, JSONArray().apply { links.forEach { put(it.json()) } }.toString())

    private fun SharedPreferences.Editor.putOrder(order: List<String>) = putString(KEY_ORDER, JSONArray(order).toString())

    fun setEdit(context: Context, key: String, edit: Edit?) {
        val all = edits(context)
        prefs(context).edit().putEdits(if (edit != null) all + (key to edit) else all - key).apply()
    }

    /**
     * Put [link] in the place of the one with [oldKey], or before all others when that is null. With
     * another destination the key is another one: its place in the order and its edits go along, all in
     * one write. False, and nothing written, when another pill has the destination already.
     */
    fun saveLink(context: Context, oldKey: String?, link: Link, edit: Edit?): Boolean {
        val key = link.key
        val all = links(context).toMutableList()
        if (key != oldKey && all.any { it.key == key }) return false
        val at = all.indexOfFirst { it.key == oldKey }
        if (at >= 0) all[at] = link else all += link
        val order = order(context)
        val placed = when (oldKey) {
            null -> listOf(key) + (order - key)
            key -> order
            else -> (order - key).map { if (it == oldKey) key else it }
        }
        var edits = edits(context) - key
        if (oldKey != null) edits = edits - oldKey
        if (edit != null) edits = edits + (key to edit)
        prefs(context).edit().putLinks(all).putOrder(placed).putEdits(edits).apply()
        return true
    }

    fun removeLink(context: Context, link: Link) {
        prefs(context).edit()
            .putLinks(links(context).filter { it.key != link.key })
            .putOrder(order(context) - link.key)
            .putEdits(edits(context) - link.key)
            .apply()
    }

    /** The picture an app sent along, made anew; empty when it is not a picture of the agreed size. */
    private fun remade(sent: ByteArray?): String {
        if (sent == null || sent.isEmpty() || sent.size > PICTURE_BYTES) return ""
        return try {
            // the size first, so that nothing large is ever unpacked
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(sent, 0, sent.size, o)
            if (o.outMimeType != "image/png") return ""
            if (o.outWidth !in 1..PICTURE_PX || o.outHeight !in 1..PICTURE_PX) return ""
            val b = BitmapFactory.decodeByteArray(sent, 0, sent.size) ?: return ""
            val out = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.PNG, 100, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    // ---- the shared files ----------------------------------------------------------------------

    fun uris(intent: Intent): List<Uri> {
        val clip = intent.clipData
        val fromClip = if (clip == null) emptyList() else (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
        if (fromClip.isNotEmpty()) return fromClip
        return try {
            if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            } else listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun grant(context: Context, intent: Intent, app: String) {
        for (u in uris(intent)) {
            // best effort: the intent's own grant still holds for the app that is opened
            runCatching { context.grantUriPermission(app, u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    // ---- direct targets ------------------------------------------------------------------------

    /** The apps that let one of their destinations be chosen: package and name. */
    fun offering(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        return try {
            pm.queryIntentActivities(Intent(ACTION_PICK), PackageManager.MATCH_DEFAULT_ONLY)
                .map { it.activityInfo }
                .filter { it.exported && it.packageName != context.packageName }
                .distinctBy { it.packageName }
                .map { it.packageName to it.applicationInfo.loadLabel(pm).toString() }
                .sortedBy { it.second.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun first(context: Context, intent: Intent): ComponentName? =
        try {
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .map { it.activityInfo }.firstOrNull { it.exported }?.let { ComponentName(it.packageName, it.name) }
        } catch (_: Exception) {
            null
        }

    /** The transfer dialog of [app] when it says that it takes text without a file. */
    private fun forText(context: Context, app: String): ComponentName? =
        try {
            context.packageManager.queryIntentActivities(
                Intent(ACTION_SEND_TO).setPackage(app).setType("text/plain"), PackageManager.MATCH_DEFAULT_ONLY or PackageManager.GET_META_DATA)
                .map { it.activityInfo }
                .firstOrNull { it.exported && it.metaData?.getBoolean(META_TEXT, false) == true }
                ?.let { ComponentName(it.packageName, it.name) }
        } catch (_: Exception) {
            null
        }

    /**
     * The share as it goes to [link]: files to the app's own transfer dialog when it has one for them;
     * text without a file likewise, when the app says that it takes text, and otherwise as a file; else
     * an ordinary share that names the destination. Null when the app takes neither.
     */
    fun addressed(context: Context, base: Intent, link: Link): Intent? {
        if (isMail(base)) return addressed(context, withoutMail(context, base), link)
        val uris = uris(base)
        val out = Intent(base).putExtra(EXTRA_DESTINATION, link.destination)
        val type = base.type ?: "*/*"
        val transfer = if (uris.isEmpty()) null else first(context, Intent(ACTION_SEND_TO).setPackage(link.app).setType(type))
        if (transfer != null) {
            // Android copies the streams into the clip data for its own send actions only, and the
            // grant goes by the clip data
            out.clipData = ClipData(null, arrayOf(type), ClipData.Item(uris.first())).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            return out.setAction(ACTION_SEND_TO).setComponent(transfer).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val text = base.getCharSequenceExtra(Intent.EXTRA_TEXT)
        if (uris.isEmpty() && !text.isNullOrBlank()) {
            forText(context, link.app)?.let { return out.setAction(ACTION_SEND_TO).setType("text/plain").setComponent(it) }
            // it does not say that it takes text: the text goes as a file
            val file = textFile(context, base.getStringExtra(Intent.EXTRA_SUBJECT), text.toString()) ?: return null
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, file)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(null, file)
            return addressed(context, send, link)
        }
        return first(context, Intent(base).setPackage(link.app))?.let { out.setComponent(it) }
    }

    /** [text] as a file for one share, named after [subject] or its first line; those of earlier days are cleared away. */
    private fun textFile(context: Context, subject: String?, text: String): Uri? =
        try {
            val now = System.currentTimeMillis()
            val root = File(context.cacheDir, "share")
            root.listFiles().orEmpty().filter { now - it.lastModified() > DAY }.forEach { it.deleteRecursively() }
            val name = (subject?.takeIf { it.isNotBlank() } ?: text.trim().lineSequence().first())
                .replace(Regex("[\\p{Cntrl}/\\\\:*?\"<>|]+"), " ").trim(' ', '.').take(50).trim()
            val dir = File(root, now.toString()).apply { mkdirs() }
            val file = File(dir, name.ifEmpty { context.getString(R.string.kojiki_share_title) } + ".txt")
            file.writeText(text)
            FileProvider.getUriForFile(context, BugReportZipper.FILE_PROVIDER_NAME, file)
        } catch (_: Exception) {
            null
        }

    /**
     * A mail that carries nothing but its receiver: there is nothing to send to a direct target. Every
     * other mail of this app shows them, with a file or with text only (白い熊, 2026-12-31).
     */
    fun isEmptyMail(intent: Intent): Boolean =
        isMail(intent) && uris(intent).isEmpty() && intent.getCharSequenceExtra(Intent.EXTRA_TEXT).isNullOrBlank()

    private fun isMail(intent: Intent): Boolean =
        intent.action == Intent.ACTION_SENDTO || intent.getStringArrayExtra(Intent.EXTRA_EMAIL)?.any { !it.isNullOrBlank() } == true

    /** What a direct target gets of a [mail]: its files alone, or its text; never the address. */
    private fun withoutMail(context: Context, mail: Intent): Intent {
        val uris = uris(mail)
        if (uris.isEmpty()) {
            return Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, mail.getCharSequenceExtra(Intent.EXTRA_TEXT))
                .putExtra(Intent.EXTRA_SUBJECT, mail.getStringExtra(Intent.EXTRA_SUBJECT))
        }
        val out =
            if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
            else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        // the mail's own type names a mail, not the file
        val type = uris.map { runCatching { context.contentResolver.getType(it) }.getOrNull() ?: "application/octet-stream" }.distinct().singleOrNull() ?: "*/*"
        out.clipData = ClipData(null, arrayOf(type), ClipData.Item(uris.first())).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        return out.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** [picture] as in [Link]; [guarded]: a protected contact, or a group with one in it. */
    class Picked(val destination: String, val label: String?, val picture: String, val guarded: Boolean)

    /** [current]: the destination chosen so far, when it is to be changed. */
    class Request(val app: String, val current: String? = null)

    /** Asks an app for one of its destinations; null when none was chosen. */
    class Pick : ActivityResultContract<Request, Picked?>() {
        override fun createIntent(context: Context, input: Request): Intent =
            Intent(ACTION_PICK).setPackage(input.app).apply { input.current?.let { putExtra(EXTRA_DESTINATION, it) } }

        override fun parseResult(resultCode: Int, intent: Intent?): Picked? {
            val d = intent?.getStringExtra(EXTRA_DESTINATION)
            if (resultCode != Activity.RESULT_OK || d.isNullOrEmpty()) return null
            return Picked(
                d, intent.getStringExtra(EXTRA_DESTINATION_LABEL)?.takeIf { it.isNotBlank() },
                remade(intent.getByteArrayExtra(EXTRA_DESTINATION_ICON)), intent.getBooleanExtra(EXTRA_DESTINATION_PROTECTED, false))
        }
    }
}
