package com.example.uvereats.ui.auth

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.uvereats.databinding.ActivityRegistroBinding
import com.example.uvereats.model.Usuario
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class RegistroActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegistroBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val regexMatricula = Regex("^[sS]\\d{8}$")

    override fun onCreate(savedInstanceState: Bundle?) {
        com.example.uvereats.utils.ThemeHelper.aplicarTemaGuardado(this)
        super.onCreate(savedInstanceState)

        binding = ActivityRegistroBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val esModoOscuro = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
            .isAppearanceLightStatusBars = !esModoOscuro

        binding.btnEnviarCodigoRegistro.text = "Registrar y enviar enlace"
        binding.btnVolverLogin.setOnClickListener { finish() }

        binding.btnEnviarCodigoRegistro.setOnClickListener {
            val matricula = binding.etRegMatricula.text.toString().trim().uppercase()
            val pass = binding.etRegPassword.text.toString().trim()
            val passConfirm = binding.etRegConfirmarPassword.text.toString().trim()

            if (!validarFormulario(matricula, pass, passConfirm)) return@setOnClickListener
            registrarEstudiante(matricula, pass)
        }
    }

    private fun validarFormulario(matricula: String, pass: String, passConfirm: String): Boolean {
        if (!regexMatricula.matches(matricula) || matricula == "S00000000") {
            Toast.makeText(this, "Ingresa una matrícula UV válida (ej. S24001234)", Toast.LENGTH_SHORT).show()
            return false
        }
        if (pass.length < 6) {
            Toast.makeText(this, "La contraseña debe tener al menos 6 caracteres", Toast.LENGTH_SHORT).show()
            return false
        }
        if (pass != passConfirm) {
            Toast.makeText(this, "Las contraseñas no coinciden", Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    private fun registrarEstudiante(matricula: String, pass: String) {
        val correo = "z${matricula.lowercase()}@estudiantes.uv.mx"
        binding.btnEnviarCodigoRegistro.isEnabled = false
        binding.btnEnviarCodigoRegistro.text = "Creando cuenta..."

        auth.createUserWithEmailAndPassword(correo, pass)
            .addOnSuccessListener { result ->
                val user = result.user ?: return@addOnSuccessListener
                val usuario = Usuario(
                    uid = user.uid,
                    matricula = matricula,
                    correo = correo,
                    rol = "ESTUDIANTE",
                    baneado = false
                )

                db.collection("usuarios").document(user.uid).set(usuario)
                    .addOnSuccessListener {
                        user.sendEmailVerification()
                            .addOnSuccessListener {
                                auth.signOut()
                                mostrarDialogoAutenticidadCorreo(correo)
                            }
                            .addOnFailureListener { e ->
                                auth.signOut()
                                binding.btnEnviarCodigoRegistro.isEnabled = true
                                binding.btnEnviarCodigoRegistro.text = "Registrar y enviar enlace"
                                Toast.makeText(
                                    this,
                                    "Cuenta creada, pero falló el envío del correo: ${e.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                    .addOnFailureListener { e ->
                        binding.btnEnviarCodigoRegistro.isEnabled = true
                        binding.btnEnviarCodigoRegistro.text = "Registrar y enviar enlace"
                        Toast.makeText(this, "Error al guardar perfil: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .addOnFailureListener { e ->
                binding.btnEnviarCodigoRegistro.isEnabled = true
                binding.btnEnviarCodigoRegistro.text = "Registrar y enviar enlace"
                Toast.makeText(this, "No se pudo registrar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun mostrarDialogoAutenticidadCorreo(correo: String) {
        val projectId = FirebaseApp.getInstance().options.projectId
        val dominioOficial = if (!projectId.isNullOrBlank()) "$projectId.firebaseapp.com" else "firebaseapp.com"
        val remitenteOficial = "noreply@$dominioOficial"

        AlertDialog.Builder(this)
            .setTitle("Verifica tu correo institucional")
            .setMessage(
                "Enviamos un enlace de activación a:\n$correo\n\n" +
                        "¿Cómo comprobar que el correo es 100% original?\n" +
                        "1. Remitente oficial:\n   $remitenteOficial\n" +
                        "2. Enlace seguro:\n   Debe empezar con https://$dominioOficial/__/auth/action\n" +
                        "3. Nunca te pediremos tu contraseña de MiUV ni responder el correo.\n\n" +
                        "Revisa tu bandeja de entrada o correo no deseado en Outlook, toca el enlace y regresa para iniciar sesión."
            )
            .setCancelable(false)
            .setPositiveButton("Ir a iniciar sesión") { _, _ ->
                finish()
            }
            .show()
    }
}