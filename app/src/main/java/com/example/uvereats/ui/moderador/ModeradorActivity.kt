package com.example.uvereats.ui.moderador

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.databinding.ActivityModeradorBinding
import com.example.uvereats.model.Publicacion
import com.google.android.material.tabs.TabLayout
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale

class ModeradorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityModeradorBinding
    private val db = FirebaseFirestore.getInstance()
    private lateinit var adapter: ModeradorAdapter
    private var listenerRegistration: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityModeradorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false

        val header = (binding.root as? ViewGroup)?.getChildAt(0) ?: binding.root
        val headerTopInicial = header.paddingTop
        val rootBottomInicial = binding.root.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            header.updatePadding(top = headerTopInicial + insets.top)
            view.updatePadding(bottom = rootBottomInicial + insets.bottom)
            windowInsets
        }

        adapter = ModeradorAdapter(
            lista = emptyList(),
            onAprobar = { pub -> cambiarEstadoPublicacion(pub, aprobar = true) },
            onRechazar = { pub -> cambiarEstadoPublicacion(pub, aprobar = false) },
            onEliminar = { pub -> confirmarEliminacion(pub) },
            onAlternarVerificado = { pub -> alternarVerificacion(pub) },
            onAlternarAnclado = { pub -> alternarAnclado(pub) },
            onBanearVendedor = { pub -> confirmarBaneoVendedor(pub) }
        )

        binding.rvPendientes.layoutManager = LinearLayoutManager(this)
        binding.rvPendientes.adapter = adapter

        binding.btnAvisoGlobal.setOnClickListener { mostrarDialogoAvisoGlobal() }
        binding.btnGestionarBaneos.setOnClickListener { mostrarDialogoCuentasBaneadas() }

        binding.tabLayoutModerador.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                val verActivas = tab?.position == 1
                escucharPublicaciones(verActivas)
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        escucharPublicaciones(verActivas = false)
    }

    private fun escucharPublicaciones(verActivas: Boolean) {
        listenerRegistration?.remove()
        val estadoFiltro = if (verActivas) "APROBADA" else "PENDIENTE"

        listenerRegistration = db.collection("publicaciones")
            .whereEqualTo("estado", estadoFiltro)
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Toast.makeText(this, "Error al cargar: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                val lista = (snapshots?.toObjects(Publicacion::class.java) ?: emptyList())
                    .sortedByDescending { it.anclada }
                adapter.actualizarLista(lista, activas = verActivas)

                binding.tvSubtituloModerador.text = if (verActivas) {
                    "Publicaciones activas en campus: ${lista.size}"
                } else {
                    "Publicaciones pendientes de revisión: ${lista.size}"
                }

                binding.tvSinPendientes.text = if (verActivas) {
                    "No hay publicaciones activas en este momento."
                } else {
                    "No hay publicaciones pendientes por revisar."
                }
                binding.tvSinPendientes.visibility = if (lista.isEmpty()) View.VISIBLE else View.GONE
            }
    }

    private fun cambiarEstadoPublicacion(pub: Publicacion, aprobar: Boolean) {
        val nuevoEstado = if (aprobar) "APROBADA" else "RECHAZADA"
        val cambios = mutableMapOf<String, Any>(
            "estado" to nuevoEstado,
            "activa" to aprobar
        )
        if (!aprobar) {
            cambios["anclada"] = false
        }

        db.collection("publicaciones").document(pub.id)
            .update(cambios)
            .addOnSuccessListener {
                val msg = if (aprobar) "Publicación aprobada y visible" else "Publicación rechazada"
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al actualizar: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun confirmarEliminacion(pub: Publicacion) {
        AlertDialog.Builder(this)
            .setTitle("Eliminar publicación activa")
            .setMessage("¿Seguro que deseas eliminar \"${pub.nombreTienda}\"? Desaparecerá del directorio y del mapa.")
            .setPositiveButton("Eliminar") { _, _ ->
                db.collection("publicaciones").document(pub.id)
                    .delete()
                    .addOnSuccessListener {
                        Toast.makeText(this, "Publicación eliminada", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Error al eliminar: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun alternarVerificacion(pub: Publicacion) {
        val nuevoEstadoVerificado = !pub.verificado
        db.collection("publicaciones").document(pub.id)
            .update("verificado", nuevoEstadoVerificado)
            .addOnSuccessListener {
                val msg = if (nuevoEstadoVerificado) {
                    "Vendedor verificado con insignia ✓"
                } else {
                    "Verificación removida"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
    }

    private fun alternarAnclado(pub: Publicacion) {
        val nuevoAnclado = !pub.anclada
        db.collection("publicaciones").document(pub.id)
            .update("anclada", nuevoAnclado)
            .addOnSuccessListener {
                val msg = if (nuevoAnclado) {
                    "Publicación fijada arriba del directorio"
                } else {
                    "Publicación desanclada"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al anclar: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun confirmarBaneoVendedor(pub: Publicacion) {
        if (pub.vendedorUid.isBlank()) {
            Toast.makeText(this, "Esta publicación no tiene UID de vendedor válido", Toast.LENGTH_SHORT).show()
            return
        }

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val etMotivo = EditText(this).apply {
            hint = "Motivo de suspensión (ej. Publicación engañosa)"
        }
        contenedor.addView(etMotivo)

        AlertDialog.Builder(this)
            .setTitle("Suspender cuenta del vendedor")
            .setMessage("Se bloqueará el acceso al dueño de \"${pub.nombreTienda}\" y se ocultarán sus publicaciones.")
            .setView(contenedor)
            .setPositiveButton("Suspender cuenta") { _, _ ->
                val motivo = etMotivo.text.toString().trim().ifEmpty {
                    "Incumplimiento de las normas de la comunidad UV."
                }
                ejecutarBaneoPorUid(pub.vendedorUid, motivo)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun ejecutarBaneoPorUid(uid: String, motivo: String) {
        db.collection("publicaciones")
            .whereEqualTo("vendedorUid", uid)
            .get()
            .addOnSuccessListener { docs ->
                val batch = db.batch()
                val userRef = db.collection("usuarios").document(uid)
                batch.update(
                    userRef,
                    mapOf(
                        "baneado" to true,
                        "motivoBaneo" to motivo
                    )
                )
                for (doc in docs) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "estado" to "RECHAZADA",
                            "activa" to false,
                            "anclada" to false
                        )
                    )
                }
                batch.commit()
                    .addOnSuccessListener {
                        Toast.makeText(this, "Cuenta suspendida y publicaciones retiradas", Toast.LENGTH_LONG).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Error al suspender: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
    }

    private fun mostrarDialogoAvisoGlobal() {
        db.collection("configuracion").document("aviso_global").get()
            .addOnSuccessListener { doc ->
                val tituloActual = doc.getString("titulo") ?: "Aviso de Moderación UV"
                val mensajeActual = doc.getString("mensaje") ?: ""
                val activoActual = doc.getBoolean("activo") ?: false

                val contenedor = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(56, 20, 56, 8)
                }

                val etTitulo = EditText(this).apply {
                    hint = "Título del aviso"
                    setText(tituloActual)
                }
                val etMensaje = EditText(this).apply {
                    hint = "Escribe el comunicado para todos los estudiantes..."
                    minLines = 3
                    setText(mensajeActual)
                }
                contenedor.addView(etTitulo)
                contenedor.addView(etMensaje)

                val estadoStr = if (activoActual) "Estado actual: ACTIVO" else "Estado actual: INACTIVO"

                AlertDialog.Builder(this)
                    .setTitle("Aviso emergente global")
                    .setMessage("$estadoStr\nSe mostrará una vez a cada usuario al abrir la app.")
                    .setView(contenedor)
                    .setPositiveButton("Publicar aviso") { _, _ ->
                        val titulo = etTitulo.text.toString().trim().ifEmpty { "Aviso de Moderación UV" }
                        val mensaje = etMensaje.text.toString().trim()
                        if (mensaje.isEmpty()) {
                            Toast.makeText(this, "Escribe un mensaje para publicar", Toast.LENGTH_SHORT).show()
                            return@setPositiveButton
                        }
                        val datos = mapOf(
                            "activo" to true,
                            "idAviso" to System.currentTimeMillis().toString(),
                            "titulo" to titulo,
                            "mensaje" to mensaje
                        )
                        db.collection("configuracion").document("aviso_global")
                            .set(datos)
                            .addOnSuccessListener {
                                Toast.makeText(this, "Aviso emergente publicado", Toast.LENGTH_SHORT).show()
                            }
                    }
                    .setNeutralButton("Desactivar aviso") { _, _ ->
                        db.collection("configuracion").document("aviso_global")
                            .set(mapOf("activo" to false))
                            .addOnSuccessListener {
                                Toast.makeText(this, "Aviso emergente desactivado", Toast.LENGTH_SHORT).show()
                            }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
    }

    private fun mostrarDialogoCuentasBaneadas() {
        db.collection("usuarios")
            .whereEqualTo("baneado", true)
            .get()
            .addOnSuccessListener { docs ->
                val listaBaneados = docs.documents
                val opciones = listaBaneados.map { d ->
                    val mat = d.getString("matricula") ?: d.id
                    val mot = d.getString("motivoBaneo") ?: "Sin motivo"
                    "$mat • $mot (toca para reactivar)"
                }.toTypedArray()

                val builder = AlertDialog.Builder(this)
                    .setTitle("Cuentas suspendidas (${listaBaneados.size})")
                    .setNeutralButton("Banear por matrícula") { _, _ ->
                        mostrarDialogoBanearPorMatricula()
                    }
                    .setNegativeButton("Cerrar", null)

                if (opciones.isEmpty()) {
                    builder.setMessage("No hay cuentas suspendidas actualmente.")
                } else {
                    builder.setItems(opciones) { _, which ->
                        val seleccionado = listaBaneados[which]
                        val mat = seleccionado.getString("matricula") ?: seleccionado.id
                        AlertDialog.Builder(this)
                            .setTitle("Reactivar cuenta $mat")
                            .setMessage("¿Deseas levantar la suspensión de este estudiante?")
                            .setPositiveButton("Reactivar") { _, _ ->
                                seleccionado.reference.update(
                                    mapOf(
                                        "baneado" to false,
                                        "motivoBaneo" to ""
                                    )
                                ).addOnSuccessListener {
                                    Toast.makeText(this, "Cuenta $mat reactivada", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .setNegativeButton("Cancelar", null)
                            .show()
                    }
                }
                builder.show()
            }
    }

    private fun mostrarDialogoBanearPorMatricula() {
        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val etMatricula = EditText(this).apply {
            hint = "Matrícula (ej. S24001699)"
        }
        val etMotivo = EditText(this).apply {
            hint = "Motivo de suspensión"
        }
        contenedor.addView(etMatricula)
        contenedor.addView(etMotivo)

        AlertDialog.Builder(this)
            .setTitle("Suspender cuenta por matrícula")
            .setView(contenedor)
            .setPositiveButton("Suspender") { _, _ ->
                val mat = etMatricula.text.toString().trim().uppercase(Locale.getDefault())
                if (mat.isEmpty()) return@setPositiveButton
                val motivo = etMotivo.text.toString().trim().ifEmpty {
                    "Incumplimiento de las normas de la comunidad UV."
                }
                db.collection("usuarios")
                    .whereEqualTo("matricula", mat)
                    .get()
                    .addOnSuccessListener { docs ->
                        if (docs.isEmpty) {
                            Toast.makeText(this, "No se encontró un usuario registrado con $mat", Toast.LENGTH_SHORT).show()
                        } else {
                            ejecutarBaneoPorUid(docs.first().id, motivo)
                        }
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
    }
}