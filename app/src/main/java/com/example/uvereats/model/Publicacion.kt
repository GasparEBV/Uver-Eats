package com.example.uvereats.model

data class Publicacion(
    val id: String = "",
    val vendedorUid: String = "",
    val nombreTienda: String = "",
    val descripcion: String = "",
    val horaApertura: String = "08:00",
    val horaCierre: String = "16:00",
    val modalidadEntrega: String = "ZONA_FIJA", // "ZONA_FIJA", "PUNTO_ENCUENTRO" o "AMBOS"
    val whatsapp: String = "",
    val fotoPerfilBase64: String = "",
    val fotoUbicacionBase64: String = "",
    val productos: List<ProductoItem> = emptyList(),
    val latitud: Double = 19.1652,
    val longitud: Double = -96.1144,
    val activa: Boolean = false,
    val estado: String = "PENDIENTE", // "PENDIENTE", "APROBADA", "RECHAZADA"
    val verificado: Boolean = false,
    val calificaciones: Map<String, Double> = emptyMap() // uidComprador -> 1.0..5.0
) {
    fun calcularPromedioEstrellas(): Double {
        if (calificaciones.isEmpty()) return 0.0
        return calificaciones.values.sum() / calificaciones.size
    }
}