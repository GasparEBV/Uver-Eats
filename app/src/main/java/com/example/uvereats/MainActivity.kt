package com.example.uvereats

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.InputFilter
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.PopupMenu
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.ViewModelProvider
import com.example.uvereats.databinding.ActivityMainBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.ui.auth.LoginActivity
import com.example.uvereats.ui.home.HomePagerAdapter
import com.example.uvereats.ui.home.MapaFragment
import com.example.uvereats.ui.home.PublicacionesViewModel
import com.example.uvereats.ui.moderador.ModeradorActivity
import com.example.uvereats.ui.pos.PublicarProductoActivity
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import org.osmdroid.config.Configuration
import java.util.Locale

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_UI = "uvereats_ui_prefs"
        private const val KEY_MODO_NAVEGACION = "modo_navegacion"
        const val NAV_INFERIOR = "INFERIOR"
        const val NAV_SUPERIOR = "SUPERIOR"
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var headerView: View

    private lateinit var publicacionesViewModel: PublicacionesViewModel
    private val refrescarAlVolverLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        publicacionesViewModel.cargarPublicaciones()
    }
    var publicacionPendienteMapa: Publicacion? = null
    var publicacionPendienteDirectorioId: String? = null

    private var rolUsuarioActual = "ESTUDIANTE"
    private var usuarioListener: ListenerRegistration? = null
    private var avisoListener: ListenerRegistration? = null
    private var mantenimientoListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        com.example.uvereats.utils.ThemeHelper.aplicarTemaGuardado(this)
        super.onCreate(savedInstanceState)

        Configuration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE))
            userAgentValue = "UVerEats-CampusApp/1.0 (contacto@uvereats.mx)"
        }

        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false

        headerView = (binding.main as? ViewGroup)?.getChildAt(0) ?: binding.main
        if (headerView.id == View.NO_ID) {
            headerView.id = View.generateViewId()
        }
        val headerTopInicial = headerView.paddingTop
        val rootBottomInicial = binding.main.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            headerView.updatePadding(top = headerTopInicial + systemBars.top)
            v.updatePadding(
                left = systemBars.left,
                right = systemBars.right,
                bottom = rootBottomInicial + systemBars.bottom
            )
            insets
        }

        rolUsuarioActual = intent.getStringExtra("ROL_USUARIO") ?: "ESTUDIANTE"

        binding.btnQuieroVender.visibility = View.VISIBLE
        binding.btnQuieroVender.setOnClickListener {
            verificarLimiteYAbrirPublicar()
        }

        publicacionesViewModel = ViewModelProvider(this)[PublicacionesViewModel::class.java]

        if (rolUsuarioActual == "MODERADOR") {
            binding.btnModerar.visibility = View.VISIBLE
            binding.btnModerar.setOnClickListener {
                refrescarAlVolverLauncher.launch(Intent(this, ModeradorActivity::class.java))
            }
        } else {
            binding.btnModerar.visibility = View.GONE
        }

        binding.btnOpciones.setOnClickListener { anchor ->
            mostrarMenuOpciones(anchor)
        }

        binding.viewPager.adapter = HomePagerAdapter(this)
        binding.viewPager.offscreenPageLimit = 2

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = when (position) {
                0 -> getString(R.string.tab_directorio)
                1 -> getString(R.string.tab_mapa)
                else -> getString(R.string.tab_mis_posts)
            }
        }.attach()

        aplicarModoNavegacion(obtenerModoNavegacion())

        escucharEstadoCuentaYAvisoGlobal()
    }

    private fun obtenerModoNavegacion(): String {
        val prefs = getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE)
        return prefs.getString(KEY_MODO_NAVEGACION, NAV_INFERIOR) ?: NAV_INFERIOR
    }

    private fun aplicarModoNavegacion(modo: String) {
        val usarInferior = modo == NAV_INFERIOR
        val rootContainer = binding.main as? ViewGroup

        when (rootContainer) {
            is LinearLayout -> {
                if (usarInferior) {
                    if (rootContainer.indexOfChild(binding.tabLayout) != rootContainer.childCount - 1) {
                        rootContainer.removeView(binding.tabLayout)
                        rootContainer.addView(binding.tabLayout)
                    }
                } else {
                    if (rootContainer.indexOfChild(binding.tabLayout) != 1) {
                        rootContainer.removeView(binding.tabLayout)
                        rootContainer.addView(binding.tabLayout, 1)
                    }
                }
            }
            is ConstraintLayout -> {
                val tabParams = binding.tabLayout.layoutParams as? ConstraintLayout.LayoutParams
                val vpParams = binding.viewPager.layoutParams as? ConstraintLayout.LayoutParams
                if (tabParams != null && vpParams != null) {
                    if (usarInferior) {
                        tabParams.topToBottom = ConstraintLayout.LayoutParams.UNSET
                        tabParams.topToTop = ConstraintLayout.LayoutParams.UNSET
                        tabParams.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID

                        vpParams.topToBottom = headerView.id
                        vpParams.bottomToBottom = ConstraintLayout.LayoutParams.UNSET
                        vpParams.bottomToTop = binding.tabLayout.id
                    } else {
                        tabParams.bottomToBottom = ConstraintLayout.LayoutParams.UNSET
                        tabParams.bottomToTop = ConstraintLayout.LayoutParams.UNSET
                        tabParams.topToBottom = headerView.id

                        vpParams.topToBottom = binding.tabLayout.id
                        vpParams.bottomToTop = ConstraintLayout.LayoutParams.UNSET
                        vpParams.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
                    }
                    binding.tabLayout.layoutParams = tabParams
                    binding.viewPager.layoutParams = vpParams
                }
            }
        }

        binding.tabLayout.setSelectedTabIndicatorGravity(
            if (usarInferior) TabLayout.INDICATOR_GRAVITY_TOP else TabLayout.INDICATOR_GRAVITY_BOTTOM
        )
        binding.tabLayout.elevation = if (usarInferior) 8f else 0f
        binding.viewPager.isUserInputEnabled = !usarInferior
    }

    private fun mostrarSelectorNavegacion() {
        val opciones = arrayOf(
            "Inferior (barra abajo, sin deslizar)",
            "Superior (pestañas arriba, deslizable)"
        )
        val indiceActual = if (obtenerModoNavegacion() == NAV_SUPERIOR) 1 else 0

        AlertDialog.Builder(this)
            .setTitle("Posición de navegación")
            .setSingleChoiceItems(opciones, indiceActual) { dialog, which ->
                val nuevoModo = if (which == 1) NAV_SUPERIOR else NAV_INFERIOR
                getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_MODO_NAVEGACION, nuevoModo)
                    .apply()
                aplicarModoNavegacion(nuevoModo)
                dialog.dismiss()
            }
            .setNegativeButton(getString(R.string.btn_cancelar), null)
            .show()
    }

    private fun mostrarMenuOpciones(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 0, 0, getString(R.string.menu_tema))
        popup.menu.add(0, 1, 1, "Navegación")
        popup.menu.add(0, 2, 2, getString(R.string.menu_idioma))
        popup.menu.add(0, 3, 3, getString(R.string.menu_reportar_bug))
        popup.menu.add(0, 4, 4, getString(R.string.menu_acerca_de))
        popup.menu.add(0, 5, 5, getString(R.string.menu_cerrar_sesion))

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                0 -> {
                    mostrarSelectorTema()
                    true
                }
                1 -> {
                    mostrarSelectorNavegacion()
                    true
                }
                2 -> {
                    mostrarSelectorIdioma()
                    true
                }
                3 -> {
                    mostrarDialogoReportarBug()
                    true
                }
                4 -> {
                    mostrarDialogoAboutUs()
                    true
                }
                5 -> {
                    cerrarSesion()
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun mostrarSelectorTema() {
        val opciones = arrayOf(
            getString(R.string.tema_sistema),
            getString(R.string.tema_claro),
            getString(R.string.tema_oscuro)
        )
        val modoActual = com.example.uvereats.utils.ThemeHelper.obtenerModoGuardado(this)
        val indiceActual = when (modoActual) {
            com.example.uvereats.utils.ThemeHelper.MODO_CLARO -> 1
            com.example.uvereats.utils.ThemeHelper.MODO_OSCURO -> 2
            else -> 0
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.titulo_tema))
            .setSingleChoiceItems(opciones, indiceActual) { dialog, which ->
                val nuevoModo = when (which) {
                    1 -> com.example.uvereats.utils.ThemeHelper.MODO_CLARO
                    2 -> com.example.uvereats.utils.ThemeHelper.MODO_OSCURO
                    else -> com.example.uvereats.utils.ThemeHelper.MODO_SISTEMA
                }
                dialog.dismiss()
                com.example.uvereats.utils.ThemeHelper.guardarYAplicarModo(this, nuevoModo)
            }
            .setNegativeButton(getString(R.string.btn_cancelar), null)
            .show()
    }

    private fun mostrarSelectorIdioma() {
        val opciones = arrayOf(
            getString(R.string.idioma_espanol),
            getString(R.string.idioma_ingles)
        )
        val idiomaActual = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val indiceActual = if (idiomaActual.startsWith("en")) 1 else 0

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.titulo_idioma))
            .setSingleChoiceItems(opciones, indiceActual) { dialog, which ->
                val tag = if (which == 1) "en" else "es"
                dialog.dismiss()
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }
            .setNegativeButton(getString(R.string.btn_cancelar), null)
            .show()
    }

    private fun mostrarDialogoAboutUs() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.titulo_about))
            .setMessage(getString(R.string.mensaje_about))
            .setPositiveButton(getString(R.string.btn_cerrar), null)
            .show()
    }

    private fun mostrarDialogoReportarBug() {
        val user = FirebaseAuth.getInstance().currentUser ?: return

        val categorias = listOf(
            "Interfaz / Pantalla",
            "Mapa y ubicación GPS",
            "Publicaciones o imágenes",
            "Inicio de sesión / Cuenta",
            "Otro error"
        )

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val spinnerCategoria = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_item,
                categorias
            ).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
        }

        val etDescripcionBug = EditText(this).apply {
            hint = getString(R.string.hint_bug)
            minLines = 3
            filters = arrayOf(InputFilter.LengthFilter(500))
        }

        contenedor.addView(spinnerCategoria)
        contenedor.addView(etDescripcionBug)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.titulo_bug))
            .setMessage(getString(R.string.subtitulo_bug))
            .setView(contenedor)
            .setPositiveButton(getString(R.string.btn_enviar_bug)) { _, _ ->
                val descripcion = etDescripcionBug.text.toString().trim()
                if (descripcion.length < 10) {
                    Toast.makeText(this, getString(R.string.bug_descripcion_corta), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val matricula = user.email
                    ?.substringAfter("z", "")
                    ?.substringBefore("@", "")
                    ?.uppercase(Locale.getDefault()) ?: user.uid

                val refBug = FirebaseFirestore.getInstance()
                    .collection("bugs_reportados")
                    .document(user.uid)

                refBug.get()
                    .addOnSuccessListener { snap ->
                        if (snap.exists() && snap.getBoolean("resuelto") == false) {
                            Toast.makeText(
                                this,
                                "Ya tienes un reporte técnico pendiente de revisión. Espera a que sea atendido antes de enviar otro.",
                                Toast.LENGTH_LONG
                            ).show()
                            return@addOnSuccessListener
                        }

                        val reporteBug = hashMapOf(
                            "uid" to user.uid,
                            "matricula" to matricula,
                            "categoria" to (spinnerCategoria.selectedItem?.toString() ?: "Otro error"),
                            "descripcion" to descripcion,
                            "dispositivo" to "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                            "fecha" to System.currentTimeMillis(),
                            "resuelto" to false
                        )

                        refBug.set(reporteBug)
                            .addOnSuccessListener {
                                Toast.makeText(this, getString(R.string.bug_enviado_ok), Toast.LENGTH_LONG).show()
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(
                                    this,
                                    getString(R.string.bug_enviado_error, e.message ?: "Error"),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(
                            this,
                            getString(R.string.bug_enviado_error, e.message ?: "Error"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .setNegativeButton(getString(R.string.btn_cancelar), null)
            .show()
    }

    private fun cerrarSesion() {
        FirebaseAuth.getInstance().signOut()
        val intent = Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

    private fun escucharEstadoCuentaYAvisoGlobal() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()

        usuarioListener = db.collection("usuarios").document(uid)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.getBoolean("baneado") == true) {
                    val baneadoHasta = doc.getLong("baneadoHasta") ?: 0L
                    val ahora = System.currentTimeMillis()

                    if (baneadoHasta > 0L && ahora >= baneadoHasta) {
                        doc.reference.update(
                            mapOf(
                                "baneado" to false,
                                "baneadoHasta" to 0L,
                                "motivoBaneo" to ""
                            )
                        )
                        return@addSnapshotListener
                    }

                    FirebaseAuth.getInstance().signOut()
                    Toast.makeText(this, getString(R.string.cuenta_suspendida_vivo), Toast.LENGTH_LONG).show()
                    val intent = Intent(this, LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                    finish()
                }
            }

        if (rolUsuarioActual != "MODERADOR") {
            mantenimientoListener = db.collection("configuracion").document("estado_app")
                .addSnapshotListener { doc, _ ->
                    if (doc != null && doc.getBoolean("mantenimiento") == true) {
                        val msg = doc.getString("mensaje")?.takeIf { it.isNotBlank() }
                            ?: "UVer Eats entró en modo mantenimiento. Intenta más tarde."
                        FirebaseAuth.getInstance().signOut()
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        val intent = Intent(this, LoginActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        startActivity(intent)
                        finish()
                    }
                }
        }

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
                    AlertDialog.Builder(this)
                        .setTitle(titulo)
                        .setMessage(mensaje)
                        .setPositiveButton(getString(R.string.btn_entendido)) { _, _ ->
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
        mantenimientoListener?.remove()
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

    fun irADirectorioConVendedor(pub: Publicacion) {
        publicacionPendienteDirectorioId = pub.id
        binding.viewPager.setCurrentItem(0, true)

        val directorioFragment = supportFragmentManager.fragments
            .filterIsInstance<com.example.uvereats.ui.home.DirectorioFragment>()
            .firstOrNull()

        if (directorioFragment != null && directorioFragment.isAdded) {
            directorioFragment.enfocarPublicacion(pub.id)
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
                        getString(R.string.limite_tiendas_alcanzado),
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    refrescarAlVolverLauncher.launch(Intent(this, PublicarProductoActivity::class.java))
                }
            }
    }
}