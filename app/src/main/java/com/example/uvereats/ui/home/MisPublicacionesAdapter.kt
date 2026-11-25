package com.example.uvereats.ui.home

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.databinding.ItemMiPublicacionBinding
import com.example.uvereats.model.Publicacion

class MisPublicacionesAdapter(
    private var lista: List<Publicacion>,
    private val onEditar: (Publicacion) -> Unit
) : RecyclerView.Adapter<MisPublicacionesAdapter.ViewHolder>() {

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

        b.tvMiNombre.text = pub.nombreTienda
        b.tvMiPrecio.text = "${pub.productos.size} productos • ${pub.horaApertura} - ${pub.horaCierre}"
        b.tvMiDescripcion.text = pub.descripcion.ifEmpty { "Sin descripción" }

        when (pub.estado) {
            "APROBADA" -> {
                b.tvMiEstado.text = "Aprobada"
                b.tvMiEstado.setBackgroundColor(Color.parseColor("#DCFCE7"))
                b.tvMiEstado.setTextColor(Color.parseColor("#166534"))
            }
            "RECHAZADA" -> {
                b.tvMiEstado.text = "Rechazada"
                b.tvMiEstado.setBackgroundColor(Color.parseColor("#FEE2E2"))
                b.tvMiEstado.setTextColor(Color.parseColor("#991B1B"))
            }
            else -> {
                b.tvMiEstado.text = "En revisión"
                b.tvMiEstado.setBackgroundColor(Color.parseColor("#FEF3C7"))
                b.tvMiEstado.setTextColor(Color.parseColor("#92400E"))
            }
        }

        b.btnEditarPublicacion.setOnClickListener { onEditar(pub) }
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>) {
        lista = nuevaLista
        notifyDataSetChanged()
    }
}