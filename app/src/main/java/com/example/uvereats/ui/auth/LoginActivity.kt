package com.example.uvereats.ui.auth

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.uvereats.MainActivity
import com.example.uvereats.databinding.ActivityLoginBinding
import com.example.uvereats.model.Usuario
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    override fun onStart() {
        super.onStart()
        // Si ya hay una sesión activa, consulta su rol y entra directo
        val usuarioActual = auth.currentUser
        if (usuarioActual != null) {
            db.collection("usuarios").document(usuarioActual.uid).get()
                .addOnSuccessListener { doc ->
                    val rol = doc.getString("rol") ?: "COMPRADOR"
                    irAPantallaPrincipal(rol)
                }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnIniciarSesion.setOnClickListener {
            val correo = binding.etCorreo.text.toString().trim()
            val pass = binding.etPassword.text.toString().trim()
            if (correo.isEmpty() || pass.length < 6) {
                Toast.makeText(this, "Ingresa correo y contraseña de al menos 6 caracteres", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            iniciarSesion(correo, pass)
        }

        binding.btnRegistrar.setOnClickListener {
            val correo = binding.etCorreo.text.toString().trim()
            val pass = binding.etPassword.text.toString().trim()
            if (correo.isEmpty() || pass.length < 6) {
                Toast.makeText(this, "Ingresa correo y contraseña de al menos 6 caracteres", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val rol = if (binding.rbVendedor.isChecked) "VENDEDOR" else "COMPRADOR"
            registrarUsuario(correo, pass, rol)
        }
    }

    private fun registrarUsuario(correo: String, pass: String, rol: String) {
        auth.createUserWithEmailAndPassword(correo, pass)
            .addOnSuccessListener { result ->
                val uid = result.user?.uid ?: return@addOnSuccessListener
                val usuario = Usuario(uid = uid, correo = correo, rol = rol)

                db.collection("usuarios").document(uid).set(usuario)
                    .addOnSuccessListener {
                        irAPantallaPrincipal(rol)
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al registrar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun iniciarSesion(correo: String, pass: String) {
        auth.signInWithEmailAndPassword(correo, pass)
            .addOnSuccessListener { result ->
                val uid = result.user?.uid ?: return@addOnSuccessListener
                db.collection("usuarios").document(uid).get()
                    .addOnSuccessListener { doc ->
                        val rol = doc.getString("rol") ?: "COMPRADOR"
                        irAPantallaPrincipal(rol)
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al entrar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun irAPantallaPrincipal(rol: String) {
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("ROL_USUARIO", rol)
        startActivity(intent)
        finish()
    }
}