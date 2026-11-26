package com.example.uvereats.ui.pos

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import com.example.uvereats.databinding.ActivityPublicarProductoBinding
import com.example.uvereats.databinding.ItemProductoFormBinding
import com.example.uvereats.model.ProductoItem
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.ImageUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.util.Locale

class PublicarProductoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPublicarProductoBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private val categoriasDisponibles = listOf("Comida", "Bebida", "Electrónica", "Otros")

    private var publicacionIdEditar: String? = null
    private var estabaVerificado = false
    private var calificacionesPrevias: Map<String, Double> = emptyMap()

    private var perfilBase64 = ""
    private var ubicacionBase64 = ""
    private var horaApertura = "08:00"
    private var horaCierre = "16:00"
    private var latitudActual = 19.1652
    private var longitudActual = -96.1144

    private data class FilaProductoUI(
        val itemBinding: ItemProductoFormBinding,
        var imagenBase64: String = ""
    )

    private val filasProductos = mutableListOf<FilaProductoUI>()
    private var filaEsperandoFoto: FilaProductoUI? = null

    private val pickPerfil = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            binding.ivFotoPerfil.setImageURI(it)
            perfilBase64 = ImageUtils.uriToBase64(this, it, 280)
        }
    }

    private val pickUbicacion = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            binding.ivFotoUbicacion.setImageURI(it)
            ubicacionBase64 = ImageUtils.uriToBase64(this, it, 450)
        }
    }

    private val pickFotoProductoIndividual = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val fila = filaEsperandoFoto ?: return@registerForActivityResult
        uri?.let {
            fila.itemBinding.ivProdFormImagen.setImageURI(it)
            fila.imagenBase64 = ImageUtils.uriToBase64(this, it, 360)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPublicarProductoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true
        (binding.root as? ViewGroup)?.clipToPadding = false

        val topInicial = binding.root.paddingTop
        val bottomInicial = binding.root.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(
                top = topInicial + insets.top,
                bottom = bottomInicial + insets.bottom
            )
            windowInsets
        }

        binding.btnHoraApertura.setOnClickListener {
            mostrarReloj(horaApertura) { seleccionada ->
                horaApertura = seleccionada
                binding.btnHoraApertura.text = "Abre: $horaApertura"
            }
        }

        binding.btnHoraCierre.setOnClickListener {
            mostrarReloj(horaCierre) { seleccionada ->
                horaCierre = seleccionada
                binding.btnHoraCierre.text = "Cierra: $horaCierre"
            }
        }

        binding.btnAgregarProductoForm.setOnClickListener {
            if (filasProductos.size >= 8) {
                Toast.makeText(this, "Máximo 8 productos por publicación", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            agregarFilaProducto()
        }

        publicacionIdEditar = intent.getStringExtra("PUBLICACION_ID")
        if (publicacionIdEditar != null) {
            binding.btnPublicar.text = "Guardar cambios y enviar a revisión"
            cargarDatosParaEditar(publicacionIdEditar!!)
        } else {
            agregarFilaProducto()
        }

        binding.btnSeleccionarPerfil.setOnClickListener { pickPerfil.launch("image/*") }
        binding.btnSeleccionarUbicacion.setOnClickListener { pickUbicacion.launch("image/*") }
        binding.btnCapturarGps.setOnClickListener { capturarUbicacionGps() }
        binding.btnSeleccionarEnMapa.setOnClickListener { mostrarSelectorMapa() }
        binding.btnPublicar.setOnClickListener { guardarPublicacion() }
    }

    private fun mostrarReloj(horaActual: String, onSeleccionada: (String) -> Unit) {
        val partes = horaActual.split(":")
        val h = partes.getOrNull(0)?.toIntOrNull() ?: 8
        val m = partes.getOrNull(1)?.toIntOrNull() ?: 0

        TimePickerDialog(this, { _, hourOfDay, minute ->
            val formateada = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute)
            onSeleccionada(formateada)
        }, h, m, true).show()
    }

    private fun agregarFilaProducto(productoExistente: ProductoItem? = null) {
        val itemBinding = ItemProductoFormBinding.inflate(
            LayoutInflater.from(this),
            binding.contenedorProductosForm,
            false
        )
        val fila = FilaProductoUI(itemBinding, productoExistente?.imagenBase64 ?: "")

        val adapterCategorias = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            categoriasDisponibles
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        itemBinding.spinnerProdFormCategoria.adapter = adapterCategorias

        if (productoExistente != null) {
            itemBinding.etProdFormNombre.setText(productoExistente.nombre)
            itemBinding.etProdFormPrecio.setText(productoExistente.precio.toString())
            if (productoExistente.precioAnterior > 0.0) {
                itemBinding.etProdFormPrecioAnterior.setText(productoExistente.precioAnterior.toString())
            }
            val idxCategoria = categoriasDisponibles.indexOfFirst {
                it.equals(productoExistente.categoria, ignoreCase = true)
            }
            if (idxCategoria >= 0) {
                itemBinding.spinnerProdFormCategoria.setSelection(idxCategoria)
            }
            itemBinding.etProdFormDetalles.setText(productoExistente.detalles)
            ImageUtils.base64ToBitmap(productoExistente.imagenBase64)?.let {
                itemBinding.ivProdFormImagen.setImageBitmap(it)
            }
        }

        itemBinding.btnProdFormSeleccionarFoto.setOnClickListener {
            filaEsperandoFoto = fila
            pickFotoProductoIndividual.launch("image/*")
        }

        itemBinding.btnProdFormEliminar.setOnClickListener {
            if (filasProductos.size <= 1) {
                Toast.makeText(this, "Debes tener al menos un producto", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.contenedorProductosForm.removeView(itemBinding.root)
            filasProductos.remove(fila)
        }

        filasProductos.add(fila)
        binding.contenedorProductosForm.addView(itemBinding.root)
    }

    private fun cargarDatosParaEditar(id: String) {
        db.collection("publicaciones").document(id).get()
            .addOnSuccessListener { doc ->
                val pub = doc.toObject(Publicacion::class.java) ?: return@addOnSuccessListener

                estabaVerificado = pub.verificado
                calificacionesPrevias = pub.calificaciones

                binding.etNombreTienda.setText(pub.nombreTienda)
                binding.etDescripcion.setText(pub.descripcion)
                binding.etWhatsapp.setText(pub.whatsapp)

                horaApertura = pub.horaApertura
                horaCierre = pub.horaCierre
                binding.btnHoraApertura.text = "Abre: $horaApertura"
                binding.btnHoraCierre.text = "Cierra: $horaCierre"

                when (pub.modalidadEntrega) {
                    "PUNTO_ENCUENTRO" -> binding.rbPuntoEncuentro.isChecked = true
                    "AMBOS" -> binding.rbAmbos.isChecked = true
                    else -> binding.rbZonaFija.isChecked = true
                }

                latitudActual = pub.latitud
                longitudActual = pub.longitud
                binding.tvCoordenadas.text = String.format(
                    Locale.US,
                    "Ubicación guardada: %.5f, %.5f",
                    latitudActual,
                    longitudActual
                )

                perfilBase64 = pub.fotoPerfilBase64
                ImageUtils.base64ToBitmap(perfilBase64)?.let { binding.ivFotoPerfil.setImageBitmap(it) }

                ubicacionBase64 = pub.fotoUbicacionBase64
                ImageUtils.base64ToBitmap(ubicacionBase64)?.let { binding.ivFotoUbicacion.setImageBitmap(it) }

                binding.contenedorProductosForm.removeAllViews()
                filasProductos.clear()
                if (pub.productos.isEmpty()) {
                    agregarFilaProducto()
                } else {
                    for (prod in pub.productos) {
                        agregarFilaProducto(prod)
                    }
                }
            }
    }

    @SuppressLint("MissingPermission")
    private fun capturarUbicacionGps() {
        val tienePermiso = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!tienePermiso) {
            Toast.makeText(this, "Activa el permiso de GPS primero en el mapa", Toast.LENGTH_SHORT).show()
            return
        }

        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

        if (loc != null) {
            latitudActual = loc.latitude
            longitudActual = loc.longitude
            binding.tvCoordenadas.text = String.format(
                Locale.US,
                "GPS capturado: %.5f, %.5f",
                latitudActual,
                longitudActual
            )
        } else {
            Toast.makeText(this, "No se obtuvo señal GPS, puedes marcar el punto en el mapa", Toast.LENGTH_SHORT).show()
        }
    }

    private fun mostrarSelectorMapa() {
        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 20, 32, 8)
        }

        val tvInstruccion = TextView(this).apply {
            text = "Toca el mapa o mantén presionado y arrastra el pin hasta tu punto de venta:"
            textSize = 13f
            setPadding(0, 0, 0, 12)
        }

        var latTemp = latitudActual
        var lonTemp = longitudActual

        val tvCoordDialog = TextView(this).apply {
            text = String.format(Locale.US, "Coordenadas: %.5f, %.5f", latTemp, lonTemp)
            textSize = 12f
            setPadding(0, 10, 0, 0)
        }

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

        val limitesCampus = BoundingBox(19.1678, -96.1118, 19.1628, -96.1170)
        val puntoInicial = GeoPoint(latTemp, lonTemp)

        val mapView = MapView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.density * 320).toInt()
            )
            setTileSource(esriStreetMap)
            setMultiTouchControls(true)
            minZoomLevel = 16.5
            maxZoomLevel = 19.5
            setScrollableAreaLimitDouble(limitesCampus)
            controller.setZoom(18.0)
            controller.setCenter(puntoInicial)
        }

        val marker = Marker(mapView).apply {
            position = puntoInicial
            title = "Tu punto de venta"
            isDraggable = true
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                override fun onMarkerDrag(m: Marker) {
                    latTemp = m.position.latitude
                    lonTemp = m.position.longitude
                    tvCoordDialog.text = String.format(Locale.US, "Coordenadas: %.5f, %.5f", latTemp, lonTemp)
                }

                override fun onMarkerDragEnd(m: Marker) {
                    latTemp = m.position.latitude
                    lonTemp = m.position.longitude
                    tvCoordDialog.text = String.format(Locale.US, "Coordenadas: %.5f, %.5f", latTemp, lonTemp)
                }

                override fun onMarkerDragStart(m: Marker) {}
            })
        }

        val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                latTemp = p.latitude
                lonTemp = p.longitude
                marker.position = p
                tvCoordDialog.text = String.format(Locale.US, "Coordenadas: %.5f, %.5f", latTemp, lonTemp)
                mapView.invalidate()
                return true
            }

            override fun longPressHelper(p: GeoPoint): Boolean = false
        })

        mapView.overlays.add(tapOverlay)
        mapView.overlays.add(marker)
        mapView.onResume()

        contenedor.addView(tvInstruccion)
        contenedor.addView(mapView)
        contenedor.addView(tvCoordDialog)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Ubicar puesto en el campus")
            .setView(contenedor)
            .setPositiveButton("Confirmar ubicación") { _, _ ->
                latitudActual = latTemp
                longitudActual = lonTemp
                binding.tvCoordenadas.text = String.format(
                    Locale.US,
                    "Ubicación marcada: %.5f, %.5f",
                    latitudActual,
                    longitudActual
                )
            }
            .setNegativeButton("Cancelar", null)
            .create()

        dialog.setOnDismissListener {
            mapView.onPause()
            mapView.onDetach()
        }

        dialog.show()
    }

    private fun guardarPublicacion() {
        val nombreTienda = binding.etNombreTienda.text.toString().trim()
        val descripcion = binding.etDescripcion.text.toString().trim()
        val whatsapp = binding.etWhatsapp.text.toString().trim()

        val uidActual = auth.currentUser?.uid ?: return
        val prefsEnvio = getSharedPreferences("uvereats_limites", Context.MODE_PRIVATE)
        val ultimoEnvio = prefsEnvio.getLong("ultimo_envio_$uidActual", 0L)
        val tiempoTranscurrido = System.currentTimeMillis() - ultimoEnvio
        val esperaMinimaMs = 5 * 60 * 1000L // 5 minutos

        if (tiempoTranscurrido < esperaMinimaMs) {
            val minutosRestantes = ((esperaMinimaMs - tiempoTranscurrido) / 60000L) + 1
            Toast.makeText(
                this,
                "Espera $minutosRestantes min antes de volver a enviar una publicación a revisión.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (nombreTienda.isEmpty() || whatsapp.length < 10) {
            Toast.makeText(this, "Ingresa el nombre de tu tienda y un WhatsApp de 10 dígitos", Toast.LENGTH_SHORT).show()
            return
        }

        val listaProductos = mutableListOf<ProductoItem>()
        for (fila in filasProductos) {
            val nomProd = fila.itemBinding.etProdFormNombre.text.toString().trim()
            val precioProd = fila.itemBinding.etProdFormPrecio.text.toString().toDoubleOrNull() ?: 0.0
            val precioAntProd = fila.itemBinding.etProdFormPrecioAnterior.text.toString().toDoubleOrNull() ?: 0.0
            val categoriaProd = fila.itemBinding.spinnerProdFormCategoria.selectedItem?.toString() ?: "Comida"
            val detProd = fila.itemBinding.etProdFormDetalles.text.toString().trim()

            if (nomProd.isEmpty() || precioProd <= 0.0) {
                Toast.makeText(this, "Completa nombre y precio válido en todos tus productos", Toast.LENGTH_SHORT).show()
                return
            }

            if (precioAntProd > 0.0 && precioAntProd <= precioProd) {
                Toast.makeText(
                    this,
                    "El precio anterior de \"$nomProd\" debe ser mayor al precio actual (o déjalo vacío)",
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            listaProductos.add(
                ProductoItem(
                    nombre = nomProd,
                    precio = precioProd,
                    precioAnterior = precioAntProd,
                    categoria = categoriaProd,
                    detalles = detProd,
                    imagenBase64 = fila.imagenBase64
                )
            )
        }

        val modalidad = when {
            binding.rbPuntoEncuentro.isChecked -> "PUNTO_ENCUENTRO"
            binding.rbAmbos.isChecked -> "AMBOS"
            else -> "ZONA_FIJA"
        }

        binding.btnPublicar.isEnabled = false

        val docRef = if (publicacionIdEditar != null) {
            db.collection("publicaciones").document(publicacionIdEditar!!)
        } else {
            db.collection("publicaciones").document()
        }

        val publicacion = Publicacion(
            id = docRef.id,
            vendedorUid = auth.currentUser?.uid ?: "",
            nombreTienda = nombreTienda,
            descripcion = descripcion,
            horaApertura = horaApertura,
            horaCierre = horaCierre,
            modalidadEntrega = modalidad,
            whatsapp = whatsapp,
            fotoPerfilBase64 = perfilBase64,
            fotoUbicacionBase64 = ubicacionBase64,
            productos = listaProductos,
            latitud = latitudActual,
            longitud = longitudActual,
            activa = false,
            estado = "PENDIENTE",
            verificado = estabaVerificado,
            calificaciones = calificacionesPrevias
        )

        docRef.set(publicacion)
            .addOnSuccessListener {
                Toast.makeText(this, "Publicación enviada a revisión del moderador", Toast.LENGTH_LONG).show()
                finish()
                prefsEnvio.edit().putLong("ultimo_envio_$uidActual", System.currentTimeMillis()).apply()
            }
            .addOnFailureListener { e ->
                binding.btnPublicar.isEnabled = true
                Toast.makeText(this, "Error al guardar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}