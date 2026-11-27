package com.example.uvereats.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

object CloudinaryHelper {

    // Pega aquí el Cloud Name exacto de tu Dashboard (en minúsculas)
    private const val CLOUD_NAME = "s0lfucji"
    private const val UPLOAD_PRESET = "uvereats_unsigned"

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun subirImagenJpeg(bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        val cloudNameLimpio = CLOUD_NAME.trim()
        if (cloudNameLimpio.isEmpty() || cloudNameLimpio == "TU_CLOUD_NAME_AQUI") {
            throw IllegalStateException("Falta configurar tu CLOUD_NAME real en CloudinaryHelper.kt")
        }

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("upload_preset", UPLOAD_PRESET.trim())
            .addFormDataPart(
                "file",
                "uv_${UUID.randomUUID()}.jpg",
                bytes.toRequestBody("image/jpeg".toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/$cloudNameLimpio/image/upload")
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val mensajeApi = try {
                    JSONObject(bodyStr).optJSONObject("error")?.optString("message").orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val detalle = mensajeApi.ifBlank { "HTTP ${response.code}" }
                throw IllegalStateException("Error Cloudinary: $detalle")
            }

            val secureUrl = JSONObject(bodyStr).optString("secure_url", "")
            if (secureUrl.isBlank()) {
                throw IllegalStateException("Cloudinary no devolvió secure_url")
            }

            secureUrl.replace("/upload/", "/upload/f_auto,q_auto/")
        }
    }
}