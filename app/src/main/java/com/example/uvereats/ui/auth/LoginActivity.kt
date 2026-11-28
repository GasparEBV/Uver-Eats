package com.example.uvereats.ui.auth

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.uvereats.MainActivity
import com.example.uvereats.databinding.ActivityLoginBinding
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val regexMatricula = Regex("^[sS]\\d{8}$")

    companion object {
        private const val CORREO_DEMO_REVIEWER = "zs00000000@estudiantes.uv.mx"
    }

    override fun onStart() {
        super.onStart()
        val usuarioActual = auth.currentUser
        if (usuarioActual != null) {
            usuarioActual.reload().addOnSuccessListener {
                val esCuentaDemo = usuarioActual.email.equals(CORREO_DEMO_REVIEWER, ignoreCase = true)
                if (usuarioActual.isEmailVerified || esCuentaDemo) {
                    db.collection("usuarios").document(usuarioActual.uid).get()
                        .addOnSuccessListener { doc ->
                            if (doc.exists()) {
                                verificarYEntrar(doc)
                            } else {
                                auth.signOut()
                            }
                        }
                } else {
                    auth.signOut()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        com.example.uvereats.utils.ThemeHelper.aplicarTemaGuardado(this)
        super.onCreate(savedInstanceState)

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val esModoOscuro = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
            .isAppearanceLightStatusBars = !esModoOscuro

        mostrarAvisoSeguridad()

        binding.btnIniciarSesion.setOnClickListener {
            val matricula = binding.etMatricula.text.toString().trim()
            val pass = binding.etPassword.text.toString().trim()

            if (!validarCampos(matricula, pass)) return@setOnClickListener
            iniciarSesion(matricula.uppercase(), pass)
        }

        binding.tvOlvidePassword.setOnClickListener {
            mostrarDialogoRecuperarPassword()
        }

        binding.btnRegistrar.setOnClickListener {
            startActivity(Intent(this, RegistroActivity::class.java))
        }
    }

    private fun mostrarAvisoSeguridad() {
        val prefs = getSharedPreferences("uvereats_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("ocultar_aviso_seguridad", false)) return

        val dominioOficial = obtenerDominioOficial()

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 24, 60, 8)
        }

        val checkNoMostrar = CheckBox(this).apply {
            text = "No volver a mostrar este aviso"
        }
        contenedor.addView(checkNoMostrar)

        AlertDialog.Builder(this)
            .setTitle("Normas y Seguridad • UVer Eats")
            .setMessage(
                "• Plataforma independiente creada por estudiantes (no administrada oficialmente por la UV).\n" +
                        "• Realiza entregas únicamente en zonas públicas y concurridas del campus.\n" +
                        "• Nuestros correos oficiales provienen exclusivamente de noreply@$dominioOficial."
            )
            .setView(contenedor)
            .setCancelable(false)
            .setPositiveButton("Aceptar y continuar") { _, _ ->
                if (checkNoMostrar.isChecked) {
                    prefs.edit().putBoolean("ocultar_aviso_seguridad", true).apply()
                }
            }
            .show()
    }

    private fun validarCampos(matricula: String, pass: String): Boolean {
        if (!regexMatricula.matches(matricula)) {
            Toast.makeText(this, "Ingresa una matrícula válida (ej. S26001234)", Toast.LENGTH_SHORT).show()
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

    private fun iniciarSesion(matricula: String, pass: String) {
        val correo = construirCorreoUV(matricula)
        val dominioOficial = obtenerDominioOficial()

        auth.signInWithEmailAndPassword(correo, pass)
            .addOnSuccessListener { result ->
                val user = result.user ?: return@addOnSuccessListener
                val esCuentaDemo = correo.equals(CORREO_DEMO_REVIEWER, ignoreCase = true)

                if (!user.isEmailVerified && !esCuentaDemo) {
                    AlertDialog.Builder(this)
                        .setTitle("Correo sin verificar")
                        .setMessage(
                            "Debes abrir el enlace de confirmación enviado a $correo antes de entrar.\n\n" +
                                    "Verifica que el remitente sea:\nnoreply@$dominioOficial"
                        )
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
                        if (!doc.exists()) {
                            auth.signOut()
                            Toast.makeText(this, "Perfil no encontrado. Regístrate primero.", Toast.LENGTH_SHORT).show()
                            return@addOnSuccessListener
                        }
                        verificarYEntrar(doc)
                    }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Matrícula o contraseña incorrecta", Toast.LENGTH_LONG).show()
            }
    }

    private fun mostrarDialogoRecuperarPassword() {
        val matriculaPrevia = binding.etMatricula.text.toString().trim().uppercase()
        val dominioOficial = obtenerDominioOficial()

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val etMatRecuperar = EditText(this).apply {
            hint = "Matrícula UV (ej. S26001234)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(InputFilter.LengthFilter(9))
            setText(matriculaPrevia)
        }
        contenedor.addView(etMatRecuperar)

        AlertDialog.Builder(this)
            .setTitle("Recuperar contraseña")
            .setMessage("Te enviaremos un enlace seguro a tu correo institucional UV.")
            .setView(contenedor)
            .setPositiveButton("Enviar correo") { _, _ ->
                val mat = etMatRecuperar.text.toString().trim().uppercase()
                if (!regexMatricula.matches(mat)) {
                    Toast.makeText(this, "Ingresa una matrícula válida (ej. S26001234)", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val correo = construirCorreoUV(mat)
                auth.sendPasswordResetEmail(correo)
                    .addOnSuccessListener {
                        AlertDialog.Builder(this)
                            .setTitle("Enlace enviado")
                            .setMessage(
                                "Revisa tu bandeja de entrada o spam en:\n$correo\n\n" +
                                        "Verifica que el remitente sea:\nnoreply@$dominioOficial"
                            )
                            .setPositiveButton("Entendido", null)
                            .show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "No se pudo enviar: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun irAPantallaPrincipal(rol: String) {
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("ROL_USUARIO", rol)
        startActivity(intent)
        finish()
    }

    private fun verificarYEntrar(doc: DocumentSnapshot) {
        val baneado = doc.getBoolean("baneado") ?: false
        val baneadoHasta = doc.getLong("baneadoHasta") ?: 0L
        val ahora = System.currentTimeMillis()

        if (baneado) {
            if (baneadoHasta > 0L && ahora >= baneadoHasta) {
                doc.reference.update(
                    mapOf(
                        "baneado" to false,
                        "baneadoHasta" to 0L,
                        "motivoBaneo" to ""
                    )
                ).addOnSuccessListener {
                    continuarVerificacionIngreso(doc)
                }.addOnFailureListener {
                    // Si el usuario adelantó la hora de su celular, Firestore bloquea el desbaneo
                    mostrarDialogoCuentaSuspendida(doc, baneadoHasta)
                }
                return
            }

            mostrarDialogoCuentaSuspendida(doc, baneadoHasta)
            return
        }

        continuarVerificacionIngreso(doc)
    }

    private fun mostrarDialogoCuentaSuspendida(doc: DocumentSnapshot, baneadoHasta: Long) {
        val motivo = doc.getString("motivoBaneo")?.takeIf { it.isNotBlank() }
            ?: "Incumplimiento de las normas de la comunidad UV."
        val vigenciaTexto = if (baneadoHasta > 0L) {
            val sdf = SimpleDateFormat("dd/MM/yyyy 'a las' HH:mm", Locale.getDefault())
            "\nFin de la suspensión: ${sdf.format(Date(baneadoHasta))}"
        } else {
            "\nDuración: Permanente"
        }

        auth.signOut()
        AlertDialog.Builder(this)
            .setTitle("Cuenta suspendida")
            .setMessage(
                "Tu acceso a UVer Eats ha sido restringido por un moderador.\n\n" +
                        "Motivo: $motivo$vigenciaTexto"
            )
            .setPositiveButton("Entendido", null)
            .setCancelable(false)
            .show()
    }

    private fun continuarVerificacionIngreso(doc: DocumentSnapshot) {
        val rol = doc.getString("rol") ?: "ESTUDIANTE"
        if (rol == "MODERADOR") {
            irAPantallaPrincipal(rol)
            return
        }

        db.collection("configuracion").document("estado_app").get()
            .addOnSuccessListener { estadoDoc ->
                val enMantenimiento = estadoDoc.getBoolean("mantenimiento") ?: false
                if (enMantenimiento) {
                    val mensaje = estadoDoc.getString("mensaje")?.takeIf { it.isNotBlank() }
                        ?: "UVer Eats está en mantenimiento. Solo los moderadores pueden iniciar sesión en este momento."
                    auth.signOut()
                    AlertDialog.Builder(this)
                        .setTitle("Modo mantenimiento")
                        .setMessage(mensaje)
                        .setPositiveButton("Entendido", null)
                        .setCancelable(false)
                        .show()
                } else {
                    irAPantallaPrincipal(rol)
                }
            }
            .addOnFailureListener {
                irAPantallaPrincipal(rol)
            }
    }

    private fun obtenerDominioOficial(): String {
        val projectId = FirebaseApp.getInstance().options.projectId
        return if (!projectId.isNullOrBlank()) "$projectId.firebaseapp.com" else "firebaseapp.com"
    }
}