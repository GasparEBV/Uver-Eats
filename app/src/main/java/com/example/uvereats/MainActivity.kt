package com.example.uvereats

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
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
import org.osmdroid.config.Configuration

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    var publicacionPendienteMapa: Publicacion? = null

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
            startActivity(Intent(this, PublicarProductoActivity::class.java))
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
}