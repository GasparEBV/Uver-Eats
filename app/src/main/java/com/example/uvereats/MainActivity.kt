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
import com.example.uvereats.ui.auth.LoginActivity
import com.example.uvereats.ui.home.HomePagerAdapter
import com.example.uvereats.ui.moderador.ModeradorActivity
import com.example.uvereats.ui.pos.PublicarProductoActivity
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.auth.FirebaseAuth
import org.osmdroid.config.Configuration

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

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

        val rolUsuario = intent.getStringExtra("ROL_USUARIO") ?: "COMPRADOR"

        when (rolUsuario) {
            "VENDEDOR" -> {
                binding.btnQuieroVender.visibility = View.VISIBLE
                binding.btnQuieroVender.text = "+ Vender"
                binding.btnQuieroVender.setOnClickListener {
                    startActivity(Intent(this, PublicarProductoActivity::class.java))
                }
            }
            "MODERADOR" -> {
                binding.btnQuieroVender.visibility = View.VISIBLE
                binding.btnQuieroVender.text = "Moderar"
                binding.btnQuieroVender.setOnClickListener {
                    startActivity(Intent(this, ModeradorActivity::class.java))
                }
            }
            else -> {
                binding.btnQuieroVender.visibility = View.GONE
            }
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
        binding.viewPager.offscreenPageLimit = 1

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = if (position == 0) "Directorio" else "Mapa"
        }.attach()
    }
}