package com.example.uvereats.utils

import java.util.Calendar

object HorarioUtils {

    fun estaAbierto(horaApertura: String, horaCierre: String): Boolean {
        return try {
            val partesApertura = horaApertura.split(":")
            val partesCierre = horaCierre.split(":")

            val minApertura = partesApertura[0].toInt() * 60 + partesApertura[1].toInt()
            val minCierre = partesCierre[0].toInt() * 60 + partesCierre[1].toInt()

            val ahora = Calendar.getInstance()
            val minActual = ahora.get(Calendar.HOUR_OF_DAY) * 60 + ahora.get(Calendar.MINUTE)

            if (minCierre >= minApertura) {
                minActual in minApertura..minCierre
            } else {
                // Por si el horario cruza la medianoche
                minActual >= minApertura || minActual <= minCierre
            }
        } catch (e: Exception) {
            false
        }
    }

    fun textoModalidad(modalidad: String): String {
        return when (modalidad) {
            "PUNTO_ENCUENTRO" -> "Entregas a punto de encuentro"
            "AMBOS" -> "Zona fija y punto de encuentro"
            else -> "Venta en zona fija del campus"
        }
    }
}