package com.example.uvereats.ui.pos

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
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
import androidx.lifecycle.lifecycleScope
import com.example.uvereats.R
import com.example.uvereats.databinding.ActivityPublicarProductoBinding
import com.example.uvereats.databinding.ItemProductoFormBinding
import com.example.uvereats.model.ProductoItem
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.CampusZonas
import com.example.uvereats.utils.CloudinaryHelper
import com.example.uvereats.utils.ImageUtils
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class PublicarProductoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPublicarProductoBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private val categoriasDisponibles = listOf("Comida", "Bebida", "Electrónica", "Servicios", "Otros")

    private var fechaCreacionPrevia = 0L
    private var publicacionIdEditar: String? = null
    private var estabaVerificado = false
    private var estabaAprobada = false
    private var calificacionesPrevias: Map<String, Double> = emptyMap()

    private var perfilUrlActual = ""
    private var perfilBytesNuevos: ByteArray? = null

    private var ubicacionUrlActual = ""
    private var ubicacionBytesNuevos: ByteArray? = null

    private var horaApertura = "08:00"
    private var horaCierre = "16:00"
    private var latitudActual = 19.1656
    private var longitudActual = -96.1145

    private var zonaCampusSeleccionada: String = ""
    private var ignorarSeleccionSpinner = false
    private val checkboxesFacultades = mutableMapOf<String, CheckBox>()

    private data class FilaDiaUI(
        val clave: String,
        val nombre: String,
        val checkBox: CheckBox,
        val tvAbre: TextView,
        val tvCierra: TextView,
        var abre: String = "08:00",
        var cierra: String = "16:00"
    )

    private val filasDias = mutableListOf<FilaDiaUI>()

    private data class FilaProductoUI(
        val itemBinding: ItemProductoFormBinding,
        var imagenUrlActual: String = "",
        var imagenBytesNuevos: ByteArray? = null
    )

    private val filasProductos = mutableListOf<FilaProductoUI>()
    private var filaEsperandoFoto: FilaProductoUI? = null

    private val pickPerfil = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            binding.ivFotoPerfil.setImageURI(it)
            perfilBytesNuevos = ImageUtils.uriToJpegBytes(this, it, maxAncho = 450, calidad = 80)
        }
    }

    private val pickUbicacion = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            binding.ivFotoUbicacion.setImageURI(it)
            ubicacionBytesNuevos = ImageUtils.uriToJpegBytes(this, it, maxAncho = 900, calidad = 82)
        }
    }

    private val pickFotoProductoIndividual = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val fila = filaEsperandoFoto ?: return@registerForActivityResult
        uri?.let {
            fila.itemBinding.ivProdFormImagen.setImageURI(it)
            fila.imagenBytesNuevos = ImageUtils.uriToJpegBytes(this, it, maxAncho = 700, calidad = 80)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPublicarProductoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false

        val header = (binding.root as? ViewGroup)?.getChildAt(0) ?: binding.root
        val headerTopInicial = header.paddingTop
        val rootBottomInicial = binding.root.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            header.updatePadding(top = headerTopInicial + insets.top)
            view.updatePadding(bottom = rootBottomInicial + insets.bottom)
            windowInsets
        }

        binding.btnRegresarPublicar.setOnClickListener { finish() }
        binding.btnCancelarPublicar.setOnClickListener { finish() }

        inicializarFilasDias()
        inicializarCheckboxesFacultades()
        configurarSelectorZonaCampus()

        binding.rgModalidad.setOnCheckedChangeListener { _, _ ->
            actualizarVisibilidadPorModalidad()
        }
        actualizarVisibilidadPorModalidad()

        binding.btnHoraApertura.setOnClickListener {
            mostrarReloj(horaApertura) { seleccionada ->
                horaApertura = seleccionada
                binding.btnHoraApertura.text = "Abre: $horaApertura"
                for (dia in filasDias) {
                    dia.abre = horaApertura
                    actualizarVisualFilaDia(dia)
                }
            }
        }

        binding.btnHoraCierre.setOnClickListener {
            mostrarReloj(horaCierre) { seleccionada ->
                horaCierre = seleccionada
                binding.btnHoraCierre.text = "Cierra: $horaCierre"
                for (dia in filasDias) {
                    dia.cierra = horaCierre
                    actualizarVisualFilaDia(dia)
                }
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
        binding.btnEscribirCoordenadas.setOnClickListener { mostrarDialogoCoordenadasManuales() }
        binding.btnPublicar.setOnClickListener { guardarPublicacion() }
    }

    private fun inicializarCheckboxesFacultades() {
        binding.contenedorCheckFacultades.removeAllViews()
        checkboxesFacultades.clear()

        for (zona in CampusZonas.ZONAS) {
            val cb = CheckBox(this).apply {
                text = zona.nombre
                textSize = 13f
                setTextColor(ContextCompat.getColor(this@PublicarProductoActivity, R.color.texto_principal))
            }
            checkboxesFacultades[zona.id] = cb
            binding.contenedorCheckFacultades.addView(cb)
        }
    }

    private fun actualizarVisibilidadPorModalidad() {
        val esSoloPuntoEncuentro = binding.rbPuntoEncuentro.isChecked
        val esAmbos = binding.rbAmbos.isChecked

        binding.seccionUbicacionFija.visibility = if (esSoloPuntoEncuentro) View.GONE else View.VISIBLE
        binding.seccionFacultadesEntrega.visibility = if (esSoloPuntoEncuentro || esAmbos) View.VISIBLE else View.GONE

        if (!esSoloPuntoEncuentro && latitudActual == 0.0 && longitudActual == 0.0) {
            latitudActual = 19.1656
            longitudActual = -96.1145
            binding.tvCoordenadas.text = String.format(
                Locale.US,
                "GPS: Facultad de Ingeniería (%.4f, %.4f)",
                latitudActual,
                longitudActual
            )
        }
    }

    private fun configurarSelectorZonaCampus() {
        val opcionesZona = listOf("Pin exacto / GPS personal") +
                CampusZonas.ZONAS.map { it.nombre }

        binding.spinnerZonaCampus.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            opcionesZona
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

        binding.spinnerZonaCampus.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                if (ignorarSeleccionSpinner) {
                    ignorarSeleccionSpinner = false
                    return
                }
                if (position == 0) {
                    zonaCampusSeleccionada = ""
                } else {
                    val zona = CampusZonas.ZONAS[position - 1]
                    zonaCampusSeleccionada = zona.id
                    latitudActual = zona.centro.latitude
                    longitudActual = zona.centro.longitude
                    binding.tvCoordenadas.text = String.format(
                        Locale.US,
                        "%s (%.4f, %.4f)",
                        zona.nombreCorto,
                        latitudActual,
                        longitudActual
                    )
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun estaDentroDePerimetro(lat: Double, lon: Double): Boolean {
        return lat in 19.1350..19.2150 && lon in -96.1650..-96.0950
    }

    private fun mostrarDialogoCoordenadasManuales() {
        val latBase = if (latitudActual != 0.0) latitudActual else 19.1656
        val lonBase = if (longitudActual != 0.0) longitudActual else -96.1145

        val input = EditText(this).apply {
            hint = "Ej. 19.1656, -96.1145"
            setText(String.format(Locale.US, "%.6f, %.6f", latBase, lonBase))
            setPadding(48, 32, 48, 24)
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.titulo_coordenadas_manuales))
            .setMessage(getString(R.string.subtitulo_coordenadas_manuales))
            .setView(input)
            .setPositiveButton(getString(R.string.btn_aplicar)) { _, _ ->
                val texto = input.text.toString()
                    .replace("(", "")
                    .replace(")", "")
                    .trim()
                val partes = texto.split(",")
                if (partes.size != 2) {
                    Toast.makeText(this, getString(R.string.error_coordenadas_formato), Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val lat = partes[0].trim().toDoubleOrNull()
                val lon = partes[1].trim().toDoubleOrNull()
                if (lat == null || lon == null || !estaDentroDePerimetro(lat, lon)) {
                    Toast.makeText(this, "Las coordenadas deben estar dentro de Veracruz–Boca del Río", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                zonaCampusSeleccionada = ""
                ignorarSeleccionSpinner = true
                binding.spinnerZonaCampus.setSelection(0)
                latitudActual = lat
                longitudActual = lon
                binding.tvCoordenadas.text = String.format(Locale.US, "GPS manual: %.6f, %.6f", lat, lon)
            }
            .setNegativeButton(getString(R.string.btn_cancelar), null)
            .show()
    }

    private fun inicializarFilasDias() {
        val diasDefinidos = listOf(
            "LUN" to "Lunes",
            "MAR" to "Martes",
            "MIE" to "Miércoles",
            "JUE" to "Jueves",
            "VIE" to "Viernes",
            "SAB" to "Sábado"
        )

        binding.contenedorDiasHorario.removeAllViews()
        filasDias.clear()

        for ((clave, nombre) in diasDefinidos) {
            val filaLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(4, 6, 4, 6)
            }

            val cb = CheckBox(this).apply {
                text = nombre
                isChecked = clave != "SAB"
                textSize = 13f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvAbre = TextView(this).apply {
                textSize = 12f
                setPadding(18, 10, 18, 10)
                setBackgroundColor(ContextCompat.getColor(this@PublicarProductoActivity, R.color.bg_chip_hora))
                setTextColor(ContextCompat.getColor(this@PublicarProductoActivity, R.color.texto_marca))
            }

            val tvSeparador = TextView(this).apply {
                text = " a "
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@PublicarProductoActivity, R.color.texto_hint))
            }

            val tvCierra = TextView(this).apply {
                textSize = 12f
                setPadding(18, 10, 18, 10)
                setBackgroundColor(ContextCompat.getColor(this@PublicarProductoActivity, R.color.bg_chip_hora))
                setTextColor(ContextCompat.getColor(this@PublicarProductoActivity, R.color.texto_marca))
            }

            val filaDia = FilaDiaUI(
                clave = clave,
                nombre = nombre,
                checkBox = cb,
                tvAbre = tvAbre,
                tvCierra = tvCierra,
                abre = horaApertura,
                cierra = horaCierre
            )

            cb.setOnCheckedChangeListener { _, _ ->
                actualizarVisualFilaDia(filaDia)
            }

            tvAbre.setOnClickListener {
                if (!cb.isChecked) cb.isChecked = true
                mostrarReloj(filaDia.abre) { elegida ->
                    filaDia.abre = elegida
                    actualizarVisualFilaDia(filaDia)
                }
            }

            tvCierra.setOnClickListener {
                if (!cb.isChecked) cb.isChecked = true
                mostrarReloj(filaDia.cierra) { elegida ->
                    filaDia.cierra = elegida
                    actualizarVisualFilaDia(filaDia)
                }
            }

            actualizarVisualFilaDia(filaDia)

            filaLayout.addView(cb)
            filaLayout.addView(tvAbre)
            filaLayout.addView(tvSeparador)
            filaLayout.addView(tvCierra)

            filasDias.add(filaDia)
            binding.contenedorDiasHorario.addView(filaLayout)
        }
    }

    private fun actualizarVisualFilaDia(dia: FilaDiaUI) {
        val activo = dia.checkBox.isChecked
        dia.tvAbre.text = dia.abre
        dia.tvCierra.text = dia.cierra
        dia.tvAbre.alpha = if (activo) 1.0f else 0.4f
        dia.tvCierra.alpha = if (activo) 1.0f else 0.4f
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
        val fila = FilaProductoUI(
            itemBinding = itemBinding,
            imagenUrlActual = productoExistente?.imagenUrl ?: ""
        )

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
            ImageUtils.cargarImagen(
                itemBinding.ivProdFormImagen,
                productoExistente.imagenUrl,
                productoExistente.imagenBase64,
                habilitarZoom = false
            )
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
                estabaAprobada = pub.estado == "APROBADA" || pub.editada
                calificacionesPrevias = pub.calificaciones
                fechaCreacionPrevia = pub.fechaCreacion

                binding.etNombreTienda.setText(pub.nombreTienda)
                binding.etDescripcion.setText(pub.descripcion)
                binding.etWhatsapp.setText(pub.whatsapp)

                horaApertura = pub.horaApertura
                horaCierre = pub.horaCierre
                binding.btnHoraApertura.text = "Abre: $horaApertura"
                binding.btnHoraCierre.text = "Cierra: $horaCierre"

                if (pub.horariosPorDia.isNotEmpty()) {
                    for (dia in filasDias) {
                        val rango = pub.horariosPorDia[dia.clave]
                        if (rango != null && rango.contains("-")) {
                            val partes = rango.split("-")
                            dia.checkBox.isChecked = true
                            dia.abre = partes[0].trim()
                            dia.cierra = partes[1].trim()
                        } else {
                            dia.checkBox.isChecked = false
                            dia.abre = horaApertura
                            dia.cierra = horaCierre
                        }
                        actualizarVisualFilaDia(dia)
                    }
                } else {
                    for (dia in filasDias) {
                        dia.checkBox.isChecked = true
                        dia.abre = horaApertura
                        dia.cierra = horaCierre
                        actualizarVisualFilaDia(dia)
                    }
                }

                when (pub.modalidadEntrega) {
                    "PUNTO_ENCUENTRO" -> binding.rbPuntoEncuentro.isChecked = true
                    "AMBOS" -> binding.rbAmbos.isChecked = true
                    else -> binding.rbZonaFija.isChecked = true
                }
                actualizarVisibilidadPorModalidad()

                for ((zonaId, cb) in checkboxesFacultades) {
                    cb.isChecked = pub.zonasEntrega.any { it.equals(zonaId, ignoreCase = true) }
                }

                zonaCampusSeleccionada = pub.zonaCampus
                latitudActual = pub.latitud
                longitudActual = pub.longitud

                val idxZona = CampusZonas.ZONAS.indexOfFirst {
                    it.id.equals(pub.zonaCampus, ignoreCase = true)
                }
                if (idxZona >= 0) {
                    ignorarSeleccionSpinner = true
                    binding.spinnerZonaCampus.setSelection(idxZona + 1)
                    binding.tvCoordenadas.text = String.format(
                        Locale.US,
                        "%s (%.4f, %.4f)",
                        CampusZonas.ZONAS[idxZona].nombreCorto,
                        latitudActual,
                        longitudActual
                    )
                } else if (latitudActual != 0.0 && longitudActual != 0.0) {
                    ignorarSeleccionSpinner = true
                    binding.spinnerZonaCampus.setSelection(0)
                    binding.tvCoordenadas.text = String.format(
                        Locale.US,
                        "Ubicación guardada: %.5f, %.5f",
                        latitudActual,
                        longitudActual
                    )
                }

                perfilUrlActual = pub.fotoPerfilUrl
                ImageUtils.cargarImagen(
                    binding.ivFotoPerfil,
                    pub.fotoPerfilUrl,
                    pub.fotoPerfilBase64,
                    placeholderRes = android.R.drawable.ic_menu_myplaces,
                    habilitarZoom = false
                )

                ubicacionUrlActual = pub.fotoUbicacionUrl
                ImageUtils.cargarImagen(
                    binding.ivFotoUbicacion,
                    pub.fotoUbicacionUrl,
                    pub.fotoUbicacionBase64,
                    placeholderRes = android.R.drawable.ic_menu_mapmode,
                    habilitarZoom = false
                )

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
            if (!estaDentroDePerimetro(loc.latitude, loc.longitude)) {
                Toast.makeText(this, "Tu ubicación GPS está fuera de Veracruz–Boca del Río", Toast.LENGTH_SHORT).show()
                return
            }
            zonaCampusSeleccionada = ""
            ignorarSeleccionSpinner = true
            binding.spinnerZonaCampus.setSelection(0)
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
            text = "Toca el mapa o arrastra el pin hasta tu puesto (puedes acercar mucho el zoom):"
            textSize = 13f
            setPadding(0, 0, 0, 12)
        }

        var latTemp = if (latitudActual != 0.0) latitudActual else 19.1656
        var lonTemp = if (longitudActual != 0.0) longitudActual else -96.1145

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

        val limitesVeracruzBoca = BoundingBox(19.2150, -96.0950, 19.1350, -96.1650)
        val puntoInicial = GeoPoint(latTemp, lonTemp)

        val mapView = MapView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.density * 340).toInt()
            )
            setTileSource(esriStreetMap)
            setMultiTouchControls(true)
            minZoomLevel = 13.0
            maxZoomLevel = 20.5
            setScrollableAreaLimitDouble(limitesVeracruzBoca)
            controller.setZoom(18.5)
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
                zonaCampusSeleccionada = ""
                ignorarSeleccionSpinner = true
                binding.spinnerZonaCampus.setSelection(0)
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

    private suspend fun <T> Task<T>.awaitResult(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener { exception ->
                if (cont.isActive) cont.resumeWithException(exception)
            }
        }

    private fun guardarPublicacion() {
        val nombreTienda = binding.etNombreTienda.text.toString().trim()
        val descripcion = binding.etDescripcion.text.toString().trim()
        val whatsapp = binding.etWhatsapp.text.toString().replace("\\D".toRegex(), "").trim()

        if (nombreTienda.length < 3 || nombreTienda.length > 80) {
            Toast.makeText(this, "El nombre de la tienda debe tener entre 3 y 80 caracteres", Toast.LENGTH_SHORT).show()
            return
        }
        if (descripcion.length > 600) {
            Toast.makeText(this, "La descripción no puede superar los 600 caracteres", Toast.LENGTH_SHORT).show()
            return
        }
        if (whatsapp.isNotEmpty() && whatsapp.length != 10) {
            Toast.makeText(this, "Si agregas WhatsApp, debe tener exactamente 10 dígitos", Toast.LENGTH_SHORT).show()
            return
        }

        val modalidad = when {
            binding.rbPuntoEncuentro.isChecked -> "PUNTO_ENCUENTRO"
            binding.rbAmbos.isChecked -> "AMBOS"
            else -> "ZONA_FIJA"
        }

        val zonasEntregaSeleccionadas = if (modalidad == "PUNTO_ENCUENTRO" || modalidad == "AMBOS") {
            checkboxesFacultades.filterValues { it.isChecked }.keys.toList()
        } else {
            emptyList()
        }

        if ((modalidad == "PUNTO_ENCUENTRO" || modalidad == "AMBOS") && zonasEntregaSeleccionadas.isEmpty()) {
            Toast.makeText(this, getString(R.string.error_sin_facultad_entrega), Toast.LENGTH_LONG).show()
            return
        }

        if (modalidad != "PUNTO_ENCUENTRO" && !estaDentroDePerimetro(latitudActual, longitudActual)) {
            Toast.makeText(this, "La ubicación fija debe estar dentro de Veracruz–Boca del Río", Toast.LENGTH_LONG).show()
            return
        }

        val mapaHorarios = LinkedHashMap<String, String>()
        for (dia in filasDias) {
            if (dia.checkBox.isChecked) {
                mapaHorarios[dia.clave] = "${dia.abre}-${dia.cierra}"
            }
        }
        if (mapaHorarios.isEmpty()) {
            Toast.makeText(this, "Selecciona al menos un día de la semana disponible", Toast.LENGTH_SHORT).show()
            return
        }

        val uidActual = auth.currentUser?.uid ?: return

        for (fila in filasProductos) {
            val nomProd = fila.itemBinding.etProdFormNombre.text.toString().trim()
            val precioProd = fila.itemBinding.etProdFormPrecio.text.toString().toDoubleOrNull() ?: 0.0
            val precioAntProd = fila.itemBinding.etProdFormPrecioAnterior.text.toString().toDoubleOrNull() ?: 0.0

            if (nomProd.length < 2 || precioProd <= 0.0) {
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
        }

        val textoOriginalBoton = binding.btnPublicar.text
        binding.btnPublicar.isEnabled = false
        binding.btnPublicar.text = "Verificando cupo..."

        lifecycleScope.launch {
            try {
                // Validar ranuras disponibles (${uid}_1 y ${uid}_2) y regla de máximo 1 PENDIENTE a la vez
                val snapPropias = db.collection("publicaciones")
                    .whereEqualTo("vendedorUid", uidActual)
                    .get()
                    .awaitResult()

                val propias = snapPropias.documents
                val hayOtraEnRevision = propias.any { doc ->
                    doc.id != publicacionIdEditar && doc.getString("estado") == "PENDIENTE"
                }

                if (hayOtraEnRevision) {
                    Toast.makeText(
                        this@PublicarProductoActivity,
                        "Ya tienes 1 publicación en revisión. Espera a que moderación la revise antes de enviar otra.",
                        Toast.LENGTH_LONG
                    ).show()
                    binding.btnPublicar.isEnabled = true
                    binding.btnPublicar.text = textoOriginalBoton
                    return@launch
                }

                val slotId = if (publicacionIdEditar != null) {
                    publicacionIdEditar!!
                } else {
                    if (propias.size >= 2) {
                        Toast.makeText(
                            this@PublicarProductoActivity,
                            "Ya alcanzaste el límite máximo de 2 publicaciones por usuario. Elimina o edita una existente.",
                            Toast.LENGTH_LONG
                        ).show()
                        binding.btnPublicar.isEnabled = true
                        binding.btnPublicar.text = textoOriginalBoton
                        return@launch
                    }
                    val idsOcupados = propias.map { it.id }.toSet()
                    val slot1 = "${uidActual}_1"
                    val slot2 = "${uidActual}_2"
                    when {
                        !idsOcupados.contains(slot1) -> slot1
                        !idsOcupados.contains(slot2) -> slot2
                        else -> throw IllegalStateException("No hay ranuras disponibles (máximo 2 publicaciones).")
                    }
                }

                binding.btnPublicar.text = "Subiendo imágenes..."

                val urlPerfilFinal = if (perfilBytesNuevos != null) {
                    CloudinaryHelper.subirImagenJpeg(perfilBytesNuevos!!)
                        ?: throw IllegalStateException("No se pudo subir la foto de perfil")
                } else {
                    perfilUrlActual
                }

                val urlUbicacionFinal = if (ubicacionBytesNuevos != null) {
                    CloudinaryHelper.subirImagenJpeg(ubicacionBytesNuevos!!)
                        ?: throw IllegalStateException("No se pudo subir la foto del punto de venta")
                } else {
                    ubicacionUrlActual
                }

                val listaProductos = mutableListOf<ProductoItem>()
                for (fila in filasProductos) {
                    val nomProd = fila.itemBinding.etProdFormNombre.text.toString().trim()
                    val precioProd = fila.itemBinding.etProdFormPrecio.text.toString().toDoubleOrNull() ?: 0.0
                    val precioAntProd = fila.itemBinding.etProdFormPrecioAnterior.text.toString().toDoubleOrNull() ?: 0.0
                    val categoriaProd = fila.itemBinding.spinnerProdFormCategoria.selectedItem?.toString() ?: "Comida"
                    val detProd = fila.itemBinding.etProdFormDetalles.text.toString().trim()

                    val urlProdFinal = if (fila.imagenBytesNuevos != null) {
                        CloudinaryHelper.subirImagenJpeg(fila.imagenBytesNuevos!!)
                            ?: throw IllegalStateException("No se pudo subir la foto de \"$nomProd\"")
                    } else {
                        fila.imagenUrlActual
                    }

                    listaProductos.add(
                        ProductoItem(
                            nombre = nomProd,
                            precio = precioProd,
                            precioAnterior = precioAntProd,
                            categoria = categoriaProd,
                            detalles = detProd,
                            imagenUrl = urlProdFinal,
                            imagenBase64 = ""
                        )
                    )
                }

                val docRef = db.collection("publicaciones").document(slotId)

                val fechaFinal = if (publicacionIdEditar != null && fechaCreacionPrevia > 0L) {
                    fechaCreacionPrevia
                } else {
                    System.currentTimeMillis()
                }

                val primeraFilaActiva = filasDias.first { it.checkBox.isChecked }
                val latFinal = if (modalidad == "PUNTO_ENCUENTRO") 0.0 else latitudActual
                val lonFinal = if (modalidad == "PUNTO_ENCUENTRO") 0.0 else longitudActual
                val zonaFijaFinal = if (modalidad == "PUNTO_ENCUENTRO") "" else zonaCampusSeleccionada

                val publicacion = Publicacion(
                    id = docRef.id,
                    vendedorUid = uidActual,
                    nombreTienda = nombreTienda,
                    descripcion = descripcion,
                    horaApertura = primeraFilaActiva.abre,
                    horaCierre = primeraFilaActiva.cierra,
                    horariosPorDia = mapaHorarios,
                    modalidadEntrega = modalidad,
                    whatsapp = whatsapp,
                    fotoPerfilUrl = urlPerfilFinal,
                    fotoPerfilBase64 = "",
                    fotoUbicacionUrl = urlUbicacionFinal,
                    fotoUbicacionBase64 = "",
                    productos = listaProductos,
                    latitud = latFinal,
                    longitud = lonFinal,
                    zonaCampus = zonaFijaFinal,
                    zonasEntrega = zonasEntregaSeleccionadas,
                    activa = false,
                    estado = "PENDIENTE",
                    motivoRechazo = "",
                    verificado = estabaVerificado,
                    editada = (publicacionIdEditar != null && estabaAprobada),
                    fechaCreacion = fechaFinal,
                    calificaciones = calificacionesPrevias
                )

                docRef.set(publicacion).awaitResult()

                Toast.makeText(
                    this@PublicarProductoActivity,
                    "Publicación enviada a revisión del moderador",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            } catch (e: Exception) {
                binding.btnPublicar.isEnabled = true
                binding.btnPublicar.text = textoOriginalBoton
                Toast.makeText(
                    this@PublicarProductoActivity,
                    e.message ?: "Error al guardar publicación",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}