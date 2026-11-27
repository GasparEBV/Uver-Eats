package com.example.uvereats.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.R
import com.example.uvereats.databinding.ItemMiPublicacionBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.HorarioUtils
import com.google.firebase.firestore.FirebaseFirestore

class MisPublicacionesAdapter(
    private var lista: List<Publicacion>,
    private val onEditar: (Publicacion) -> Unit
) : RecyclerView.Adapter<MisPublicacionesAdapter.ViewHolder>() {

    private val db = FirebaseFirestore.getInstance()

    inner class ViewHolder(val binding: ItemMiPublicacionBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMiPublicacionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val pub = lista[position]
        val b = holder.binding
        val context = b.root.context

        b.tvMiNombre.text = pub.nombreTienda
        b.tvMiPrecio.text = "${pub.productos.size} productos • ${HorarioUtils.textoHorario(pub)}"
        b.tvMiDescripcion.text = pub.descripcion.ifEmpty { "Sin descripción" }

        when (pub.estado) {
            "APROBADA" -> {
                b.layoutControlVisibilidad.visibility = View.VISIBLE
                b.tvMiMotivoRechazo.visibility = View.GONE
                actualizarBadgeAprobada(b, pub.activa)

                b.switchActivaPublicacion.setOnCheckedChangeListener(null)
                b.switchActivaPublicacion.isChecked = pub.activa
                b.switchActivaPublicacion.text = if (pub.activa) {
                    "Visible en el directorio y mapa"
                } else {
                    "Pausada (oculta temporalmente)"
                }

                b.switchActivaPublicacion.setOnCheckedChangeListener { switchView, isChecked ->
                    switchView.isEnabled = false
                    db.collection("publicaciones").document(pub.id)
                        .update("activa", isChecked)
                        .addOnSuccessListener {
                            switchView.isEnabled = true
                            actualizarBadgeAprobada(b, isChecked)
                            b.switchActivaPublicacion.text = if (isChecked) {
                                "Visible en el directorio y mapa"
                            } else {
                                "Pausada (oculta temporalmente)"
                            }
                            val msg = if (isChecked) {
                                "Tienda reactivada en el directorio"
                            } else {
                                "Tienda pausada temporalmente"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener { e ->
                            switchView.isEnabled = true
                            switchView.setOnCheckedChangeListener(null)
                            switchView.isChecked = !isChecked
                            Toast.makeText(context, "No se pudo cambiar el estado: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                }
            }
            "RECHAZADA" -> {
                b.layoutControlVisibilidad.visibility = View.GONE
                b.switchActivaPublicacion.setOnCheckedChangeListener(null)
                b.tvMiEstado.text = "Rechazada"
                b.tvMiEstado.setBackgroundColor(ContextCompat.getColor(context, R.color.badge_cerrado_bg))
                b.tvMiEstado.setTextColor(ContextCompat.getColor(context, R.color.badge_cerrado_txt))

                val motivo = pub.motivoRechazo.ifBlank {
                    "No cumple con los requisitos de publicación. Edita los datos y vuelve a enviarla."
                }
                b.tvMiMotivoRechazo.visibility = View.VISIBLE
                b.tvMiMotivoRechazo.text = "Motivo de rechazo: $motivo"
            }
            else -> {
                b.layoutControlVisibilidad.visibility = View.GONE
                b.tvMiMotivoRechazo.visibility = View.GONE
                b.switchActivaPublicacion.setOnCheckedChangeListener(null)
                b.tvMiEstado.text = "En revisión"
                b.tvMiEstado.setBackgroundColor(ContextCompat.getColor(context, R.color.badge_pendiente_bg))
                b.tvMiEstado.setTextColor(ContextCompat.getColor(context, R.color.badge_pendiente_txt))
            }
        }

        b.btnEditarPublicacion.setOnClickListener { onEditar(pub) }

        b.btnEliminarMiPublicacion.setOnClickListener {
            AlertDialog.Builder(context)
                .setTitle("Eliminar publicación")
                .setMessage("¿Seguro que deseas eliminar \"${pub.nombreTienda}\"? Esta acción no se puede deshacer.")
                .setPositiveButton("Eliminar") { _, _ ->
                    db.collection("publicaciones").document(pub.id)
                        .delete()
                        .addOnSuccessListener {
                            Toast.makeText(context, "Publicación eliminada", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(context, "Error al eliminar: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun actualizarBadgeAprobada(b: ItemMiPublicacionBinding, activa: Boolean) {
        val context = b.root.context
        if (activa) {
            b.tvMiEstado.text = "Aprobada • Activa"
            b.tvMiEstado.setBackgroundColor(ContextCompat.getColor(context, R.color.badge_abierto_bg))
            b.tvMiEstado.setTextColor(ContextCompat.getColor(context, R.color.badge_abierto_txt))
        } else {
            b.tvMiEstado.text = "Aprobada • Pausada"
            b.tvMiEstado.setBackgroundColor(ContextCompat.getColor(context, R.color.badge_pausado_bg))
            b.tvMiEstado.setTextColor(ContextCompat.getColor(context, R.color.badge_pausado_txt))
        }
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>) {
        lista = nuevaLista
        notifyDataSetChanged()
    }
}