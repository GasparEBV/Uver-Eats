package com.example.uvereats.utils

import org.osmdroid.util.GeoPoint

data class ZonaCampus(
    val id: String,
    val nombre: String,
    val nombreCorto: String,
    val centro: GeoPoint,
    val radioMetros: Double,
    val colorRelleno: Int,
    val colorBorde: Int
)

object CampusZonas {

    val ZONAS = listOf(
        // Macro-zona primero para que las facultades internas se dibujen encima
        ZonaCampus(
            id = "CM",
            nombre = "Campus Mocambo",
            nombreCorto = "Mocambo",
            centro = GeoPoint(19.160739, -96.111323),
            radioMetros = 200.0,
            colorRelleno = 0x18475569, // Gris pizarra suave (fondo de campus)
            colorBorde = 0x99475569.toInt()
        ),
        ZonaCampus(
            id = "FIEE",
            nombre = "Facultad de Ingeniería (FIEE)",
            nombreCorto = "FIEE",
            centro = GeoPoint(19.165596, -96.114147),
            radioMetros = 130.0,
            colorRelleno = 0x2E153E75, // Azul marino UV
            colorBorde = 0xCC153E75.toInt()
        ),
        ZonaCampus(
            id = "FCQ",
            nombre = "Facultad de Ciencias Químicas",
            nombreCorto = "Ciencias Químicas",
            centro = GeoPoint(19.165173, -96.114571),
            radioMetros = 50.0,
            colorRelleno = 0x2ED97706, // Ámbar / Dorado
            colorBorde = 0xCCD97706.toInt()
        ),
        ZonaCampus(
            id = "EF",
            nombre = "Facultad de Educación Física",
            nombreCorto = "Educación Física",
            centro = GeoPoint(19.161456, -96.114632),
            radioMetros = 160.0,
            colorRelleno = 0x2E16A34A, // Verde UV
            colorBorde = 0xCC16A34A.toInt()
        ),
        ZonaCampus(
            id = "USBI",
            nombre = "USBI / Biblioteca Veracruz",
            nombreCorto = "USBI",
            centro = GeoPoint(19.160210, -96.110228),
            radioMetros = 50.0,
            colorRelleno = 0x2E0F766E, // Verde petróleo (Teal)
            colorBorde = 0xCC0F766E.toInt()
        ),
        ZonaCampus(
            id = "FCA",
            nombre = "Contaduría y Administración (FCA)",
            nombreCorto = "FCA",
            centro = GeoPoint(19.160121, -96.110861),
            radioMetros = 40.0,
            colorRelleno = 0x2E0284C7, // Azul cielo
            colorBorde = 0xCC0284C7.toInt()
        ),
        ZonaCampus(
            id = "FCTC",
            nombre = "Facultad de Ciencias y Técnicas de la Comunicación",
            nombreCorto = "Comunicación",
            centro = GeoPoint(19.160758, -96.112754),
            radioMetros = 40.0,
            colorRelleno = 0x2E7C3AED, // Violeta
            colorBorde = 0xCC7C3AED.toInt()
        ),
        ZonaCampus(
            id = "FP",
            nombre = "Facultad de Pedagogía",
            nombreCorto = "Pedagogía",
            centro = GeoPoint(19.161456, -96.112633),
            radioMetros = 40.0,
            colorRelleno = 0x2EDB2777, // Rosa magenta
            colorBorde = 0xCCDB2777.toInt()
        ),
        ZonaCampus(
            id = "FSEA",
            nombre = "Facultad de Sistema de Enseñanza Abierta",
            nombreCorto = "Enseñanza Abierta",
            centro = GeoPoint(19.160136, -96.113087),
            radioMetros = 40.0,
            colorRelleno = 0x2EEA580C, // Naranja intenso
            colorBorde = 0xCCEA580C.toInt()
        ),
        ZonaCampus(
            id = "FO",
            nombre = "Facultad de Odontología",
            nombreCorto = "Odontología",
            centro = GeoPoint(19.160982, -96.110894),
            radioMetros = 50.0,
            colorRelleno = 0x2E0891B2, // Cian / Turquesa
            colorBorde = 0xCC0891B2.toInt()
        ),
        ZonaCampus(
            id = "UVDC",
            nombre = "Universidad Veracruzana Difusión Cultural",
            nombreCorto = "Difusión Cultural",
            centro = GeoPoint(19.198982, -96.136502),
            radioMetros = 30.0,
            colorRelleno = 0x2EC026D3, // Fucsia / Púrpura brillante
            colorBorde = 0xCCC026D3.toInt()
        ),
        ZonaCampus(
            id = "SALUD",
            nombre = "Facultad de Medicina",
            nombreCorto = "Medicina",
            centro = GeoPoint(19.186077, -96.131085),
            radioMetros = 50.0,
            colorRelleno = 0x2EDC2626, // Rojo carmesí
            colorBorde = 0xCCDC2626.toInt()
        )
    )

    fun obtenerPorId(id: String): ZonaCampus? =
        ZONAS.find { it.id.equals(id, ignoreCase = true) }

    fun textoZona(id: String): String =
        obtenerPorId(id)?.nombre ?: ""

    fun textoZonasLista(ids: List<String>): String =
        ids.mapNotNull { obtenerPorId(it)?.nombreCorto }.joinToString(", ")
}