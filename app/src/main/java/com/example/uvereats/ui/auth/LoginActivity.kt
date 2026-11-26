package com.example.uvereats.ui.auth

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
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
    private val regexMatricula = Regex("^[sS]\\d{8}$")

    override fun onStart() {
        super.onStart()
        val usuarioActual = auth.currentUser
        if (usuarioActual != null) {
            usuarioActual.reload().addOnSuccessListener {
                if (usuarioActual.isEmailVerified) {
                    db.collection("usuarios").document(usuarioActual.uid).get()
                        .addOnSuccessListener { doc ->
                            verificarYEntrar(doc)

                        }
                } else {
                    auth.signOut()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        mostrarAvisoSeguridad()

        binding.btnIniciarSesion.setOnClickListener {
            val matricula = binding.etMatricula.text.toString().trim()
            val pass = binding.etPassword.text.toString().trim()

            if (!validarCampos(matricula, pass)) return@setOnClickListener
            iniciarSesion(matricula.uppercase(), pass)
        }

        binding.btnRegistrar.setOnClickListener {
            val matricula = binding.etMatricula.text.toString().trim()
            val pass = binding.etPassword.text.toString().trim()

            if (!validarCampos(matricula, pass)) return@setOnClickListener
            registrarEstudiante(matricula.uppercase(), pass)
        }
    }

    private fun mostrarAvisoSeguridad() {
        val prefs = getSharedPreferences("uvereats_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("ocultar_aviso_seguridad", false)) return

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 24, 60, 8)
        }

        val checkNoMostrar = CheckBox(this).apply {
            text = "No volver a mostrar este aviso"
        }
        contenedor.addView(checkNoMostrar)

        AlertDialog.Builder(this)
            .setTitle("Aviso de Seguridad UV")
            .setMessage(
                "Para una experiencia segura en UVer Eats:\n\n" +
                        "• Realiza entregas únicamente dentro de zonas concurridas del campus.\n" +
                        "• Prioriza tiendas con la insignia ✓ Vendedor Verificado.\n" +
                        "• Nunca compartas tu contraseña institucional ni códigos de verificación."
            )
            .setView(contenedor)
            .setCancelable(false)
            .setPositiveButton("Entendido") { _, _ ->
                if (checkNoMostrar.isChecked) {
                    prefs.edit().putBoolean("ocultar_aviso_seguridad", true).apply()
                }
            }
            .show()
    }

    private fun validarCampos(matricula: String, pass: String): Boolean {
        if (!regexMatricula.matches(matricula)) {
            Toast.makeText(this, "Ingresa una matrícula válida (ej. S24001699)", Toast.LENGTH_SHORT).show()
            return false
        }
        if (pass.length < 6) {
            Toast.makeText(this, "La contraseña debe tener al menos 6 caracteres", Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    private fun construirCorreoUV(matricula: String): String {
        return "z${matricula.trim().lowercase()}@estudiantes.uv.mx"
    }

    private fun registrarEstudiante(matricula: String, pass: String) {
        val correo = construirCorreoUV(matricula)

        auth.createUserWithEmailAndPassword(correo, pass)
            .addOnSuccessListener { result ->
                val user = result.user ?: return@addOnSuccessListener
                val usuario = Usuario(
                    uid = user.uid,
                    matricula = matricula,
                    correo = correo,
                    rol = "ESTUDIANTE"
                )

                db.collection("usuarios").document(user.uid).set(usuario)
                    .addOnSuccessListener {
                        user.sendEmailVerification()
                            .addOnSuccessListener {
                                auth.signOut()
                                mostrarDialogoVerificacionEnviada(correo)
                            }
                            .addOnFailureListener { e ->
                                auth.signOut()
                                Toast.makeText(this, "Cuenta creada, pero falló el envío del correo: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al registrar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun iniciarSesion(matricula: String, pass: String) {
        val correo = construirCorreoUV(matricula)

        auth.signInWithEmailAndPassword(correo, pass)
            .addOnSuccessListener { result ->
                val user = result.user ?: return@addOnSuccessListener

                if (!user.isEmailVerified) {
                    AlertDialog.Builder(this)
                        .setTitle("Correo sin verificar")
                        .setMessage("Debes abrir el enlace de confirmación que enviamos a $correo antes de iniciar sesión.")
                        .setPositiveButton("Reenviar correo") { _, _ ->
                            user.sendEmailVerification()
                            auth.signOut()
                            Toast.makeText(this, "Enlace reenviado a $correo", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Cerrar") { _, _ ->
                            auth.signOut()
                        }
                        .setCancelable(false)
                        .show()
                    return@addOnSuccessListener
                }

                db.collection("usuarios").document(user.uid).get()
                    .addOnSuccessListener { doc ->

                        verificarYEntrar(doc)
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Matrícula o contraseña incorrecta: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun mostrarDialogoVerificacionEnviada(correo: String) {
        AlertDialog.Builder(this)
            .setTitle("Verifica tu correo UV")
            .setMessage("Enviamos un enlace de activación a:\n\n$correo\n\nRevisa tu bandeja de entrada o correo no deseado en Outlook, haz clic en el enlace y regresa aquí para iniciar sesión.")
            .setPositiveButton("Entendido", null)
            .show()
    }

    private fun irAPantallaPrincipal(rol: String) {
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("ROL_USUARIO", rol)
        startActivity(intent)
        finish()
    }

    private fun verificarYEntrar(doc: com.google.firebase.firestore.DocumentSnapshot) {
        val baneado = doc.getBoolean("baneado") ?: false
        if (baneado) {
            val motivo = doc.getString("motivoBaneo")?.takeIf { it.isNotBlank() }
                ?: "Incumplimiento de las normas de la comunidad UV."
            auth.signOut()
            AlertDialog.Builder(this)
                .setTitle("Cuenta suspendida")
                .setMessage("Tu acceso a UVer Eats ha sido restringido por un moderador.\n\nMotivo: $motivo")
                .setPositiveButton("Entendido", null)
                .setCancelable(false)
                .show()
            return
        }

        val rol = doc.getString("rol") ?: "ESTUDIANTE"
        irAPantallaPrincipal(rol)
    }
}