package com.example.uvereats

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.uvereats.databinding.ActivityMainBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.ui.auth.LoginActivity
import com.example.uvereats.ui.home.HomePagerAdapter
import com.example.uvereats.ui.home.MapaFragment
import com.example.uvereats.ui.moderador.ModeradorActivity
import com.example.uvereats.ui.pos.PublicarProductoActivity
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.osmdroid.config.Configuration

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    var publicacionPendienteMapa: Publicacion? = null

    private var usuarioListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var avisoListener: com.google.firebase.firestore.ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE))
            userAgentValue = "UVerEats-CampusApp/1.0 (contacto@uvereats.mx)"
        }

        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val rolUsuario = intent.getStringExtra("ROL_USUARIO") ?: "ESTUDIANTE"

        // Todos los usuarios (incluidos moderadores) pueden publicar productos
        binding.btnQuieroVender.visibility = View.VISIBLE
        binding.btnQuieroVender.setOnClickListener {
            verificarLimiteYAbrirPublicar()
        }

        // Botón adicional exclusivo para moderadores
        if (rolUsuario == "MODERADOR") {
            binding.btnModerar.visibility = View.VISIBLE
            binding.btnModerar.setOnClickListener {
                startActivity(Intent(this, ModeradorActivity::class.java))
            }
        } else {
            binding.btnModerar.visibility = View.GONE
        }

        binding.btnCerrarSesion.setOnClickListener {
            FirebaseAuth.getInstance().signOut()
            val intent = Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }

        binding.viewPager.adapter = HomePagerAdapter(this)
        binding.viewPager.offscreenPageLimit = 2

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = when (position) {
                0 -> "Directorio"
                1 -> "Mapa"
                else -> "Mis Posts"
            }
        }.attach()

        escucharEstadoCuentaYAvisoGlobal()
    }

    private fun escucharEstadoCuentaYAvisoGlobal() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()

        // 1. Expulsión inmediata si un moderador suspende la cuenta en vivo
        usuarioListener = db.collection("usuarios").document(uid)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.getBoolean("baneado") == true) {
                    FirebaseAuth.getInstance().signOut()
                    Toast.makeText(this, "Tu cuenta ha sido suspendida por un moderador.", Toast.LENGTH_LONG).show()
                    val intent = Intent(this, LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                    finish()
                }
            }

        // 2. Mensaje emergente global publicado por los moderadores
        avisoListener = db.collection("configuracion").document("aviso_global")
            .addSnapshotListener { doc, _ ->
                if (doc == null || !doc.exists()) return@addSnapshotListener
                val activo = doc.getBoolean("activo") ?: false
                if (!activo) return@addSnapshotListener

                val idAviso = doc.getString("idAviso") ?: return@addSnapshotListener
                val prefs = getSharedPreferences("uvereats_avisos", Context.MODE_PRIVATE)
                if (prefs.getString("ultimo_aviso_visto", "") == idAviso) return@addSnapshotListener

                val titulo = doc.getString("titulo") ?: "Aviso de Moderación UV"
                val mensaje = doc.getString("mensaje") ?: ""

                if (mensaje.isNotBlank() && !isFinishing) {
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("📢 $titulo")
                        .setMessage(mensaje)
                        .setPositiveButton("Entendido") { _, _ ->
                            prefs.edit().putString("ultimo_aviso_visto", idAviso).apply()
                        }
                        .show()
                }
            }
    }

    override fun onDestroy() {
        super.onDestroy()
        usuarioListener?.remove()
        avisoListener?.remove()
    }

    fun irAMapaConVendedor(pub: Publicacion) {
        publicacionPendienteMapa = pub
        binding.viewPager.setCurrentItem(1, true)

        val mapaFragment = supportFragmentManager.fragments
            .filterIsInstance<MapaFragment>()
            .firstOrNull()

        if (mapaFragment != null && mapaFragment.isAdded) {
            mapaFragment.enfocarVendedor(pub)
        }
    }

    private fun verificarLimiteYAbrirPublicar() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance().collection("publicaciones")
            .whereEqualTo("vendedorUid", uid)
            .get()
            .addOnSuccessListener { docs ->
                val vigentes = docs.count { doc ->
                    val estado = doc.getString("estado") ?: ""
                    estado == "PENDIENTE" || estado == "APROBADA"
                }
                if (vigentes >= 2) {
                    Toast.makeText(
                        this,
                        "Límite alcanzado: máximo 2 tiendas activas o en revisión. Edita o elimina una en 'Mis Posts'.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    startActivity(Intent(this, PublicarProductoActivity::class.java))
                }
            }
    }
}