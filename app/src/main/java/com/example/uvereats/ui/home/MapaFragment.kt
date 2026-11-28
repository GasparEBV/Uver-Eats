package com.example.uvereats.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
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
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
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
    private var tarjetaCerradaPorUsuario = false
    private var ignorarCambioTexto = false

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
        configurarBuscadorMapa()
        configurarBotonesFacultades()
        configurarCerrarTarjeta()
        observarPinesFiltrados()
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
            tarjetaCerradaPorUsuario = true
            binding.cardDetalleMapa.visibility = View.GONE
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
        poligonoFacultadSeleccionada?.let { binding.mapView.overlays.remove(it) }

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

    private fun configurarBuscadorMapa() {
        binding.etBuscarMapa.addTextChangedListener { editable ->
            val texto = editable?.toString().orEmpty()
            binding.btnLimpiarBusquedaMapa.visibility = if (texto.isNotEmpty()) View.VISIBLE else View.GONE
            if (ignorarCambioTexto) return@addTextChangedListener
            viewModel.actualizarTextoBusqueda(texto)
        }

        binding.btnLimpiarBusquedaMapa.setOnClickListener {
            binding.etBuscarMapa.setText("")
            viewModel.actualizarTextoBusqueda("")
        }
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

    private fun observarPinesFiltrados() {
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

        viewModel.publicaciones.observe(viewLifecycleOwner) { aprobadas ->
            for (m in marcadoresVendedores) {
                binding.mapView.overlays.remove(m)
            }
            marcadoresVendedores.clear()

            val puestosConPin = aprobadas.filter { it.latitud != 0.0 && it.longitud != 0.0 }
            val categoriaActual = viewModel.categoriaActiva.value ?: "Todas"
            val zonaActual = viewModel.zonaActiva.value ?: "Todas"
            val nombreZonaFiltro = if (zonaActual == "Todas") "" else " • ${CampusZonas.obtenerPorId(zonaActual)?.nombreCorto ?: zonaActual}"

            binding.tvEstadoFiltroMapa.text = if (categoriaActual == "Todas") {
                "${getString(R.string.mapa_puestos_total, puestosConPin.size)}$nombreZonaFiltro"
            } else {
                "${getString(R.string.mapa_puestos_categoria, categoriaActual, puestosConPin.size)}$nombreZonaFiltro"
            }

            for (pub in puestosConPin) {
                val estadoTexto = if (HorarioUtils.estaAbierto(pub)) {
                    getString(R.string.estado_abierto)
                } else {
                    getString(R.string.estado_cerrado)
                }
                val verifTexto = if (pub.verificado) " ✓" else ""

                val marker = Marker(binding.mapView).apply {
                    relatedObject = pub.id
                    position = GeoPoint(pub.latitud, pub.longitud)
                    title = "${pub.nombreTienda}$verifTexto ($estadoTexto)"
                    snippet = getString(
                        R.string.mapa_pin_snippet,
                        pub.productos.size,
                        pub.horaApertura,
                        pub.horaCierre
                    )
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)

                    setOnMarkerClickListener { m, _ ->
                        tarjetaCerradaPorUsuario = false
                        pubSeleccionadaId = pub.id
                        mostrarDetalleEnTarjeta(pub)
                        m.showInfoWindow()
                        true
                    }
                }
                marcadoresVendedores.add(marker)
                binding.mapView.overlays.add(marker)
            }

            val pendiente = (activity as? MainActivity)?.publicacionPendienteMapa
            if (pendiente != null) {
                enfocarVendedor(pendiente)
            } else if (!tarjetaCerradaPorUsuario && aprobadas.isNotEmpty()) {
                val seleccionada = aprobadas.find { it.id == pubSeleccionadaId }
                    ?: puestosConPin.firstOrNull()
                    ?: aprobadas.first()
                pubSeleccionadaId = seleccionada.id
                mostrarDetalleEnTarjeta(seleccionada)
            } else if (aprobadas.isEmpty()) {
                pubSeleccionadaId = null
                mostrarZonasEntregaDe(null)
                binding.tvMapaVendedorNombre.text = getString(R.string.mapa_sin_puestos)
                binding.tvMapaVendedorDetalle.text = getString(R.string.mapa_sin_puestos_desc)
                binding.btnMapaVerDirectorio.visibility = View.GONE
            }

            binding.mapView.invalidate()
        }
    }

    fun enfocarVendedor(pub: Publicacion) {
        if (_binding == null) return

        val tienePinFijo = pub.latitud != 0.0 && pub.longitud != 0.0
        val primeraZonaEntrega = pub.zonasEntrega.firstOrNull()?.let { CampusZonas.obtenerPorId(it) }
        if (!tienePinFijo && primeraZonaEntrega == null) return

        tarjetaCerradaPorUsuario = false
        pubSeleccionadaId = pub.id
        (activity as? MainActivity)?.publicacionPendienteMapa = null

        mostrarDetalleEnTarjeta(pub)

        val destino = if (tienePinFijo) {
            GeoPoint(pub.latitud, pub.longitud)
        } else {
            primeraZonaEntrega!!.centro
        }
        val zoomObjetivo = if (tienePinFijo) 19.0 else 17.5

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
        binding.cardDetalleMapa.visibility = View.VISIBLE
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