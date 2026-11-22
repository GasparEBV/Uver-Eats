package com.example.uvereats.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.uvereats.R
import com.example.uvereats.databinding.FragmentMapaBinding
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

class MapaFragment : Fragment(R.layout.fragment_mapa) {

    private var _binding: FragmentMapaBinding? = null
    private val binding get() = _binding!!
    private var locationOverlay: MyLocationNewOverlay? = null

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
        agregarPinesVendedores()
        verificarPermisoGPS()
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

        // Coordenadas exactas de la Facultad de Ingeniería UV (Boca del Río)
        val puntoCampus = GeoPoint(19.1652, -96.1144)

        // Límite del campus para impedir que el usuario se aleje de la facultad
        val limitesCampus = BoundingBox(
            19.1678,  // Norte (Blvd. Adolfo Ruiz Cortines)
            -96.1118, // Este (Av. Costa Dorada)
            19.1628,  // Sur (Calle Mar Egeo)
            -96.1170  // Oeste (Av. Costa de Marfil / Calle Mar de Cortés)
        )

        binding.mapView.apply {
            setDestroyMode(false)
            setTileSource(esriStreetMap)
            setMultiTouchControls(true)
            minZoomLevel = 16.5
            maxZoomLevel = 19.0
            setScrollableAreaLimitDouble(limitesCampus)

            // Espera a que el ViewPager2 mida la pantalla antes de posicionar la cámara
            post {
                controller.setZoom(17.5)
                controller.setCenter(puntoCampus)
                invalidate()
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

    private fun agregarPinesVendedores() {
        val vendedores = listOf(
            Triple(
                GeoPoint(19.1657, -96.1143),
                "Ana López • Facultad de Ingeniería (Norte)",
                "Chilaquiles verdes $40 • Tortas de milanesa $35"
            ),
            Triple(
                GeoPoint(19.1645, -96.1148),
                "Carlos Ruiz • Explanada Central Ingeniería",
                "Brownies $25 • Pay de limón $30 • Cold Brew $35"
            )
        )

        for ((coordenada, titulo, detalle) in vendedores) {
            val marker = Marker(binding.mapView).apply {
                position = coordenada
                title = titulo
                snippet = detalle
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)

                setOnMarkerClickListener { _, _ ->
                    binding.tvMapaVendedorNombre.text = titulo
                    binding.tvMapaVendedorDetalle.text = detalle
                    true
                }
            }
            binding.mapView.overlays.add(marker)
        }
        binding.mapView.invalidate()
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