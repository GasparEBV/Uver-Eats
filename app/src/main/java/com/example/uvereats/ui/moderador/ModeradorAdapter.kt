package com.example.uvereats.ui.moderador

import android.graphics.Color
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.databinding.ItemProductoPublicoBinding
import com.example.uvereats.databinding.ItemPublicacionModeradorBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.HorarioUtils
import com.example.uvereats.utils.ImageUtils
import java.util.Locale

class ModeradorAdapter(
    private var lista: List<Publicacion>,
    private val onAprobar: (Publicacion) -> Unit,
    private val onRechazar: (Publicacion) -> Unit,
    private val onEliminar: (Publicacion) -> Unit,
    private val onAlternarVerificado: (Publicacion) -> Unit,
    private val onAlternarAnclado: (Publicacion) -> Unit,
    private val onBanearVendedor: (Publicacion) -> Unit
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

        b.tvItemNombre.text = if (pub.editada) {
            "${pub.nombreTienda} (Editada)"
        } else {
            pub.nombreTienda
        }

        b.tvItemAncladaBadge.visibility = if (pub.anclada) View.VISIBLE else View.GONE
        b.tvItemVerificadoBadge.visibility = if (pub.verificado) View.VISIBLE else View.GONE
        b.tvItemHorarioModalidad.text =
            "${HorarioUtils.textoHorario(pub)} • ${HorarioUtils.textoModalidad(pub.modalidadEntrega)}"
        b.tvItemDescripcion.text = pub.descripcion.ifEmpty { "Sin descripción" }
        b.tvItemWhatsapp.text = if (pub.whatsapp.isNotBlank()) {
            "WhatsApp: ${pub.whatsapp}"
        } else {
            "WhatsApp: No proporcionado"
        }
        b.tvItemCoordenadas.text = "GPS: ${pub.latitud}, ${pub.longitud}"

        ImageUtils.cargarImagen(
            imageView = b.ivItemPerfil,
            url = pub.fotoPerfilUrl,
            base64Fallback = pub.fotoPerfilBase64,
            placeholderRes = android.R.drawable.ic_menu_myplaces,
            habilitarZoom = true
        )

        val tieneFotoUbicacion = pub.fotoUbicacionUrl.isNotBlank() || pub.fotoUbicacionBase64.isNotBlank()
        if (tieneFotoUbicacion) {
            b.ivItemUbicacion.visibility = View.VISIBLE
            ImageUtils.cargarImagen(
                imageView = b.ivItemUbicacion,
                url = pub.fotoUbicacionUrl,
                base64Fallback = pub.fotoUbicacionBase64,
                placeholderRes = android.R.drawable.ic_menu_mapmode,
                habilitarZoom = true
            )
        } else {
            b.ivItemUbicacion.visibility = View.GONE
        }

        b.contenedorProductosMod.removeAllViews()
        val inflater = LayoutInflater.from(context)
        for (prod in pub.productos) {
            val prodB = ItemProductoPublicoBinding.inflate(inflater, b.contenedorProductosMod, false)
            prodB.btnProdPubWhatsapp.visibility = View.GONE
            prodB.tvProdPubNombre.text = prod.nombre
            prodB.tvProdPubCategoria.text = prod.categoria.ifEmpty { "Comida" }
            prodB.tvProdPubPrecio.text = String.format(Locale.getDefault(), "$%.2f", prod.precio)

            if (prod.precioAnterior > prod.precio && prod.precioAnterior > 0.0) {
                prodB.tvProdPubPrecioAnterior.visibility = View.VISIBLE
                prodB.tvProdPubPrecioAnterior.text =
                    String.format(Locale.getDefault(), "$%.2f", prod.precioAnterior)
                prodB.tvProdPubPrecioAnterior.paintFlags =
                    prodB.tvProdPubPrecioAnterior.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                prodB.tvProdPubPrecio.setTextColor(Color.parseColor("#16A34A"))
            } else {
                prodB.tvProdPubPrecioAnterior.visibility = View.GONE
            }

            prodB.tvProdPubDetalles.text = prod.detalles.ifEmpty { "Sin detalles adicionales" }
            ImageUtils.cargarImagen(
                imageView = prodB.ivProdPubImagen,
                url = prod.imagenUrl,
                base64Fallback = prod.imagenBase64,
                placeholderRes = android.R.drawable.ic_menu_gallery,
                habilitarZoom = true
            )
            b.contenedorProductosMod.addView(prodB.root)
        }

        b.btnVerificarVendedor.text = if (pub.verificado) {
            "Quitar verificación"
        } else {
            "Verificar vendedor"
        }
        b.btnVerificarVendedor.setOnClickListener { onAlternarVerificado(pub) }

        if (modoActivas) {
            b.btnAnclarPublicacion.visibility = View.VISIBLE
            b.btnAnclarPublicacion.text = if (pub.anclada) {
                "Desanclar publicación"
            } else {
                "Anclar arriba del directorio"
            }
            b.btnAnclarPublicacion.setOnClickListener { onAlternarAnclado(pub) }

            b.btnAprobar.visibility = View.GONE
            b.btnRechazar.text = "Eliminar publicación"
            b.btnRechazar.setOnClickListener { onEliminar(pub) }
        } else {
            b.btnAnclarPublicacion.visibility = View.GONE
            b.btnAprobar.visibility = View.VISIBLE
            b.btnRechazar.text = "Rechazar"
            b.btnAprobar.setOnClickListener { onAprobar(pub) }
            b.btnRechazar.setOnClickListener { onRechazar(pub) }
        }

        b.btnBanearUsuario.setOnClickListener { onBanearVendedor(pub) }
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>, activas: Boolean) {
        lista = nuevaLista
        modoActivas = activas
        notifyDataSetChanged()
    }
}