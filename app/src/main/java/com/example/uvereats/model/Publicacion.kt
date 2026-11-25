package com.example.uvereats.model

data class Publicacion(
    val id: String = "",
    val vendedorUid: String = "",
    val nombreProducto: String = "",
    val precio: Double = 0.0,
    val descripcion: String = "",
    val whatsapp: String = "",
    val fotoPerfilBase64: String = "",
    val fotoUbicacionBase64: String = "",
    val fotosProductosBase64: List<String> = emptyList(),
    val latitud: Double = 19.1652,
    val longitud: Double = -96.1144,
    val activa: Boolean = false,
    val estado: String = "PENDIENTE" // "PENDIENTE", "APROBADA" o "RECHAZADA"
)