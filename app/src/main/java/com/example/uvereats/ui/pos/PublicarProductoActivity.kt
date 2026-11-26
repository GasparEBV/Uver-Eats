package com.example.uvereats.ui.pos

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.uvereats.databinding.ActivityPublicarProductoBinding
import com.example.uvereats.databinding.ItemProductoFormBinding
import com.example.uvereats.model.ProductoItem
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.ImageUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding

class PublicarProductoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPublicarProductoBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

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
            // Inicia con 1 producto listo para llenar
            agregarFilaProducto()
        }

        binding.btnSeleccionarPerfil.setOnClickListener { pickPerfil.launch("image/*") }
        binding.btnSeleccionarUbicacion.setOnClickListener { pickUbicacion.launch("image/*") }
        binding.btnCapturarGps.setOnClickListener { capturarUbicacionGps() }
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

        if (productoExistente != null) {
            itemBinding.etProdFormNombre.setText(productoExistente.nombre)
            itemBinding.etProdFormPrecio.setText(productoExistente.precio.toString())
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
                binding.tvCoordenadas.text = "GPS guardado: $latitudActual, $longitudActual"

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
            binding.tvCoordenadas.text = "GPS capturado: $latitudActual, $longitudActual"
        } else {
            Toast.makeText(this, "No se obtuvo señal GPS, se usará la ubicación guardada", Toast.LENGTH_SHORT).show()
        }
    }

    private fun guardarPublicacion() {
        val nombreTienda = binding.etNombreTienda.text.toString().trim()
        val descripcion = binding.etDescripcion.text.toString().trim()
        val whatsapp = binding.etWhatsapp.text.toString().trim()

        if (nombreTienda.isEmpty() || whatsapp.length < 10) {
            Toast.makeText(this, "Ingresa el nombre de tu tienda y un WhatsApp de 10 dígitos", Toast.LENGTH_SHORT).show()
            return
        }

        val listaProductos = mutableListOf<ProductoItem>()
        for (fila in filasProductos) {
            val nomProd = fila.itemBinding.etProdFormNombre.text.toString().trim()
            val precioProd = fila.itemBinding.etProdFormPrecio.text.toString().toDoubleOrNull() ?: 0.0
            val detProd = fila.itemBinding.etProdFormDetalles.text.toString().trim()

            if (nomProd.isEmpty() || precioProd <= 0.0) {
                Toast.makeText(this, "Completa nombre y precio válido en todos tus productos", Toast.LENGTH_SHORT).show()
                return
            }
            listaProductos.add(
                ProductoItem(
                    nombre = nomProd,
                    precio = precioProd,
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
            }
            .addOnFailureListener { e ->
                binding.btnPublicar.isEnabled = true
                Toast.makeText(this, "Error al guardar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}