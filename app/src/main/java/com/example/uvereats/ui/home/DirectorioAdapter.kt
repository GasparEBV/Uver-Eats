package com.example.uvereats.ui.home

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RatingBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.databinding.ItemProductoPublicoBinding
import com.example.uvereats.databinding.ItemPublicacionDirectorioBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.HorarioUtils
import com.example.uvereats.utils.ImageUtils
import com.example.uvereats.utils.ImageZoomDialog
import com.example.uvereats.utils.WhatsAppHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class DirectorioAdapter(
    private var lista: List<Publicacion>,
    private val onVerEnMapa: ((Publicacion) -> Unit)? = null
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

        b.tvDirTienda.text = pub.nombreTienda
        b.tvDirVerificado.visibility = if (pub.verificado) View.VISIBLE else View.GONE
        b.tvDirHorarioTexto.text = "Horario: ${pub.horaApertura} - ${pub.horaCierre}"
        b.tvDirModalidad.text = HorarioUtils.textoModalidad(pub.modalidadEntrega)
        b.tvDirDescripcion.text = pub.descripcion.ifEmpty { "Disponible en el campus" }

        // Estado Abierto / Cerrado automático
        val abierto = HorarioUtils.estaAbierto(pub.horaApertura, pub.horaCierre)
        if (abierto) {
            b.tvDirEstadoHorario.text = "Abierto"
            b.tvDirEstadoHorario.setBackgroundColor(Color.parseColor("#DCFCE7"))
            b.tvDirEstadoHorario.setTextColor(Color.parseColor("#166534"))
        } else {
            b.tvDirEstadoHorario.text = "Cerrado"
            b.tvDirEstadoHorario.setBackgroundColor(Color.parseColor("#FEE2E2"))
            b.tvDirEstadoHorario.setTextColor(Color.parseColor("#991B1B"))
        }

        // Promedio de estrellas
        val promedio = pub.calcularPromedioEstrellas()
        val total = pub.calificaciones.size
        b.tvDirCalificacion.text = if (total > 0) {
            String.format(Locale.getDefault(), "★ %.1f (%d)", promedio, total)
        } else {
            "★ Nuevo"
        }

        b.btnDirCalificar.setOnClickListener {
            mostrarDialogoCalificacion(context, pub)
        }

        // Foto de perfil + zoom
        val bmpPerfil = ImageUtils.base64ToBitmap(pub.fotoPerfilBase64)
        if (bmpPerfil != null) {
            b.ivDirPerfil.setImageBitmap(bmpPerfil)
            b.ivDirPerfil.setOnClickListener { ImageZoomDialog.mostrar(context, bmpPerfil) }
        } else {
            b.ivDirPerfil.setImageResource(android.R.drawable.ic_menu_myplaces)
            b.ivDirPerfil.setOnClickListener(null)
        }

        // Foto de ubicación + zoom
        val bmpUbicacion = ImageUtils.base64ToBitmap(pub.fotoUbicacionBase64)
        if (bmpUbicacion != null) {
            b.tvLabelDirUbicacion.visibility = View.VISIBLE
            b.ivDirUbicacion.visibility = View.VISIBLE
            b.ivDirUbicacion.setImageBitmap(bmpUbicacion)
            b.ivDirUbicacion.setOnClickListener { ImageZoomDialog.mostrar(context, bmpUbicacion) }
        } else {
            b.tvLabelDirUbicacion.visibility = View.GONE
            b.ivDirUbicacion.visibility = View.GONE
        }

        // Lista de productos + categoría + descuento + zoom + pedido directo
        b.contenedorDirProductos.removeAllViews()
        val inflater = LayoutInflater.from(context)
        for (prod in pub.productos) {
            val prodBinding = ItemProductoPublicoBinding.inflate(inflater, b.contenedorDirProductos, false)
            prodBinding.tvProdPubNombre.text = prod.nombre
            prodBinding.tvProdPubCategoria.text = prod.categoria.ifEmpty { "Comida" }
            prodBinding.tvProdPubDetalles.text = prod.detalles.ifEmpty { "Sin detalles adicionales" }

            prodBinding.tvProdPubPrecio.text = String.format(Locale.getDefault(), "$%.2f", prod.precio)
            if (prod.precioAnterior > prod.precio && prod.precioAnterior > 0.0) {
                prodBinding.tvProdPubPrecioAnterior.visibility = View.VISIBLE
                prodBinding.tvProdPubPrecioAnterior.text =
                    String.format(Locale.getDefault(), "$%.2f", prod.precioAnterior)
                prodBinding.tvProdPubPrecioAnterior.paintFlags =
                    prodBinding.tvProdPubPrecioAnterior.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                prodBinding.tvProdPubPrecio.setTextColor(Color.parseColor("#16A34A"))
            } else {
                prodBinding.tvProdPubPrecioAnterior.visibility = View.GONE
                prodBinding.tvProdPubPrecio.setTextColor(Color.parseColor("#153E75"))
            }

            val bmpProd = ImageUtils.base64ToBitmap(prod.imagenBase64)
            if (bmpProd != null) {
                prodBinding.ivProdPubImagen.setImageBitmap(bmpProd)
                prodBinding.ivProdPubImagen.setOnClickListener {
                    ImageZoomDialog.mostrar(context, bmpProd)
                }
            }

            prodBinding.root.setOnClickListener {
                val etiquetaProducto = String.format(Locale.getDefault(), "%s ($%.2f)", prod.nombre, prod.precio)
                WhatsAppHelper.abrirChat(context, pub.whatsapp, pub.nombreTienda, etiquetaProducto)
            }

            b.contenedorDirProductos.addView(prodBinding.root)
        }

        // Botón para ubicar al vendedor en la pestaña Mapa
        if (pub.latitud != 0.0 && pub.longitud != 0.0) {
            b.btnDirVerMapa.visibility = View.VISIBLE
            b.btnDirVerMapa.setOnClickListener {
                onVerEnMapa?.invoke(pub)
            }
        } else {
            b.btnDirVerMapa.visibility = View.GONE
        }

        b.btnDirWhatsapp.setOnClickListener {
            mostrarSelectorProductoWhatsApp(context, pub)
        }

        if (pub.anclada) {
            b.root.strokeColor = Color.parseColor("#D97706")
            b.root.strokeWidth = 4
            b.tvDirVerificado.visibility = View.VISIBLE
            b.tvDirVerificado.text = if (pub.verificado) {
                "📌 Anclado • ✓ Vendedor Verificado"
            } else {
                "📌 Comunicado Fijado • Moderación UV"
            }
            b.tvDirVerificado.setTextColor(Color.parseColor("#B45309"))
        } else {
            b.root.strokeWidth = 0
            b.tvDirVerificado.visibility = if (pub.verificado) View.VISIBLE else View.GONE
            b.tvDirVerificado.text = "✓ Vendedor Verificado"
            b.tvDirVerificado.setTextColor(Color.parseColor("#0284C7"))
        }
    }

    private fun mostrarSelectorProductoWhatsApp(context: Context, pub: Publicacion) {
        if (pub.productos.isEmpty()) {
            WhatsAppHelper.abrirChat(context, pub.whatsapp, pub.nombreTienda, null)
            return
        }

        val opciones = pub.productos.map { prod ->
            String.format(Locale.getDefault(), "%s ($%.2f)", prod.nombre, prod.precio)
        }.toMutableList()
        opciones.add("Consulta general sobre la tienda")

        AlertDialog.Builder(context)
            .setTitle("¿Qué producto te interesa?")
            .setItems(opciones.toTypedArray()) { _, which ->
                val productoElegido = if (which < pub.productos.size) opciones[which] else null
                WhatsAppHelper.abrirChat(context, pub.whatsapp, pub.nombreTienda, productoElegido)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun mostrarDialogoCalificacion(context: Context, pub: Publicacion) {
        val uidActual = FirebaseAuth.getInstance().currentUser?.uid ?: return

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 36, 48, 16)
        }

        val ratingBar = RatingBar(context).apply {
            numStars = 5
            stepSize = 1.0f
            rating = pub.calificaciones[uidActual]?.toFloat() ?: 5.0f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        layout.addView(ratingBar)

        AlertDialog.Builder(context)
            .setTitle("Calificar a ${pub.nombreTienda}")
            .setMessage("Selecciona de 1 a 5 estrellas:")
            .setView(layout)
            .setPositiveButton("Enviar") { _, _ ->
                val estrellas = ratingBar.rating.toDouble().coerceIn(1.0, 5.0)
                FirebaseFirestore.getInstance()
                    .collection("publicaciones")
                    .document(pub.id)
                    .update("calificaciones.$uidActual", estrellas)
                    .addOnSuccessListener {
                        Toast.makeText(context, "Calificación guardada (${estrellas.toInt()} ★)", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>) {
        lista = nuevaLista
        notifyDataSetChanged()
    }
}