package com.example.uvereats.model

data class Usuario(
    val uid: String = "",
    val correo: String = "",
    val rol: String = "COMPRADOR" // "COMPRADOR", "VENDEDOR" o "MODERADOR"
)