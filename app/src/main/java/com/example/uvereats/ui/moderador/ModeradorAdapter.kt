package com.example.uvereats.ui.moderador

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.databinding.ItemProductoPublicoBinding
import com.example.uvereats.databinding.ItemPublicacionModeradorBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.HorarioUtils
import com.example.uvereats.utils.ImageUtils
import com.example.uvereats.utils.ImageZoomDialog
import java.util.Locale

class ModeradorAdapter(
    private var lista: List<Publicacion>,
    private val onAprobar: (Publicacion) -> Unit,
    private val onRechazar: (Publicacion) -> Unit,
    private val onEliminar: (Publicacion) -> Unit,
    private val onAlternarVerificado: (Publicacion) -> Unit
) : RecyclerView.Adapter<ModeradorAdapter.ViewHolder>() {

    private var modoActivas = false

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
        val context = b.root.context

        b.tvItemNombre.text = pub.nombreTienda
        b.tvItemVerificadoBadge.visibility = if (pub.verificado) View.VISIBLE else View.GONE
        b.tvItemHorarioModalidad.text = "${pub.horaApertura} - ${pub.horaCierre} • ${HorarioUtils.textoModalidad(pub.modalidadEntrega)}"
        b.tvItemDescripcion.text = pub.descripcion.ifEmpty { "Sin descripción" }
        b.tvItemWhatsapp.text = "WhatsApp: ${pub.whatsapp}"
        b.tvItemCoordenadas.text = "GPS: ${pub.latitud}, ${pub.longitud}"

        val bmpPerfil = ImageUtils.base64ToBitmap(pub.fotoPerfilBase64)
        if (bmpPerfil != null) {
            b.ivItemPerfil.setImageBitmap(bmpPerfil)
            b.ivItemPerfil.setOnClickListener { ImageZoomDialog.mostrar(context, bmpPerfil) }
        }

        val bmpUbicacion = ImageUtils.base64ToBitmap(pub.fotoUbicacionBase64)
        if (bmpUbicacion != null) {
            b.ivItemUbicacion.setImageBitmap(bmpUbicacion)
            b.ivItemUbicacion.setOnClickListener { ImageZoomDialog.mostrar(context, bmpUbicacion) }
        }

        b.contenedorProductosMod.removeAllViews()
        val inflater = LayoutInflater.from(context)
        for (prod in pub.productos) {
            val prodB = ItemProductoPublicoBinding.inflate(inflater, b.contenedorProductosMod, false)
            prodB.tvProdPubNombre.text = prod.nombre
            prodB.tvProdPubPrecio.text = String.format(Locale.getDefault(), "$%.2f", prod.precio)
            prodB.tvProdPubDetalles.text = prod.detalles
            val bmpProd = ImageUtils.base64ToBitmap(prod.imagenBase64)
            if (bmpProd != null) {
                prodB.ivProdPubImagen.setImageBitmap(bmpProd)
                prodB.ivProdPubImagen.setOnClickListener { ImageZoomDialog.mostrar(context, bmpProd) }
            }
            b.contenedorProductosMod.addView(prodB.root)
        }

        b.btnVerificarVendedor.text = if (pub.verificado) {
            "Quitar verificación"
        } else {
            "✓ Verificar vendedor"
        }
        b.btnVerificarVendedor.setOnClickListener { onAlternarVerificado(pub) }

        if (modoActivas) {
            b.btnAprobar.visibility = View.GONE
            b.btnRechazar.text = "Eliminar publicación"
            b.btnRechazar.setOnClickListener { onEliminar(pub) }
        } else {
            b.btnAprobar.visibility = View.VISIBLE
            b.btnRechazar.text = "Rechazar"
            b.btnAprobar.setOnClickListener { onAprobar(pub) }
            b.btnRechazar.setOnClickListener { onRechazar(pub) }
        }
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>, activas: Boolean) {
        lista = nuevaLista
        modoActivas = activas
        notifyDataSetChanged()
    }
}