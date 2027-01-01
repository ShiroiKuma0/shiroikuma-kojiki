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
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import java.io.ByteArrayOutputStream

/**
 * Fork (白い熊 考直): the small pictures a share pill can wear — the icon of any app, or the middle square
 * of a picture of one's own. Ported from 書類管理's SkSharePicture. Both are drawn once into a PNG of
 * 96 × 96 px and kept with the pill as Base64 text, so that they stay when the app or the picture is
 * gone, and travel in the export.
 */
object KojikiSharePicture {
    private const val SIZE = 96

    fun decode(context: Context, picture: String): Drawable? =
        if (picture.isEmpty()) null
        else runCatching {
            Base64.decode(picture, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.toDrawable(context.resources)
        }.getOrNull()

    private fun encode(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun ofIcon(icon: Drawable): String {
        val bitmap = createBitmap(SIZE, SIZE)
        icon.setBounds(0, 0, SIZE, SIZE)
        icon.draw(Canvas(bitmap))
        return encode(bitmap)
    }

    /** Reads the file, so not on the main thread. Null when it is no picture that can be read. */
    fun ofFile(context: Context, uri: Uri): String? =
        try {
            val files = context.contentResolver
            // the size first: a photo is never unpacked whole for a small square
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            files.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            val shorter = minOf(o.outWidth, o.outHeight)
            if (shorter <= 0) null
            else {
                o.inJustDecodeBounds = false
                o.inSampleSize = 1
                while (shorter / (o.inSampleSize * 2) >= SIZE) o.inSampleSize *= 2
                files.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                    ?.let { encode(middleSquare(it, wayUp(context, uri))) }
            }
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }

    /** A camera says in the EXIF data which way up its picture is. */
    private fun wayUp(context: Context, uri: Uri): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return ExifInterface.ORIENTATION_NORMAL
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    }

    // the middle square is the same one however the picture is turned
    private fun middleSquare(source: Bitmap, wayUp: Int): Bitmap {
        val scale = SIZE.toFloat() / minOf(source.width, source.height)
        val m = Matrix()
        m.postTranslate(-source.width / 2f, -source.height / 2f)
        m.postScale(scale, scale)
        when (wayUp) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(-90f)
        }
        m.postTranslate(SIZE / 2f, SIZE / 2f)
        return createBitmap(SIZE, SIZE).also {
            Canvas(it).drawBitmap(source, m, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
    }
}
