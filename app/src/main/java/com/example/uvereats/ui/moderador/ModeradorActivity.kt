package com.example.uvereats.ui.moderador

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.databinding.ActivityModeradorBinding
import com.example.uvereats.model.Publicacion
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class ModeradorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityModeradorBinding
    private val db = FirebaseFirestore.getInstance()
    private lateinit var adapter: ModeradorAdapter
    private var listenerRegistration: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityModeradorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = ModeradorAdapter(
            lista = emptyList(),
            onAprobar = { pub -> cambiarEstadoPublicacion(pub, aprobar = true) },
            onRechazar = { pub -> cambiarEstadoPublicacion(pub, aprobar = false) }
        )

        binding.rvPendientes.layoutManager = LinearLayoutManager(this)
        binding.rvPendientes.adapter = adapter

        escucharPublicacionesPendientes()
    }

    private fun escucharPublicacionesPendientes() {
        listenerRegistration = db.collection("publicaciones")
            .whereEqualTo("estado", "PENDIENTE")
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Toast.makeText(this, "Error al cargar: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                val pendientes = snapshots?.toObjects(Publicacion::class.java) ?: emptyList()
                adapter.actualizarLista(pendientes)

                binding.tvSubtituloModerador.text = "Publicaciones pendientes: ${pendientes.size}"
                binding.tvSinPendientes.visibility = if (pendientes.isEmpty()) View.VISIBLE else View.GONE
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

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
    }
}