package com.example.uvereats.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.transition.TransitionManager
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.uvereats.MainActivity
import com.example.uvereats.R
import com.example.uvereats.databinding.FragmentMapaBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.CampusZonas
import com.example.uvereats.utils.HorarioUtils
import com.example.uvereats.utils.ImageUtils
import com.example.uvereats.utils.ZonaCampus
import com.google.android.material.chip.Chip
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.infowindow.MarkerInfoWindow
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.util.Locale

class MapaFragment : Fragment(R.layout.fragment_mapa) {

    private var _binding: FragmentMapaBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PublicacionesViewModel by activityViewModels()
    private var locationOverlay: MyLocationNewOverlay? = null
    private val marcadoresVendedores = mutableListOf<Marker>()
    private val poligonosEntregaActivos = mutableListOf<Polygon>()
    private var poligonoFacultadSeleccionada: Polygon? = null

    private var pubSeleccionadaId: String? = null
    private var pubEnfocadaId: String? = null
    private var pubEnfocadaCache: Publicacion? = null
    private var filtrosExpandidos = false

    private var ignorarCambioTexto = false
    private var ignorarCambioPrecio = false
    private var ignorarCambioCategoria = false
    private var ignorarCambioZona = false

    private val requestLocationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            activarUbicacionUsuario()
        } else {
            binding.tvZonaCampus.text = getString(R.string.zona_campus_gps_off)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMapaBinding.bind(view)

        configurarMapa()
        configurarControlesZoom()
        configurarBuscadorYFiltrosMapa()
        configurarBotonesFacultades()
        configurarCerrarTarjeta()
        mostrarEstadoSinSeleccion(animar = false)
        observarPinesYFiltrosCompartidos()
        verificarPermisoGPS()
    }

    private fun configurarControlesZoom() {
        binding.btnZoomInMapa.setOnClickListener {
            binding.mapView.controller.zoomIn()
        }
        binding.btnZoomOutMapa.setOnClickListener {
            binding.mapView.controller.zoomOut()
        }
    }

    private fun configurarCerrarTarjeta() {
        binding.btnCerrarTarjetaMapa.setOnClickListener {
            limpiarPoligonoFacultad()
            mostrarEstadoSinSeleccion(animar = true)
        }
    }

    private fun limpiarPoligonoFacultad() {
        poligonoFacultadSeleccionada?.let {
            binding.mapView.overlays.remove(it)
            poligonoFacultadSeleccionada = null
        }
    }

    private fun mostrarEstadoSinSeleccion(animar: Boolean) {
        if (_binding == null) return
        if (animar) {
            TransitionManager.beginDelayedTransition(binding.rootMapa)
        }
        val estabaEnfocado = pubEnfocadaId != null
        pubSeleccionadaId = null
        pubEnfocadaId = null
        pubEnfocadaCache = null

        binding.cardDetalleMapa.visibility = View.VISIBLE
        binding.tvMapaInstruccion.text = getString(R.string.mapa_toca_pin)
        binding.btnCerrarTarjetaMapa.visibility = View.GONE
        binding.layoutContenidoVendedorMapa.visibility = View.GONE
        binding.btnMapaVerDirectorio.visibility = View.GONE
        mostrarZonasEntregaDe(null)

        if (estabaEnfocado) {
            renderizarMarcadores(viewModel.publicaciones.value.orEmpty())
        } else {
            marcadoresVendedores.forEach { it.closeInfoWindow() }
            binding.mapView.invalidate()
        }
    }

    private fun configurarBotonesFacultades() {
        val contenedor = binding.contenedorBotonesFacultades
        contenedor.removeAllViews()

        val density = resources.displayMetrics.density
        val bgColor = ContextCompat.getColor(requireContext(), R.color.bg_pantalla)
        val textColor = ContextCompat.getColor(requireContext(), R.color.texto_principal)

        for (zona in CampusZonas.ZONAS) {
            val pill = TextView(requireContext()).apply {
                text = "● ${zona.nombreCorto}"
                textSize = 12f
                setTextColor(textColor)
                setPadding(
                    (12 * density).toInt(),
                    (7 * density).toInt(),
                    (12 * density).toInt(),
                    (7 * density).toInt()
                )
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 20 * density
                    setColor(bgColor)
                    setStroke((1.5f * density).toInt(), zona.colorBorde)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (8 * density).toInt()
                }
                setOnClickListener {
                    irAFacultad(zona)
                }
            }
            contenedor.addView(pill)
        }
    }

    private fun irAFacultad(zona: ZonaCampus) {
        if (pubEnfocadaId != null) {
            mostrarEstadoSinSeleccion(animar = false)
        }
        limpiarPoligonoFacultad()

        val nuevoPoligono = Polygon(binding.mapView).apply {
            points = Polygon.pointsAsCircle(zona.centro, zona.radioMetros)
            fillPaint.color = zona.colorRelleno
            outlinePaint.color = zona.colorBorde
            outlinePaint.strokeWidth = 4f
            title = zona.nombre
        }
        poligonoFacultadSeleccionada = nuevoPoligono
        binding.mapView.overlays.add(0, nuevoPoligono)

        val zoomObjetivo = when {
            zona.radioMetros >= 180.0 -> 17.0
            zona.radioMetros >= 110.0 -> 17.6
            else -> 18.4
        }

        binding.mapView.controller.setZoom(zoomObjetivo)
        binding.mapView.controller.animateTo(zona.centro)
        binding.tvZonaCampus.text = zona.nombre
        binding.mapView.invalidate()
    }

    private fun configurarBuscadorYFiltrosMapa() {
        binding.etBuscarMapa.addTextChangedListener { editable ->
            val texto = editable?.toString().orEmpty()
            binding.btnLimpiarBusquedaMapa.visibility = if (texto.isNotEmpty()) View.VISIBLE else View.GONE
            if (ignorarCambioTexto) return@addTextChangedListener
            if (pubEnfocadaId != null) {
                mostrarEstadoSinSeleccion(animar = false)
            }
            viewModel.actualizarTextoBusqueda(texto)
        }

        binding.btnLimpiarBusquedaMapa.setOnClickListener {
            binding.etBuscarMapa.setText("")
            if (pubEnfocadaId != null) {
                mostrarEstadoSinSeleccion(animar = false)
            }
            viewModel.actualizarTextoBusqueda("")
        }

        binding.btnToggleFiltrosMapa.setOnClickListener {
            filtrosExpandidos = !filtrosExpandidos
            TransitionManager.beginDelayedTransition(binding.rootMapa)
            binding.contenedorFiltrosMapa.visibility =
                if (filtrosExpandidos) View.VISIBLE else View.GONE
            actualizarEstadoBotonFiltrosMapa()
        }

        binding.chipGroupCategoriasMapa.setOnCheckedStateChangeListener { group, checkedIds ->
            if (ignorarCambioCategoria) return@setOnCheckedStateChangeListener
            if (pubEnfocadaId != null) {
                mostrarEstadoSinSeleccion(animar = false)
            }
            val idSeleccionado = checkedIds.firstOrNull()
            val categoria = if (idSeleccionado != null) {
                group.findViewById<Chip>(idSeleccionado)?.tag?.toString()
                    ?: group.findViewById<Chip>(idSeleccionado)?.text?.toString()
                    ?: "Todas"
            } else {
                "Todas"
            }
            viewModel.actualizarCategoria(categoria)
            actualizarEstadoBotonFiltrosMapa()
        }

        val groupZonas = binding.chipGroupFacultadesMapa
        groupZonas.removeAllViews()
        val zonaGuardada = viewModel.zonaActiva.value ?: "Todas"
        val opcionesZonas = listOf("Todas" to "Todas las zonas") +
                CampusZonas.ZONAS.map { it.id to it.nombreCorto }

        for ((idZona, etiqueta) in opcionesZonas) {
            val chip = Chip(requireContext()).apply {
                id = View.generateViewId()
                text = etiqueta
                tag = idZona
                isCheckable = true
                isChecked = idZona.equals(zonaGuardada, ignoreCase = true)
                textSize = 12f
            }
            groupZonas.addView(chip)
        }

        groupZonas.setOnCheckedStateChangeListener { chipGroup, checkedIds ->
            if (ignorarCambioZona) return@setOnCheckedStateChangeListener
            if (pubEnfocadaId != null) {
                mostrarEstadoSinSeleccion(animar = false)
            }
            val idSeleccionado = checkedIds.firstOrNull()
            val zonaId = if (idSeleccionado != null) {
                chipGroup.findViewById<Chip>(idSeleccionado)?.tag?.toString() ?: "Todas"
            } else {
                "Todas"
            }
            viewModel.actualizarZona(zonaId)
            actualizarEstadoBotonFiltrosMapa()
        }

        binding.etPrecioMaximoMapa.addTextChangedListener { editable ->
            if (ignorarCambioPrecio) return@addTextChangedListener
            if (pubEnfocadaId != null) {
                mostrarEstadoSinSeleccion(animar = false)
            }
            val precioMax = editable?.toString()?.trim()?.toDoubleOrNull()
            viewModel.actualizarPrecioMaximo(precioMax)
            actualizarEstadoBotonFiltrosMapa()
        }

        actualizarEstadoBotonFiltrosMapa()
    }

    private fun actualizarEstadoBotonFiltrosMapa() {
        val categoriaActiva = viewModel.categoriaActiva.value ?: "Todas"
        val zonaActiva = viewModel.zonaActiva.value ?: "Todas"
        val tienePrecioMax = viewModel.precioMaximo.value != null

        var filtrosActivos = 0
        if (!categoriaActiva.equals("Todas", ignoreCase = true)) filtrosActivos++
        if (!zonaActiva.equals("Todas", ignoreCase = true)) filtrosActivos++
        if (tienePrecioMax) filtrosActivos++

        binding.btnToggleFiltrosMapa.text = when {
            filtrosExpandidos -> "Ocultar ▲"
            filtrosActivos > 0 -> "Filtros ($filtrosActivos) ▼"
            else -> "Filtros ▼"
        }

        val colorRes = if (filtrosExpandidos || filtrosActivos > 0) {
            R.color.texto_marca
        } else {
            R.color.texto_secundario
        }
        binding.btnToggleFiltrosMapa.setTextColor(ContextCompat.getColor(requireContext(), colorRes))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun configurarMapa() {
        val esriStreetMap = object : OnlineTileSourceBase(
            "EsriWorldStreetMap",
            0,
            19,
            256,
            "",
            arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/")
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val zoom = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                return "$baseUrl$zoom/$y/$x"
            }
        }

        val puntoCampus = GeoPoint(19.1656, -96.1145)
        val limitesVeracruzBoca = BoundingBox(19.2150, -96.0950, 19.1350, -96.1650)

        binding.mapView.apply {
            setDestroyMode(false)
            setTileSource(esriStreetMap)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 14.0
            maxZoomLevel = 20.5
            setScrollableAreaLimitDouble(limitesVeracruzBoca)

            post {
                val pendiente = (activity as? MainActivity)?.publicacionPendienteMapa
                if (pendiente != null) {
                    enfocarVendedor(pendiente)
                } else {
                    controller.setZoom(17.5)
                    controller.setCenter(puntoCampus)
                    invalidate()
                }
            }

            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        v.parent.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.parent.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
    }

    private fun mostrarZonasEntregaDe(pub: Publicacion?) {
        for (p in poligonosEntregaActivos) {
            binding.mapView.overlays.remove(p)
        }
        poligonosEntregaActivos.clear()

        if (pub == null || pub.zonasEntrega.isEmpty()) {
            binding.mapView.invalidate()
            return
        }

        for (zonaId in pub.zonasEntrega) {
            val zona = CampusZonas.obtenerPorId(zonaId) ?: continue
            val poligono = Polygon(binding.mapView).apply {
                points = Polygon.pointsAsCircle(zona.centro, zona.radioMetros)
                fillPaint.color = zona.colorRelleno
                outlinePaint.color = zona.colorBorde
                outlinePaint.strokeWidth = 3f
                title = zona.nombre
            }
            poligonosEntregaActivos.add(poligono)
            binding.mapView.overlays.add(0, poligono)
        }
        binding.mapView.invalidate()
    }

    private fun crearInfoWindowConCerrar(mapView: MapView): MarkerInfoWindow {
        return object : MarkerInfoWindow(R.layout.info_window_pin, mapView) {
            override fun onOpen(item: Any?) {
                super.onOpen(item)
                val btnCerrar = mView?.findViewById<TextView>(R.id.btnCerrarBubble)
                btnCerrar?.setOnClickListener {
                    close()
                }
            }
        }
    }

    private fun crearMarcadorVendedor(pub: Publicacion): Marker {
        val estadoTexto = if (HorarioUtils.estaAbierto(pub)) {
            getString(R.string.estado_abierto)
        } else {
            getString(R.string.estado_cerrado)
        }
        val verifTexto = if (pub.verificado) " ✓" else ""

        return Marker(binding.mapView).apply {
            relatedObject = pub.id
            position = GeoPoint(pub.latitud, pub.longitud)
            title = "${pub.nombreTienda}$verifTexto ($estadoTexto)"
            snippet = getString(
                R.string.mapa_pin_snippet,
                pub.productos.size,
                pub.horaApertura,
                pub.horaCierre
            )
            infoWindow = crearInfoWindowConCerrar(binding.mapView)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)

            setOnMarkerClickListener { m, _ ->
                marcadoresVendedores.forEach { it.closeInfoWindow() }
                limpiarPoligonoFacultad()
                pubSeleccionadaId = pub.id
                mostrarDetalleEnTarjeta(pub)
                m.showInfoWindow()
                true
            }
        }
    }

    private fun renderizarMarcadores(aprobadas: List<Publicacion>) {
        if (_binding == null) return

        for (m in marcadoresVendedores) {
            m.closeInfoWindow()
            binding.mapView.overlays.remove(m)
        }
        marcadoresVendedores.clear()

        val pubEnfocada = pubEnfocadaId?.let { idEnfocado ->
            aprobadas.find { it.id == idEnfocado }
                ?: pubEnfocadaCache?.takeIf { it.id == idEnfocado }
        }

        if (pubEnfocada != null) {
            val tienePin = pubEnfocada.latitud != 0.0 && pubEnfocada.longitud != 0.0
            binding.tvEstadoFiltroMapa.text = if (tienePin) {
                "Ubicación de ${pubEnfocada.nombreTienda}"
            } else {
                "Zonas de entrega de ${pubEnfocada.nombreTienda}"
            }

            if (tienePin) {
                val marker = crearMarcadorVendedor(pubEnfocada)
                marcadoresVendedores.add(marker)
                binding.mapView.overlays.add(marker)
            }
            binding.mapView.invalidate()
            return
        }

        val puestosConPin = aprobadas.filter { it.latitud != 0.0 && it.longitud != 0.0 }
        val categoriaActual = viewModel.categoriaActiva.value ?: "Todas"
        val zonaActual = viewModel.zonaActiva.value ?: "Todas"
        val nombreZonaFiltro = if (zonaActual == "Todas") {
            ""
        } else {
            " • ${CampusZonas.obtenerPorId(zonaActual)?.nombreCorto ?: zonaActual}"
        }

        binding.tvEstadoFiltroMapa.text = if (categoriaActual == "Todas") {
            "${getString(R.string.mapa_puestos_total, puestosConPin.size)}$nombreZonaFiltro"
        } else {
            "${getString(R.string.mapa_puestos_categoria, categoriaActual, puestosConPin.size)}$nombreZonaFiltro"
        }

        for (pub in puestosConPin) {
            val marker = crearMarcadorVendedor(pub)
            marcadoresVendedores.add(marker)
            binding.mapView.overlays.add(marker)
        }

        binding.mapView.invalidate()
    }

    private fun observarPinesYFiltrosCompartidos() {
        viewModel.textoBusqueda.observe(viewLifecycleOwner) { textoVm ->
            val textoActual = binding.etBuscarMapa.text.toString()
            if (textoActual != textoVm) {
                ignorarCambioTexto = true
                binding.etBuscarMapa.setText(textoVm)
                binding.etBuscarMapa.setSelection(textoVm.length)
                ignorarCambioTexto = false
            }
            binding.btnLimpiarBusquedaMapa.visibility = if (textoVm.isNotEmpty()) View.VISIBLE else View.GONE
        }

        viewModel.categoriaActiva.observe(viewLifecycleOwner) { catVm ->
            val group = binding.chipGroupCategoriasMapa
            for (i in 0 until group.childCount) {
                val chip = group.getChildAt(i) as? Chip ?: continue
                if (chip.tag?.toString().equals(catVm, ignoreCase = true) && !chip.isChecked) {
                    ignorarCambioCategoria = true
                    chip.isChecked = true
                    ignorarCambioCategoria = false
                    break
                }
            }
            actualizarEstadoBotonFiltrosMapa()
        }

        viewModel.zonaActiva.observe(viewLifecycleOwner) { zonaVm ->
            val group = binding.chipGroupFacultadesMapa
            for (i in 0 until group.childCount) {
                val chip = group.getChildAt(i) as? Chip ?: continue
                if (chip.tag?.toString().equals(zonaVm, ignoreCase = true) && !chip.isChecked) {
                    ignorarCambioZona = true
                    chip.isChecked = true
                    ignorarCambioZona = false
                    break
                }
            }
            actualizarEstadoBotonFiltrosMapa()
        }

        viewModel.precioMaximo.observe(viewLifecycleOwner) { precioVm ->
            val actual = binding.etPrecioMaximoMapa.text?.toString()?.trim()?.toDoubleOrNull()
            if (actual != precioVm) {
                ignorarCambioPrecio = true
                val textoNuevo = if (precioVm == null) {
                    ""
                } else if (precioVm % 1.0 == 0.0) {
                    precioVm.toInt().toString()
                } else {
                    precioVm.toString()
                }
                binding.etPrecioMaximoMapa.setText(textoNuevo)
                binding.etPrecioMaximoMapa.setSelection(textoNuevo.length)
                ignorarCambioPrecio = false
            }
            actualizarEstadoBotonFiltrosMapa()
        }

        viewModel.publicaciones.observe(viewLifecycleOwner) { aprobadas ->
            renderizarMarcadores(aprobadas)

            val pendiente = (activity as? MainActivity)?.publicacionPendienteMapa
            if (pendiente != null) {
                enfocarVendedor(pendiente)
            } else if (pubSeleccionadaId != null) {
                val seleccionada = aprobadas.find { it.id == pubSeleccionadaId }
                    ?: pubEnfocadaCache?.takeIf { it.id == pubSeleccionadaId }
                if (seleccionada != null) {
                    mostrarDetalleEnTarjeta(seleccionada)
                } else {
                    mostrarEstadoSinSeleccion(animar = false)
                }
            } else {
                mostrarEstadoSinSeleccion(animar = false)
            }
        }
    }

    fun enfocarVendedor(pub: Publicacion) {
        if (_binding == null) return

        val tienePinFijo = pub.latitud != 0.0 && pub.longitud != 0.0
        val zonasPub = pub.zonasEntrega.mapNotNull { CampusZonas.obtenerPorId(it) }
        val primeraZonaEntrega = zonasPub.firstOrNull()
        if (!tienePinFijo && primeraZonaEntrega == null) return

        pubEnfocadaId = pub.id
        pubEnfocadaCache = pub
        pubSeleccionadaId = pub.id
        (activity as? MainActivity)?.publicacionPendienteMapa = null

        renderizarMarcadores(viewModel.publicaciones.value.orEmpty())
        mostrarDetalleEnTarjeta(pub)

        val destino = if (tienePinFijo) {
            GeoPoint(pub.latitud, pub.longitud)
        } else {
            primeraZonaEntrega!!.centro
        }
        val zoomObjetivo = when {
            tienePinFijo -> 19.0
            zonasPub.size > 1 -> 16.2
            else -> 17.5
        }

        binding.mapView.post {
            if (_binding == null) return@post
            binding.mapView.controller.setZoom(zoomObjetivo)
            binding.mapView.controller.animateTo(destino)

            marcadoresVendedores.forEach { it.closeInfoWindow() }
            if (tienePinFijo) {
                marcadoresVendedores.find { it.relatedObject == pub.id }?.showInfoWindow()
            }
            binding.mapView.invalidate()
        }
    }

    private fun mostrarDetalleEnTarjeta(pub: Publicacion) {
        TransitionManager.beginDelayedTransition(binding.rootMapa)
        binding.cardDetalleMapa.visibility = View.VISIBLE
        binding.tvMapaInstruccion.text = getString(R.string.mapa_toca_pin)
        binding.btnCerrarTarjetaMapa.visibility = View.VISIBLE
        binding.layoutContenidoVendedorMapa.visibility = View.VISIBLE
        limpiarPoligonoFacultad()
        mostrarZonasEntregaDe(pub)

        val estado = if (HorarioUtils.estaAbierto(pub)) {
            getString(R.string.estado_abierto)
        } else {
            getString(R.string.estado_cerrado)
        }
        val verif = if (pub.verificado) " ✓" else ""
        val prom = pub.calcularPromedioEstrellas()
        val estrellas = if (pub.calificaciones.isNotEmpty()) {
            String.format(Locale.getDefault(), " • ★ %.1f", prom)
        } else {
            ""
        }

        val facultadesEntrega = CampusZonas.textoZonasLista(pub.zonasEntrega)
        val ubicacionLabel = when {
            facultadesEntrega.isNotEmpty() -> getString(R.string.entrega_en_facultades, facultadesEntrega)
            pub.zonaCampus.isNotEmpty() -> CampusZonas.textoZona(pub.zonaCampus)
            else -> HorarioUtils.textoModalidad(pub.modalidadEntrega)
        }

        binding.tvMapaVendedorNombre.text = "${pub.nombreTienda}$verif ($estado)$estrellas"
        binding.tvMapaVendedorDetalle.text = "$ubicacionLabel • ${pub.horaApertura}-${pub.horaCierre}"

        ImageUtils.cargarImagen(
            imageView = binding.ivMapaPerfil,
            url = pub.fotoPerfilUrl,
            base64Fallback = pub.fotoPerfilBase64,
            placeholderRes = android.R.drawable.ic_menu_myplaces,
            habilitarZoom = true
        )

        binding.btnMapaVerDirectorio.visibility = View.VISIBLE
        binding.btnMapaVerDirectorio.setOnClickListener {
            (activity as? MainActivity)?.irADirectorioConVendedor(pub)
        }
    }

    private fun verificarPermisoGPS() {
        val fineGranted = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted) {
            activarUbicacionUsuario()
        } else {
            requestLocationPermission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun activarUbicacionUsuario() {
        locationOverlay = MyLocationNewOverlay(
            GpsMyLocationProvider(requireContext()),
            binding.mapView
        ).apply {
            enableMyLocation()
        }
        binding.mapView.overlays.add(locationOverlay)
        binding.tvZonaCampus.text = getString(R.string.zona_campus_gps_on)
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
        val pendiente = (activity as? MainActivity)?.publicacionPendienteMapa
        if (pendiente != null) {
            enfocarVendedor(pendiente)
        }
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.mapView.onDetach()
        _binding = null
    }
}