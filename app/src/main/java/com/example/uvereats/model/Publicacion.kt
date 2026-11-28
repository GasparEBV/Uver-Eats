package com.example.uvereats.model

data class Publicacion(
    var id: String = "",
    val vendedorUid: String = "",
    val nombreTienda: String = "",
    val descripcion: String = "",
    val horaApertura: String = "08:00",
    val horaCierre: String = "16:00",
    val horariosPorDia: Map<String, String> = emptyMap(),
    val modalidadEntrega: String = "ZONA_FIJA",
    val whatsapp: String = "",
    val fotoPerfilUrl: String = "",
    val fotoPerfilBase64: String = "",
    val fotoUbicacionUrl: String = "",
    val fotoUbicacionBase64: String = "",
    val productos: List<ProductoItem> = emptyList(),
    val latitud: Double = 19.1656,
    val longitud: Double = -96.1145,
    val activa: Boolean = false,
    val estado: String = "PENDIENTE",
    val motivoRechazo: String = "",
    val verificado: Boolean = false,
    val anclada: Boolean = false,
    val editada: Boolean = false,
    val fechaCreacion: Long = 0L,
    val calificaciones: Map<String, Double> = emptyMap(),
    var zonaCampus: String = "",
    var zonasEntrega: List<String> = emptyList()
) {
    fun calcularPromedioEstrellas(): Double {
        if (calificaciones.isEmpty()) return 0.0
        return calificaciones.values.sum() / calificaciones.size
    }
}