package com.example.uvereats.ui.home

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.CampusZonas
import com.example.uvereats.utils.HorarioUtils
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class PublicacionesViewModel : ViewModel() {

    enum class CriterioOrden {
        RECIENTES,
        ABIERTOS_PRIMERO,
        ABC,
        CALIFICACION,
        PRECIO_MENOR
    }

    private val db = FirebaseFirestore.getInstance()
    private var listenerRegistration: ListenerRegistration? = null
    private var listaCruda: List<Publicacion> = emptyList()

    private val _publicaciones = MutableLiveData<List<Publicacion>>(emptyList())
    val publicaciones: LiveData<List<Publicacion>> = _publicaciones

    private val _textoBusqueda = MutableLiveData("")
    val textoBusqueda: LiveData<String> = _textoBusqueda

    private val _categoriaActiva = MutableLiveData("Todas")
    val categoriaActiva: LiveData<String> = _categoriaActiva

    private val _zonaActiva = MutableLiveData("Todas")
    val zonaActiva: LiveData<String> = _zonaActiva

    private val _precioMaximo = MutableLiveData<Double?>(null)
    val precioMaximo: LiveData<Double?> = _precioMaximo

    private val _ordenActual = MutableLiveData(CriterioOrden.RECIENTES)

    private val _cargando = MutableLiveData(false)
    val cargando: LiveData<Boolean> = _cargando

    private val _error = MutableLiveData<String?>(null)
    val error: LiveData<String?> = _error

    init {
        cargarPublicaciones()
    }

    fun cargarPublicaciones() {
        _cargando.value = true
        listenerRegistration?.remove()

        listenerRegistration = db.collection("publicaciones")
            .whereEqualTo("estado", "APROBADA")
            .addSnapshotListener { snapshots, exception ->
                _cargando.value = false
                if (exception != null) {
                    _error.value = exception.message
                    return@addSnapshotListener
                }

                _error.value = null
                listaCruda = snapshots?.documents?.mapNotNull { doc ->
                    doc.toObject(Publicacion::class.java)?.apply { id = doc.id }
                }?.filter { it.activa } ?: emptyList()

                aplicarFiltrosYOrden()
            }
    }

    fun actualizarTextoBusqueda(texto: String) {
        if (_textoBusqueda.value != texto) {
            _textoBusqueda.value = texto
            aplicarFiltrosYOrden()
        }
    }

    fun actualizarCategoria(categoria: String) {
        if (_categoriaActiva.value != categoria) {
            _categoriaActiva.value = categoria
            aplicarFiltrosYOrden()
        }
    }

    fun actualizarZona(zonaId: String) {
        if (_zonaActiva.value != zonaId) {
            _zonaActiva.value = zonaId
            aplicarFiltrosYOrden()
        }
    }

    fun actualizarPrecioMaximo(precioMax: Double?) {
        if (_precioMaximo.value != precioMax) {
            _precioMaximo.value = precioMax
            aplicarFiltrosYOrden()
        }
    }

    fun actualizarOrden(criterio: CriterioOrden) {
        if (_ordenActual.value != criterio) {
            _ordenActual.value = criterio
            aplicarFiltrosYOrden()
        }
    }

    private fun aplicarFiltrosYOrden() {
        val cat = _categoriaActiva.value ?: "Todas"
        val zonaFiltro = _zonaActiva.value ?: "Todas"
        val zonaObj = if (zonaFiltro.equals("Todas", ignoreCase = true)) {
            null
        } else {
            CampusZonas.obtenerPorId(zonaFiltro)
        }
        val maxPrecio = _precioMaximo.value
        val query = (_textoBusqueda.value ?: "").trim().lowercase(Locale.getDefault())
        val criterio = _ordenActual.value ?: CriterioOrden.RECIENTES

        val filtrada = listaCruda.filter { pub ->
            val cumpleCategoria = cat.equals("Todas", ignoreCase = true) || pub.productos.any {
                it.categoria.equals(cat, ignoreCase = true)
            }

            val cumpleZona = if (zonaFiltro.equals("Todas", ignoreCase = true)) {
                true
            } else {
                val coincideId = pub.zonaCampus.equals(zonaFiltro, ignoreCase = true) ||
                        pub.zonasEntrega.any { it.equals(zonaFiltro, ignoreCase = true) }

                val coincidePinEnRadio = zonaObj != null &&
                        pub.latitud != 0.0 && pub.longitud != 0.0 &&
                        distanciaMetros(
                            pub.latitud,
                            pub.longitud,
                            zonaObj.centro.latitude,
                            zonaObj.centro.longitude
                        ) <= zonaObj.radioMetros + 25.0

                coincideId || coincidePinEnRadio
            }

            val cumplePrecio = maxPrecio == null || pub.productos.any {
                it.precio <= maxPrecio
            }

            val nombreZonaFija = CampusZonas.textoZona(pub.zonaCampus).lowercase(Locale.getDefault())
            val nombresZonasEntrega = pub.zonasEntrega
                .joinToString(" ") { CampusZonas.textoZona(it).lowercase(Locale.getDefault()) }

            val cumpleTexto = query.isEmpty() ||
                    pub.nombreTienda.lowercase(Locale.getDefault()).contains(query) ||
                    pub.descripcion.lowercase(Locale.getDefault()).contains(query) ||
                    pub.zonaCampus.lowercase(Locale.getDefault()).contains(query) ||
                    nombreZonaFija.contains(query) ||
                    pub.zonasEntrega.any { it.lowercase(Locale.getDefault()).contains(query) } ||
                    nombresZonasEntrega.contains(query) ||
                    pub.productos.any {
                        it.nombre.lowercase(Locale.getDefault()).contains(query) ||
                                it.detalles.lowercase(Locale.getDefault()).contains(query)
                    }

            cumpleCategoria && cumpleZona && cumplePrecio && cumpleTexto
        }

        val comparadorBase = compareByDescending<Publicacion> { it.anclada }
        val comparadorFinal = when (criterio) {
            CriterioOrden.ABIERTOS_PRIMERO -> comparadorBase
                .thenByDescending { HorarioUtils.estaAbierto(it) }
                .thenByDescending { it.fechaCreacion }
            CriterioOrden.ABC -> comparadorBase
                .thenBy { it.nombreTienda.lowercase(Locale.getDefault()) }
            CriterioOrden.CALIFICACION -> comparadorBase
                .thenByDescending { it.calcularPromedioEstrellas() }
                .thenByDescending { it.calificaciones.size }
            CriterioOrden.PRECIO_MENOR -> comparadorBase
                .thenBy { it.productos.minOfOrNull { prod -> prod.precio } ?: Double.MAX_VALUE }
            CriterioOrden.RECIENTES -> comparadorBase
                .thenByDescending { it.fechaCreacion }
        }

        _publicaciones.value = filtrada.sortedWith(comparadorFinal)
    }

    private fun distanciaMetros(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    override fun onCleared() {
        super.onCleared()
        listenerRegistration?.remove()
    }
}