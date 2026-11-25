package com.example.uvereats.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.R
import com.example.uvereats.databinding.ItemPublicacionDirectorioBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.ImageUtils
import com.example.uvereats.utils.WhatsAppHelper

class DirectorioAdapter(
    private var lista: List<Publicacion>
) : RecyclerView.Adapter<DirectorioAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemPublicacionDirectorioBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemPublicacionDirectorioBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val pub = lista[position]
        val b = holder.binding
        val context = b.root.context

        b.tvDirProducto.text = pub.nombreProducto
        b.tvDirPrecio.text = "$${String.format("%.2f", pub.precio)} MXN"
        b.tvDirDescripcion.text = pub.descripcion.ifEmpty { "Disponible en el campus" }

        // Foto de perfil
        val bmpPerfil = ImageUtils.base64ToBitmap(pub.fotoPerfilBase64)
        if (bmpPerfil != null) {
            b.ivDirPerfil.setImageBitmap(bmpPerfil)
        } else {
            b.ivDirPerfil.setImageResource(android.R.drawable.ic_menu_myplaces)
        }

        // Foto del lugar de venta
        val bmpUbicacion = ImageUtils.base64ToBitmap(pub.fotoUbicacionBase64)
        if (bmpUbicacion != null) {
            b.tvLabelDirUbicacion.visibility = View.VISIBLE
            b.ivDirUbicacion.visibility = View.VISIBLE
            b.ivDirUbicacion.setImageBitmap(bmpUbicacion)
        } else {
            b.tvLabelDirUbicacion.visibility = View.GONE
            b.ivDirUbicacion.visibility = View.GONE
        }

        // Galería de fotos del producto
        b.layoutDirFotosProductos.removeAllViews()
        if (pub.fotosProductosBase64.isNotEmpty()) {
            b.tvLabelDirProductos.visibility = View.VISIBLE
            b.scrollDirProductos.visibility = View.VISIBLE

            for (fotoBase64 in pub.fotosProductosBase64) {
                val bmp = ImageUtils.base64ToBitmap(fotoBase64) ?: continue
                val img = ImageView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(240, 240).apply {
                        marginEnd = 12
                    }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(bmp)
                }
                b.layoutDirFotosProductos.addView(img)
            }
        } else {
            b.tvLabelDirProductos.visibility = View.GONE
            b.scrollDirProductos.visibility = View.GONE
        }

        // Redirección directa a WhatsApp
        b.btnDirWhatsapp.setOnClickListener {
            WhatsAppHelper.abrirChat(context, pub.whatsapp, pub.nombreProducto)
        }
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>) {
        lista = nuevaLista
        notifyDataSetChanged()
    }
}