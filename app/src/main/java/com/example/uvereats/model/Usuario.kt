package com.example.uvereats.model

data class Usuario(
    val uid: String = "",
    val matricula: String = "",
    val correo: String = "",
    val rol: String = "ESTUDIANTE" // "ESTUDIANTE" o "MODERADOR"
)