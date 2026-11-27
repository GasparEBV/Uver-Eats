package com.example.uvereats.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.uvereats.MainActivity
import com.example.uvereats.R
import com.example.uvereats.databinding.FragmentMapaBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.HorarioUtils
import com.example.uvereats.utils.ImageUtils
import com.example.uvereats.utils.WhatsAppHelper
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.util.Locale

class MapaFragment : Fragment(R.layout.fragment_mapa) {

    private var _binding: FragmentMapaBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PublicacionesViewModel by activityViewModels()
    private var locationOverlay: MyLocationNewOverlay? = null
    private val marcadoresVendedores = mutableListOf<Marker>()
    private var pubSeleccionadaId: String? = null
    private var ignorarCambioTexto = false

    private val requestLocationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            activarUbicacionUsuario()
        } else {
            binding.tvZonaCampus.text = "Campus Universitario • GPS desactivado"
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMapaBinding.bind(view)

        configurarMapa()
        configurarBuscadorMapa()
        observarPinesFiltrados()
        verificarPermisoGPS()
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

        val puntoCampus = GeoPoint(19.1652, -96.1144)

        val limitesCampus = BoundingBox(
            19.1678,
            -96.1118,
            19.1628,
            -96.1170
        )

        binding.mapView.apply {
            setDestroyMode(false)
            setTileSource(esriStreetMap)
            setMultiTouchControls(true)
            minZoomLevel = 16.5
            maxZoomLevel = 19.0
            setScrollableAreaLimitDouble(limitesCampus)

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

            val categoriaActual = viewModel.categoriaActiva.value ?: "Todas"
            binding.tvEstadoFiltroMapa.text = if (categoriaActual == "Todas") {
                "Puestos en mapa: ${aprobadas.size}"
            } else {
                "Categoría: $categoriaActual • Puestos en mapa: ${aprobadas.size}"
            }

            for (pub in aprobadas) {
                val estadoTexto = if (HorarioUtils.estaAbierto(pub)) "Abierto" else "Cerrado"
                val verifTexto = if (pub.verificado) " ✓" else ""

                val marker = Marker(binding.mapView).apply {
                    relatedObject = pub.id
                    position = GeoPoint(pub.latitud, pub.longitud)
                    title = "${pub.nombreTienda}$verifTexto ($estadoTexto)"
                    snippet = "${pub.productos.size} productos • ${pub.horaApertura} - ${pub.horaCierre}"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)

                    setOnMarkerClickListener { m, _ ->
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
            } else if (aprobadas.isNotEmpty()) {
                val seleccionada = aprobadas.find { it.id == pubSeleccionadaId } ?: aprobadas.first()
                pubSeleccionadaId = seleccionada.id
                mostrarDetalleEnTarjeta(seleccionada)
            } else {
                pubSeleccionadaId = null
                binding.tvMapaVendedorNombre.text = "Sin puestos con este filtro"
                binding.tvMapaVendedorDetalle.text = "Prueba cambiar la categoría o el texto de búsqueda"
                binding.btnMapaWhatsapp.visibility = View.GONE
            }

            binding.mapView.invalidate()
        }
    }

    fun enfocarVendedor(pub: Publicacion) {
        if (_binding == null) return
        if (pub.latitud == 0.0 && pub.longitud == 0.0) return

        pubSeleccionadaId = pub.id
        (activity as? MainActivity)?.publicacionPendienteMapa = null

        val destino = GeoPoint(pub.latitud, pub.longitud)
        binding.mapView.post {
            if (_binding == null) return@post
            binding.mapView.controller.setZoom(18.5)
            binding.mapView.controller.animateTo(destino)

            marcadoresVendedores.forEach { it.closeInfoWindow() }
            marcadoresVendedores.find { it.relatedObject == pub.id }?.showInfoWindow()
            binding.mapView.invalidate()
        }

        mostrarDetalleEnTarjeta(pub)
    }

    private fun mostrarDetalleEnTarjeta(pub: Publicacion) {
        val estado = if (HorarioUtils.estaAbierto(pub)) "Abierto" else "Cerrado"
        val verif = if (pub.verificado) " ✓" else ""
        val prom = pub.calcularPromedioEstrellas()
        val estrellas = if (pub.calificaciones.isNotEmpty()) {
            String.format(Locale.getDefault(), " • ★ %.1f", prom)
        } else {
            ""
        }

        binding.tvMapaVendedorNombre.text = "${pub.nombreTienda}$verif ($estado)$estrellas"
        binding.tvMapaVendedorDetalle.text = "${HorarioUtils.estaAbierto(pub)} • ${pub.horaApertura}-${pub.horaCierre}"

        ImageUtils.cargarImagen(
            imageView = binding.ivMapaPerfil,
            url = pub.fotoPerfilUrl,
            base64Fallback = pub.fotoPerfilBase64,
            placeholderRes = android.R.drawable.ic_menu_myplaces,
            habilitarZoom = true
        )

        if (pub.whatsapp.isNotBlank()) {
            binding.btnMapaWhatsapp.visibility = View.VISIBLE
            binding.btnMapaWhatsapp.setOnClickListener {
                WhatsAppHelper.abrirChat(requireContext(), pub.whatsapp, pub.nombreTienda)
            }
        } else {
            binding.btnMapaWhatsapp.visibility = View.GONE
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
        binding.tvZonaCampus.text = "Campus Universitario • GPS Activo"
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