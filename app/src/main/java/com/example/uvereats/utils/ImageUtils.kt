package com.example.uvereats.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream

object ImageUtils {

    fun uriToBase64(context: Context, uri: Uri, maxAncho: Int = 500): String {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return ""
        val original = BitmapFactory.decodeStream(inputStream)
        inputStream.close()

        if (original == null || original.width <= 0) return ""

        val proporcion = maxAncho.toFloat() / original.width.toFloat()
        val nuevoAlto = (original.height * proporcion).toInt().coerceAtLeast(1)
        val escalada = Bitmap.createScaledBitmap(original, maxAncho, nuevoAlto, true)

        val salida = ByteArrayOutputStream()
        escalada.compress(Bitmap.CompressFormat.JPEG, 70, salida)
        return Base64.encodeToString(salida.toByteArray(), Base64.NO_WRAP)
    }

    fun base64ToBitmap(base64Str: String): Bitmap? {
        if (base64Str.isEmpty()) return null
        return try {
            val bytes = Base64.decode(base64Str, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            null
        }
    }
}