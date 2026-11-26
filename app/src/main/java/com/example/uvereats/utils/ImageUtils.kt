package com.example.uvereats.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

object ImageUtils {

    fun uriToBase64(context: Context, uri: Uri, maxAncho: Int = 500): String {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return ""
        val original = BitmapFactory.decodeStream(inputStream)
        inputStream.close()

        if (original == null || original.width <= 0) return ""

        // 1. Corregir la rotación EXIF antes de calcular el ancho y alto
        val corregida = corregirOrientacionExif(context, uri, original)
        if (corregida.width <= 0) return ""

        // 2. Escalar usando las dimensiones ya enderezadas
        val proporcion = maxAncho.toFloat() / corregida.width.toFloat()
        val nuevoAlto = (corregida.height * proporcion).toInt().coerceAtLeast(1)
        val escalada = Bitmap.createScaledBitmap(corregida, maxAncho, nuevoAlto, true)

        if (escalada != corregida) {
            corregida.recycle()
        }

        val salida = ByteArrayOutputStream()
        escalada.compress(Bitmap.CompressFormat.JPEG, 70, salida)
        escalada.recycle()

        return Base64.encodeToString(salida.toByteArray(), Base64.NO_WRAP)
    }

    private fun corregirOrientacionExif(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return bitmap
            val exif = ExifInterface(inputStream)
            val orientacion = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            inputStream.close()

            val grados = when (orientacion) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> return bitmap
            }

            val matrix = Matrix().apply { postRotate(grados) }
            val bitmapRotado = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
            )
            if (bitmapRotado != bitmap) {
                bitmap.recycle()
            }
            bitmapRotado
        } catch (e: Exception) {
            bitmap
        }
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