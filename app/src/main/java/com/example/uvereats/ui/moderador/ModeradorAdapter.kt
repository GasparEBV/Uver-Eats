package com.example.uvereats.ui.moderador

import android.graphics.Color
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.R
import com.example.uvereats.databinding.ItemProductoPublicoBinding
import com.example.uvereats.databinding.ItemPublicacionModeradorBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.CampusZonas
import com.example.uvereats.utils.HorarioUtils
import com.example.uvereats.utils.ImageUtils
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class ModeradorAdapter(
    private var lista: List<Publicacion>,
    private val onAprobar: (Publicacion) -> Unit,
    private val onRechazar: (Publicacion) -> Unit,
    private val onEliminar: (Publicacion) -> Unit,
    private val onAlternarVerificado: (Publicacion) -> Unit,
    private val onAlternarAnclado: (Publicacion) -> Unit,
    private val onBanearVendedor: (Publicacion) -> Unit,
    private val onVerMapa: (Publicacion) -> Unit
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

        val tienePinFijo = pub.latitud != 0.0 && pub.longitud != 0.0
        val facultadesEntrega = CampusZonas.textoZonasLista(pub.zonasEntrega)

        if (tienePinFijo) {
            b.tvItemCoordenadas.visibility = View.VISIBLE
            b.tvItemCoordenadas.text = String.format(
                Locale.US,
                "GPS fijo: %.5f, %.5f",
                pub.latitud,
                pub.longitud
            )

            val zonaCercana = CampusZonas.ZONAS.minByOrNull { z ->
                distanciaMetros(pub.latitud, pub.longitud, z.centro.latitude, z.centro.longitude)
            }
            if (zonaCercana != null) {
                val dist = distanciaMetros(
                    pub.latitud,
                    pub.longitud,
                    zonaCercana.centro.latitude,
                    zonaCercana.centro.longitude
                )
                val extraEntrega = if (facultadesEntrega.isNotEmpty()) " • Entrega en: $facultadesEntrega" else ""
                if (dist <= zonaCercana.radioMetros + 40.0) {
                    b.tvItemEstadoZona.text = "✓ Dentro de ${zonaCercana.nombre}$extraEntrega"
                    b.tvItemEstadoZona.setTextColor(ContextCompat.getColor(context, R.color.texto_verificado))
                } else {
                    b.tvItemEstadoZona.text =
                        "⚠️ Fuera de facultades (a ${dist.toInt()} m de ${zonaCercana.nombreCorto})$extraEntrega"
                    b.tvItemEstadoZona.setTextColor(ContextCompat.getColor(context, R.color.texto_anclado))
                }
            }
        } else {
            b.tvItemCoordenadas.visibility = View.GONE
            if (facultadesEntrega.isNotEmpty()) {
                b.tvItemEstadoZona.text = "Punto de encuentro en: $facultadesEntrega"
                b.tvItemEstadoZona.setTextColor(ContextCompat.getColor(context, R.color.texto_verificado))
            } else {
                b.tvItemEstadoZona.text = "⚠️ Sin coordenadas ni facultad asignada"
                b.tvItemEstadoZona.setTextColor(ContextCompat.getColor(context, R.color.texto_peligro))
            }
        }

        if (tienePinFijo || pub.zonasEntrega.isNotEmpty()) {
            b.btnVerUbicacionMapa.visibility = View.VISIBLE
            b.btnVerUbicacionMapa.setOnClickListener { onVerMapa(pub) }
        } else {
            b.btnVerUbicacionMapa.visibility = View.GONE
        }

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

    private fun distanciaMetros(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>, activas: Boolean) {
        lista = nuevaLista
        modoActivas = activas
        notifyDataSetChanged()
    }
}