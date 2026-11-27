package com.example.uvereats.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Base64
import android.view.View
import android.widget.ImageView
import androidx.exifinterface.media.ExifInterface
import coil.load
import java.io.ByteArrayOutputStream

object ImageUtils {

    fun uriToJpegBytes(
        context: Context,
        uri: Uri,
        maxAncho: Int = 800,
        calidad: Int = 80
    ): ByteArray? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val original = BitmapFactory.decodeStream(inputStream)
            inputStream.close()

            if (original == null || original.width <= 0) return null

            val corregida = corregirOrientacionExif(context, uri, original)
            if (corregida.width <= 0) return null

            val anchoFinal = minOf(maxAncho, corregida.width)
            val proporcion = anchoFinal.toFloat() / corregida.width.toFloat()
            val nuevoAlto = (corregida.height * proporcion).toInt().coerceAtLeast(1)
            val escalada = Bitmap.createScaledBitmap(corregida, anchoFinal, nuevoAlto, true)

            if (escalada != corregida) {
                corregida.recycle()
            }

            val salida = ByteArrayOutputStream()
            escalada.compress(Bitmap.CompressFormat.JPEG, calidad, salida)
            escalada.recycle()
            salida.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    fun cargarImagen(
        imageView: ImageView,
        url: String,
        base64Fallback: String = "",
        placeholderRes: Int = android.R.drawable.ic_menu_gallery,
        habilitarZoom: Boolean = true
    ) {
        when {
            url.isNotBlank() -> {
                imageView.visibility = View.VISIBLE
                imageView.load(url) {
                    crossfade(true)
                    placeholder(placeholderRes)
                    error(placeholderRes)
                }
            }
            base64Fallback.isNotBlank() -> {
                val bmp = base64ToBitmap(base64Fallback)
                if (bmp != null) {
                    imageView.visibility = View.VISIBLE
                    imageView.setImageBitmap(bmp)
                } else {
                    imageView.setImageResource(placeholderRes)
                }
            }
            else -> {
                imageView.setImageResource(placeholderRes)
            }
        }

        if (habilitarZoom && (url.isNotBlank() || base64Fallback.isNotBlank())) {
            imageView.setOnClickListener {
                val bmpActual = (imageView.drawable as? BitmapDrawable)?.bitmap
                if (bmpActual != null) {
                    ImageZoomDialog.mostrar(imageView.context, bmpActual)
                }
            }
        } else {
            imageView.setOnClickListener(null)
        }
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