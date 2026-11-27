package com.example.uvereats.utils

import com.example.uvereats.model.Publicacion
import java.util.Calendar

object HorarioUtils {

    private val ordenDias = listOf("LUN", "MAR", "MIE", "JUE", "VIE", "SAB")
    private val nombresCortos = mapOf(
        "LUN" to "Lun",
        "MAR" to "Mar",
        "MIE" to "Mié",
        "JUE" to "Jue",
        "VIE" to "Vie",
        "SAB" to "Sáb",
        "DOM" to "Dom"
    )

    fun claveDiaHoy(): String {
        return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "LUN"
            Calendar.TUESDAY -> "MAR"
            Calendar.WEDNESDAY -> "MIE"
            Calendar.THURSDAY -> "JUE"
            Calendar.FRIDAY -> "VIE"
            Calendar.SATURDAY -> "SAB"
            else -> "DOM"
        }
    }

    fun estaAbierto(pub: Publicacion): Boolean {
        if (pub.horariosPorDia.isEmpty()) {
            return estaAbierto(pub.horaApertura, pub.horaCierre)
        }
        val rangoHoy = pub.horariosPorDia[claveDiaHoy()] ?: return false
        val partes = rangoHoy.split("-")
        if (partes.size != 2) return false
        return estaAbierto(partes[0].trim(), partes[1].trim())
    }

    fun textoHorario(pub: Publicacion): String {
        if (pub.horariosPorDia.isEmpty()) {
            return "Horario: ${pub.horaApertura} - ${pub.horaCierre}"
        }

        val hoy = claveDiaHoy()
        val rangoHoy = pub.horariosPorDia[hoy]
        val diasActivos = ordenDias
            .filter { pub.horariosPorDia.containsKey(it) }
            .mapNotNull { nombresCortos[it] }
            .joinToString(", ")

        return if (rangoHoy != null) {
            "Hoy (${nombresCortos[hoy]}): $rangoHoy • Días: $diasActivos"
        } else {
            "Hoy no abre • Días: $diasActivos"
        }
    }

    fun estaAbierto(horaApertura: String, horaCierre: String): Boolean {
        return try {
            val partesAp = horaApertura.split(":")
            val partesCi = horaCierre.split(":")
            val minApertura = partesAp[0].toInt() * 60 + partesAp[1].toInt()
            val minCierre = partesCi[0].toInt() * 60 + partesCi[1].toInt()

            val ahora = Calendar.getInstance()
            val minActual = ahora.get(Calendar.HOUR_OF_DAY) * 60 + ahora.get(Calendar.MINUTE)

            if (minCierre >= minApertura) {
                minActual in minApertura..minCierre
            } else {
                minActual >= minApertura || minActual <= minCierre
            }
        } catch (e: Exception) {
            true
        }
    }

    fun textoModalidad(modalidad: String): String {
        return when (modalidad) {
            "ZONA_FIJA" -> "Zona fija en campus"
            "PUNTO_ENCUENTRO" -> "Punto de encuentro"
            "AMBOS" -> "Zona fija y punto de encuentro"
            else -> "Entrega en campus"
        }
    }
}