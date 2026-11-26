package com.example.uvereats.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

object WhatsAppHelper {

    fun abrirChat(
        context: Context,
        telefono: String,
        nombreTienda: String,
        productoDeseado: String? = null
    ) {
        val soloDigitos = telefono.filter { it.isDigit() }
        val numeroCompleto = if (soloDigitos.length == 10) "52$soloDigitos" else soloDigitos

        obtenerMatriculaComprador { matricula ->
            val identComprador = if (matricula.isNotEmpty()) {
                "Hola, soy estudiante UV (Matrícula: $matricula). "
            } else {
                "Hola, soy estudiante UV. "
            }

            val cuerpoMensaje = if (!productoDeseado.isNullOrBlank()) {
                "Vi tu publicación de \"$nombreTienda\" en UVer Eats y me interesa el producto: \"$productoDeseado\". ¿Aún tienes disponible?"
            } else {
                "Vi tu tienda \"$nombreTienda\" en UVer Eats. ¿Aún tienes productos disponibles?"
            }

            val mensajeFinal = identComprador + cuerpoMensaje
            val url = "https://wa.me/$numeroCompleto?text=${Uri.encode(mensajeFinal)}"

            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(context, "No se pudo abrir WhatsApp en este dispositivo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun obtenerMatriculaComprador(onResult: (String) -> Unit) {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            onResult("")
            return
        }

        // 1. Intentar extraer matrícula directo del correo institucional (ej. zs24001234@estudiantes.uv.mx)
        val prefijo = user.email?.substringBefore("@")?.uppercase(Locale.getDefault()) ?: ""
        val matriculaCorreo = if (prefijo.startsWith("ZS") && prefijo.length == 10) {
            prefijo.substring(1) // S24001234
        } else if (prefijo.startsWith("S") && prefijo.length == 9) {
            prefijo
        } else {
            ""
        }

        if (matriculaCorreo.isNotEmpty()) {
            onResult(matriculaCorreo)
            return
        }

        // 2. Respaldo: leer el campo 'matricula' en Firestore si usó otro correo
        FirebaseFirestore.getInstance()
            .collection("usuarios")
            .document(user.uid)
            .get()
            .addOnSuccessListener { doc ->
                val matDb = doc.getString("matricula")?.uppercase(Locale.getDefault()) ?: ""
                onResult(matDb)
            }
            .addOnFailureListener {
                onResult("")
            }
    }
}