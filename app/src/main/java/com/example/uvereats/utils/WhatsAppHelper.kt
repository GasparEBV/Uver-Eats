package com.example.uvereats.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object WhatsAppHelper {

    fun abrirChat(context: Context, telefono: String, nombreProducto: String) {
        val soloDigitos = telefono.filter { it.isDigit() }
        // Si el vendedor puso 10 dígitos locales, antepone el código de México (52)
        val numeroCompleto = if (soloDigitos.length == 10) "52$soloDigitos" else soloDigitos

        val mensaje = "Hola, vi tu publicación de \"$nombreProducto\" en UVer Eats. ¿Aún tienes disponible?"
        val url = "https://wa.me/$numeroCompleto?text=${Uri.encode(mensaje)}"

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "No se pudo abrir WhatsApp en este dispositivo", Toast.LENGTH_SHORT).show()
        }
    }
}