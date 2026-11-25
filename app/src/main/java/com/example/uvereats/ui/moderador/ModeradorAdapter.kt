package com.example.uvereats.ui.moderador

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.databinding.ItemPublicacionModeradorBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.ImageUtils

class ModeradorAdapter(
    private var lista: List<Publicacion>,
    private val onAprobar: (Publicacion) -> Unit,
    private val onRechazar: (Publicacion) -> Unit
) : RecyclerView.Adapter<ModeradorAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemPublicacionModeradorBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemPublicacionModeradorBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val pub = lista[position]
        val b = holder.binding

        b.tvItemNombre.text = pub.nombreProducto
        b.tvItemPrecio.text = "$${String.format("%.2f", pub.precio)} MXN"
        b.tvItemDescripcion.text = pub.descripcion.ifEmpty { "Sin descripción adicional" }
        b.tvItemWhatsapp.text = "WhatsApp: ${pub.whatsapp}"
        b.tvItemCoordenadas.text = "GPS: ${pub.latitud}, ${pub.longitud}"

        // Decodificar foto de perfil
        ImageUtils.base64ToBitmap(pub.fotoPerfilBase64)?.let {
            b.ivItemPerfil.setImageBitmap(it)
        }

        // Decodificar foto del lugar de venta
        ImageUtils.base64ToBitmap(pub.fotoUbicacionBase64)?.let {
            b.ivItemUbicacion.setImageBitmap(it)
        }

        // Decodificar galería de fotos del producto
        b.contenedorFotosProducto.removeAllViews()
        for (fotoBase64 in pub.fotosProductosBase64) {
            val bitmap = ImageUtils.base64ToBitmap(fotoBase64) ?: continue
            val img = ImageView(b.root.context).apply {
                layoutParams = LinearLayout.LayoutParams(240, 240).apply {
                    marginEnd = 12
                }
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(bitmap)
            }
            b.contenedorFotosProducto.addView(img)
        }

        b.btnAprobar.setOnClickListener { onAprobar(pub) }
        b.btnRechazar.setOnClickListener { onRechazar(pub) }
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>) {
        lista = nuevaLista
        notifyDataSetChanged()
    }
}