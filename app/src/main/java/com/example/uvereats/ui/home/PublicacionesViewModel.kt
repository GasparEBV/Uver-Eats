package com.example.uvereats.ui.home

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.HorarioUtils
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class PublicacionesViewModel : ViewModel() {

    enum class CriterioOrden {
        RECIENTES,
        ABIERTOS_PRIMERO,
        ABC,
        CALIFICACION,
        PRECIO_MENOR
    }

    private val db = FirebaseFirestore.getInstance()
    private var todasLasActivas: List<Publicacion> = emptyList()

    private var filtroTextoRaw: String = ""
    private var filtroCategoria: String = "Todas"
    private var filtroPrecioMax: Double? = null
    private var criterioOrden: CriterioOrden = CriterioOrden.RECIENTES

    private val _publicaciones = MutableLiveData<List<Publicacion>>(emptyList())
    val publicaciones: LiveData<List<Publicacion>> = _publicaciones

    private val _textoBusqueda = MutableLiveData("")
    val textoBusqueda: LiveData<String> = _textoBusqueda

    private val _categoriaActiva = MutableLiveData("Todas")
    val categoriaActiva: LiveData<String> = _categoriaActiva

    private val _cargando = MutableLiveData(false)
    val cargando: LiveData<Boolean> = _cargando

    private val _error = MutableLiveData<String?>(null)
    val error: LiveData<String?> = _error

    init {
        cargarPublicaciones()
    }

    fun cargarPublicaciones() {
        if (_cargando.value == true) return
        _cargando.value = true
        _error.value = null

        db.collection("publicaciones")
            .whereEqualTo("estado", "APROBADA")
            .get()
            .addOnSuccessListener { snapshots ->
                todasLasActivas = (snapshots?.toObjects(Publicacion::class.java) ?: emptyList())
                    .filter { it.activa }
                aplicarFiltrosYOrden()
                _cargando.value = false
            }
            .addOnFailureListener { e ->
                _error.value = e.message
                _cargando.value = false
            }
    }

    fun actualizarTextoBusqueda(texto: String) {
        if (filtroTextoRaw == texto) return
        filtroTextoRaw = texto
        _textoBusqueda.value = texto
        aplicarFiltrosYOrden()
    }

    fun actualizarCategoria(categoria: String) {
        if (filtroCategoria == categoria) return
        filtroCategoria = categoria
        _categoriaActiva.value = categoria
        aplicarFiltrosYOrden()
    }

    fun actualizarPrecioMaximo(precioMax: Double?) {
        filtroPrecioMax = precioMax
        aplicarFiltrosYOrden()
    }

    fun actualizarOrden(nuevoOrden: CriterioOrden) {
        criterioOrden = nuevoOrden
        aplicarFiltrosYOrden()
    }

    private fun aplicarFiltrosYOrden() {
        val query = filtroTextoRaw.trim().lowercase(Locale.getDefault())

        val filtradas = todasLasActivas.filter { pub ->
            val coincideTexto = query.isEmpty() ||
                    pub.nombreTienda.lowercase(Locale.getDefault()).contains(query) ||
                    pub.descripcion.lowercase(Locale.getDefault()).contains(query) ||
                    pub.productos.any {
                        it.nombre.lowercase(Locale.getDefault()).contains(query) ||
                                it.detalles.lowercase(Locale.getDefault()).contains(query)
                    }

            val coincideCategoria = filtroCategoria == "Todas" ||
                    pub.productos.any {
                        it.categoria.ifEmpty { "Comida" }.equals(filtroCategoria, ignoreCase = true)
                    }

            val coincidePrecio = filtroPrecioMax == null ||
                    pub.productos.any { it.precio <= filtroPrecioMax!! }

            coincideTexto && coincideCategoria && coincidePrecio
        }

        val comparador = when (criterioOrden) {
            CriterioOrden.RECIENTES -> compareByDescending<Publicacion> { it.anclada }
                .thenByDescending { it.fechaCreacion }
            CriterioOrden.ABIERTOS_PRIMERO -> compareByDescending<Publicacion> { it.anclada }
                .thenByDescending { HorarioUtils.estaAbierto(it) }
                .thenByDescending { it.fechaCreacion }
            CriterioOrden.ABC -> compareByDescending<Publicacion> { it.anclada }
                .thenBy { it.nombreTienda.lowercase(Locale.getDefault()) }
            CriterioOrden.CALIFICACION -> compareByDescending<Publicacion> { it.anclada }
                .thenByDescending { it.calcularPromedioEstrellas() }
                .thenByDescending { it.calificaciones.size }
            CriterioOrden.PRECIO_MENOR -> compareByDescending<Publicacion> { it.anclada }
                .thenBy { it.productos.minOfOrNull { p -> p.precio } ?: Double.MAX_VALUE }
        }

        _publicaciones.value = filtradas.sortedWith(comparador)
    }
}