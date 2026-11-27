package com.example.uvereats.model

data class ProductoItem(
    val nombre: String = "",
    val precio: Double = 0.0,
    val precioAnterior: Double = 0.0,
    val categoria: String = "Comida",
    val detalles: String = "",
    val imagenUrl: String = "",
    val imagenBase64: String = ""
)