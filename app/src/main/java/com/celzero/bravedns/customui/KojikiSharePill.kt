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
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.appcompat.content.res.AppCompatResources
import com.celzero.bravedns.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fork (白い熊 考直): how a pill of the share dialog looks: what it is by itself (this) and what was
 * changed on it in its editor ([KojikiShare.Edit]). Ported from 書類管理's SkSharePill; the dialog and
 * the editor's preview both draw from here.
 *
 * A colour changes the glyph only, unless frame and text were switched on too. An app's own icon and the
 * picture a destination came with are never tinted. The small app icon at the lower right says where the
 * item goes: on a direct target with a picture, and on every pill that wears a glyph.
 */
class KojikiSharePill(
    /** Under which its place in the order, its edits and whether it is hidden are kept. */
    val key: String,
    val name: String,
    /** The icon of the app behind it, asked for anew each time; null when the app is gone. */
    val appIcon: () -> Drawable?,
    val link: KojikiShare.Link? = null
) {
    fun shownName(edit: KojikiShare.Edit?): String = edit?.name ?: name

    fun icon(context: Context, edit: KojikiShare.Edit?): Drawable {
        val app = appIcon()
        val glyph = edit?.icon
        val picture = edit?.picture?.let { KojikiSharePicture.decode(context, it) } ?: if (glyph == null) picture(context) else null
        val base = picture ?: if (glyph != null) glyph(context, glyphRes(glyph), edit.color) else ownIcon(context, app)
        // nothing to add where the icon is the app's own already
        return if (app != null && (glyph != null || picture != null)) Badged(base, app.fresh(), KojikiRoles.color(context, "share_ground")) else base
    }

    /** The first icon the editor offers. */
    fun ownIcon(context: Context, app: Drawable? = appIcon()): Drawable =
        picture(context) ?: app ?: glyph(context, R.drawable.ic_share, null)

    private fun picture(context: Context): Drawable? = link?.picture?.let { KojikiSharePicture.decode(context, it) }

    fun frameColor(context: Context, edit: KojikiShare.Edit?): Int =
        edit?.color?.takeIf { edit.frame } ?: KojikiRoles.color(context, "share_pill_frame")

    fun textColor(context: Context, edit: KojikiShare.Edit?): Int =
        edit?.color?.takeIf { edit.text } ?: KojikiRoles.color(context, "share_pill_text")

    // the badge has bounds of its own
    private fun Drawable.fresh(): Drawable = constantState?.newDrawable()?.mutate() ?: this

    /** An icon with a small app icon at its lower right, on a disc of the ground. */
    private class Badged(private val base: Drawable, private val app: Drawable, ground: Int) : Drawable() {
        private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ground }

        override fun draw(canvas: Canvas) {
            val size = min(bounds.width(), bounds.height())
            if (size <= 0) return
            // the icon a little smaller, so that the small one can stand out of it
            val icon = (size * 0.86f).roundToInt()
            base.setBounds(bounds.left, bounds.top, bounds.left + icon, bounds.top + icon)
            base.draw(canvas)
            val across = size * 0.54f
            val left = bounds.left + size - across
            val top = bounds.top + size - across
            canvas.drawCircle(left + across / 2, top + across / 2, across / 2, disc)
            val inset = across * 0.08f
            app.setBounds(
                (left + inset).roundToInt(), (top + inset).roundToInt(),
                (left + across - inset).roundToInt(), (top + across - inset).roundToInt())
            app.draw(canvas)
        }

        override fun setAlpha(alpha: Int) {
            base.alpha = alpha
            app.alpha = alpha
            disc.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        fun of(context: Context, link: KojikiShare.Link): KojikiSharePill {
            val pm = context.applicationContext.packageManager
            return KojikiSharePill(link.key, link.name, { runCatching { pm.getApplicationIcon(link.app) }.getOrNull() }, link)
        }

        fun glyph(context: Context, res: Int, color: Int?): Drawable =
            AppCompatResources.getDrawable(context, res)!!.mutate().apply {
                alpha = 255
                setTint(color ?: KojikiRoles.color(context, "share_pill_text"))
            }

        fun glyphRes(key: String): Int = GLYPHS.firstOrNull { it.first == key }?.second ?: R.drawable.ic_kojiki_sg_directory

        /** The glyphs of 書類管理's quick targets, with the same keys in every app: a key is stored and exported. */
        val GLYPHS: List<Pair<String, Int>> = listOf(
            "folder" to R.drawable.ic_kojiki_sg_directory,
            "move" to R.drawable.ic_kojiki_sg_move,
            "send" to R.drawable.ic_kojiki_sg_send,
            "terminal" to R.drawable.ic_kojiki_sg_terminal,
            "movie" to R.drawable.ic_kojiki_sg_movie,
            "video" to R.drawable.ic_kojiki_sg_video,
            "image" to R.drawable.ic_kojiki_sg_image,
            "camera" to R.drawable.ic_kojiki_sg_camera,
            "audio" to R.drawable.ic_kojiki_sg_audio,
            "book" to R.drawable.ic_kojiki_sg_book,
            "document" to R.drawable.ic_kojiki_sg_document,
            "archive" to R.drawable.ic_kojiki_sg_archive,
            "android" to R.drawable.ic_kojiki_sg_android,
            "download" to R.drawable.ic_kojiki_sg_download,
            "cloud" to R.drawable.ic_kojiki_sg_cloud,
            "computer" to R.drawable.ic_kojiki_sg_computer,
            "sd" to R.drawable.ic_kojiki_sg_sd,
            "lock" to R.drawable.ic_kojiki_sg_lock,
            "home" to R.drawable.ic_kojiki_sg_home,
            "work" to R.drawable.ic_kojiki_sg_work,
            "star" to R.drawable.ic_kojiki_sg_star,
            "heart" to R.drawable.ic_kojiki_sg_heart,
            "bookmark" to R.drawable.ic_kojiki_sg_bookmark,
            "person" to R.drawable.ic_kojiki_sg_person,
            "bolt" to R.drawable.ic_kojiki_sg_bolt
        )

        /** The swatches; any other colour comes from the picker. */
        val COLORS: IntArray = intArrayOf(
            0xFF3399FF.toInt(), 0xFFFFFF00.toInt(), 0xFF8C8C00.toInt(), 0xFFFF2222.toInt(), 0xFFFF8800.toInt(),
            0xFF33DD33.toInt(), 0xFF00DDEE.toInt(), 0xFFFFFFFF.toInt())
    }
}
