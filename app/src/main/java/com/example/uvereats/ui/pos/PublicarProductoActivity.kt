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

            // Limita a máximo 4 fotos para mantener ligera la carga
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

        binding.btnSeleccionarPerfil.setOnClickListener { pickPerfil.launch("image/*") }
        binding.btnSeleccionarUbicacion.setOnClickListener { pickUbicacion.launch("image/*") }
        binding.btnSeleccionarProductos.setOnClickListener { pickProductos.launch("image/*") }
        binding.btnCapturarGps.setOnClickListener { capturarUbicacionGps() }
        binding.btnPublicar.setOnClickListener { guardarPublicacion() }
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
            Toast.makeText(this, "No se pudo obtener señal GPS, se usará ubicación del campus", Toast.LENGTH_SHORT).show()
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
        val docRef = db.collection("publicaciones").document()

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
                Toast.makeText(this, "Publicación enviada a revisión del moderador", Toast.LENGTH_LONG).show()
                finish()
            }
            .addOnFailureListener { e ->
                binding.btnPublicar.isEnabled = true
                Toast.makeText(this, "Error al publicar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}