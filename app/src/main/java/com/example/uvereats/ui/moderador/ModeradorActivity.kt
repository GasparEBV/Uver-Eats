package com.example.uvereats.ui.moderador

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.databinding.ActivityModeradorBinding
import com.example.uvereats.model.Publicacion
import com.google.android.material.tabs.TabLayout
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding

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
            onAlternarVerificado = { pub -> alternarVerificacion(pub) }
        )

        binding.rvPendientes.layoutManager = LinearLayoutManager(this)
        binding.rvPendientes.adapter = adapter

        binding.tabLayoutModerador.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                val verActivas = tab?.position == 1
                escucharPublicaciones(verActivas)
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        // Cargar pendientes por defecto al abrir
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

                val lista = snapshots?.toObjects(Publicacion::class.java) ?: emptyList()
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
        val cambios = mapOf(
            "estado" to nuevoEstado,
            "activa" to aprobar
        )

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

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
    }
}