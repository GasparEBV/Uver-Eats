package com.example.uvereats.utils

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

object ThemeHelper {

    private const val PREFS_NAME = "uvereats_tema"
    private const val KEY_MODO_TEMA = "modo_tema"

    const val MODO_SISTEMA = "SYSTEM"
    const val MODO_CLARO = "LIGHT"
    const val MODO_OSCURO = "DARK"

    fun obtenerModoGuardado(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_MODO_TEMA, MODO_SISTEMA) ?: MODO_SISTEMA
    }

    fun guardarYAplicarModo(context: Context, modo: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODO_TEMA, modo)
            .apply()
        aplicarModo(modo)
    }

    fun aplicarTemaGuardado(context: Context) {
        aplicarModo(obtenerModoGuardado(context))
    }

    private fun aplicarModo(modo: String) {
        val nightMode = when (modo) {
            MODO_CLARO -> AppCompatDelegate.MODE_NIGHT_NO
            MODO_OSCURO -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }
}