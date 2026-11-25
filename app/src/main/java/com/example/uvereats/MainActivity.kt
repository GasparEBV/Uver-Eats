package com.example.uvereats

import android.content.Context
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.uvereats.databinding.ActivityMainBinding
import com.example.uvereats.ui.home.HomePagerAdapter
import com.google.android.material.tabs.TabLayoutMediator
import org.osmdroid.config.Configuration

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configurar osmdroid antes de inflar cualquier vista del mapa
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

        binding.viewPager.adapter = HomePagerAdapter(this)
        binding.viewPager.offscreenPageLimit = 1

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = if (position == 0) "Directorio" else "Mapa"
        }.attach()

        val rolUsuario = intent.getStringExtra("ROL_USUARIO") ?: "COMPRADOR"

        when (rolUsuario) {
            "VENDEDOR" -> {
                binding.btnQuieroVender.visibility = android.view.View.VISIBLE
                binding.btnQuieroVender.text = "+ Vender"
                binding.btnQuieroVender.setOnClickListener {
                    startActivity(android.content.Intent(this, com.example.uvereats.ui.pos.PublicarProductoActivity::class.java))
                }
            }
            "MODERADOR" -> {
                binding.btnQuieroVender.visibility = android.view.View.VISIBLE
                binding.btnQuieroVender.text = "Moderar"
            }
            else -> {
                binding.btnQuieroVender.visibility = android.view.View.GONE
            }
        }
    }
}