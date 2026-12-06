package com.example.hellocompose.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Imports a picked image into app storage: downscaled JPEG (max 1280 px) so the
 * base64 payload stays reasonable for the API.
 */
object ChatImages {

    private const val MAX_SIDE = 1280
    private const val QUALITY = 80

    fun import(context: Context, uri: Uri): String? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val scale = maxOf(
                1,
                maxOf(bounds.outWidth, bounds.outHeight) / MAX_SIDE
            )
            val options = BitmapFactory.Options().apply { inSampleSize = scale }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: error("Не удалось прочитать изображение")

            val dir = File(context.filesDir, "images").apply { mkdirs() }
            val name = "${UUID.randomUUID()}.jpg"
            val target = File(dir, name)
            target.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            }
            bitmap.recycle()
            "images/$name"
        }.onFailure { Timber.e(it, "Image import failed") }.getOrNull()
    }

    fun absolute(context: Context, relativePath: String): File = File(context.filesDir, relativePath)

    fun base64(context: Context, relativePath: String): String? = runCatching {
        Base64.encodeToString(absolute(context, relativePath).readBytes(), Base64.NO_WRAP)
    }.getOrNull()

    fun delete(context: Context, relativePath: String) {
        runCatching { absolute(context, relativePath).delete() }
    }
}
