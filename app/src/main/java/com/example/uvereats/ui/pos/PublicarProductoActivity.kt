package com.example.uvereats.ui.pos

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.uvereats.databinding.ActivityPublicarProductoBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.ImageUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class PublicarProductoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPublicarProductoBinding
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private var publicacionIdEditar: String? = null
    private var perfilBase64 = ""
    private var ubicacionBase64 = ""
    private val productosBase64 = mutableListOf<String>()
    private var latitudActual = 19.1652
    private var longitudActual = -96.1144

    private val pickPerfil = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            binding.ivFotoPerfil.setImageURI(it)
            perfilBase64 = ImageUtils.uriToBase64(this, it, 300)
        }
    }

    private val pickUbicacion = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            binding.ivFotoUbicacion.setImageURI(it)
            ubicacionBase64 = ImageUtils.uriToBase64(this, it, 500)
        }
    }

    private val pickProductos = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            productosBase64.clear()
            binding.contenedorMiniaturas.removeAllViews()

            for (uri in uris.take(4)) {
                val base64 = ImageUtils.uriToBase64(this, uri, 450)
                if (base64.isNotEmpty()) {
                    productosBase64.add(base64)
                    val mini = ImageView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(220, 220).apply {
                            marginEnd = 12
                        }
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageURI(uri)
                    }
                    binding.contenedorMiniaturas.addView(mini)
                }
            }
            binding.tvContadorFotos.text = "Fotos del producto: ${productosBase64.size} seleccionadas"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPublicarProductoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        publicacionIdEditar = intent.getStringExtra("PUBLICACION_ID")
        if (publicacionIdEditar != null) {
            binding.btnPublicar.text = "Guardar cambios y enviar a revisión"
            cargarDatosParaEditar(publicacionIdEditar!!)
        }

        binding.btnSeleccionarPerfil.setOnClickListener { pickPerfil.launch("image/*") }
        binding.btnSeleccionarUbicacion.setOnClickListener { pickUbicacion.launch("image/*") }
        binding.btnSeleccionarProductos.setOnClickListener { pickProductos.launch("image/*") }
        binding.btnCapturarGps.setOnClickListener { capturarUbicacionGps() }
        binding.btnPublicar.setOnClickListener { guardarPublicacion() }
    }

    private fun cargarDatosParaEditar(id: String) {
        db.collection("publicaciones").document(id).get()
            .addOnSuccessListener { doc ->
                val pub = doc.toObject(Publicacion::class.java) ?: return@addOnSuccessListener

                binding.etNombreProducto.setText(pub.nombreProducto)
                binding.etPrecio.setText(pub.precio.toString())
                binding.etDescripcion.setText(pub.descripcion)
                binding.etWhatsapp.setText(pub.whatsapp)

                latitudActual = pub.latitud
                longitudActual = pub.longitud
                binding.tvCoordenadas.text = "GPS guardado: $latitudActual, $longitudActual"

                // Conservar imágenes anteriores por si el usuario solo edita texto o precio
                perfilBase64 = pub.fotoPerfilBase64
                ImageUtils.base64ToBitmap(perfilBase64)?.let {
                    binding.ivFotoPerfil.setImageBitmap(it)
                }

                ubicacionBase64 = pub.fotoUbicacionBase64
                ImageUtils.base64ToBitmap(ubicacionBase64)?.let {
                    binding.ivFotoUbicacion.setImageBitmap(it)
                }

                productosBase64.clear()
                binding.contenedorMiniaturas.removeAllViews()
                for (fotoB64 in pub.fotosProductosBase64) {
                    val bmp = ImageUtils.base64ToBitmap(fotoB64) ?: continue
                    productosBase64.add(fotoB64)
                    val mini = ImageView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(220, 220).apply {
                            marginEnd = 12
                        }
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageBitmap(bmp)
                    }
                    binding.contenedorMiniaturas.addView(mini)
                }
                binding.tvContadorFotos.text = "Fotos del producto: ${productosBase64.size} guardadas"
            }
            .addOnFailureListener {
                Toast.makeText(this, "No se pudieron cargar los datos para editar", Toast.LENGTH_SHORT).show()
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
            Toast.makeText(this, "No se pudo obtener señal GPS, se usará la ubicación guardada", Toast.LENGTH_SHORT).show()
        }
    }

    private fun guardarPublicacion() {
        val nombre = binding.etNombreProducto.text.toString().trim()
        val precio = binding.etPrecio.text.toString().toDoubleOrNull() ?: 0.0
        val descripcion = binding.etDescripcion.text.toString().trim()
        val whatsapp = binding.etWhatsapp.text.toString().trim()

        if (nombre.isEmpty() || precio <= 0.0 || whatsapp.length < 10) {
            Toast.makeText(this, "Completa nombre, precio válido y WhatsApp de 10 dígitos", Toast.LENGTH_SHORT).show()
            return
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
            nombreProducto = nombre,
            precio = precio,
            descripcion = descripcion,
            whatsapp = whatsapp,
            fotoPerfilBase64 = perfilBase64,
            fotoUbicacionBase64 = ubicacionBase64,
            fotosProductosBase64 = productosBase64,
            latitud = latitudActual,
            longitud = longitudActual,
            activa = false,
            estado = "PENDIENTE"
        )

        docRef.set(publicacion)
            .addOnSuccessListener {
                val mensaje = if (publicacionIdEditar != null) {
                    "Cambios guardados y enviados nuevamente a revisión"
                } else {
                    "Publicación enviada a revisión del moderador"
                }
                Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show()
                finish()
            }
            .addOnFailureListener { e ->
                binding.btnPublicar.isEnabled = true
                Toast.makeText(this, "Error al guardar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}