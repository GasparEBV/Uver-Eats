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
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.uvereats.R
import com.example.uvereats.databinding.ItemProductoPublicoBinding
import com.example.uvereats.databinding.ItemPublicacionDirectorioBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.CampusZonas
import com.example.uvereats.utils.HorarioUtils
import com.example.uvereats.utils.ImageUtils
import com.example.uvereats.utils.WhatsAppHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class DirectorioAdapter(
    private var lista: List<Publicacion>,
    private val onVerEnMapa: ((Publicacion) -> Unit)? = null,
    private val onCalificacionGuardada: (() -> Unit)? = null
) : RecyclerView.Adapter<DirectorioAdapter.ViewHolder>() {

    private val tarjetasExpandidas = mutableSetOf<String>()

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
        b.tvDirHorarioTexto.text = HorarioUtils.textoHorario(pub)

        val facultadesEntrega = CampusZonas.textoZonasLista(pub.zonasEntrega)
        val zonaFijaTexto = CampusZonas.textoZona(pub.zonaCampus)
        val modalidadTexto = HorarioUtils.textoModalidad(pub.modalidadEntrega)

        b.tvDirModalidad.text = when {
            facultadesEntrega.isNotEmpty() -> "$modalidadTexto • $facultadesEntrega"
            zonaFijaTexto.isNotEmpty() -> "$zonaFijaTexto • $modalidadTexto"
            else -> modalidadTexto
        }

        b.tvDirDescripcion.text = pub.descripcion.ifEmpty {
            context.getString(R.string.dir_disponible_campus)
        }

        val sufijoEditada = if (pub.editada) context.getString(R.string.sufijo_editada) else ""

        if (pub.anclada) {
            b.root.strokeColor = Color.parseColor("#D97706")
            b.root.strokeWidth = 4
            b.tvDirVerificado.visibility = View.VISIBLE
            b.tvDirVerificado.text = if (pub.verificado) {
                context.getString(R.string.badge_anclado_verificado, sufijoEditada)
            } else {
                context.getString(R.string.badge_comunicado_fijado, sufijoEditada)
            }
            b.tvDirVerificado.setTextColor(ContextCompat.getColor(context, R.color.texto_anclado))
        } else {
            b.root.strokeWidth = 0
            when {
                pub.verificado -> {
                    b.tvDirVerificado.visibility = View.VISIBLE
                    b.tvDirVerificado.text = context.getString(R.string.badge_verificado_editada, sufijoEditada)
                    b.tvDirVerificado.setTextColor(ContextCompat.getColor(context, R.color.texto_verificado))
                }
                pub.editada -> {
                    b.tvDirVerificado.visibility = View.VISIBLE
                    b.tvDirVerificado.text = context.getString(R.string.badge_pub_editada)
                    b.tvDirVerificado.setTextColor(ContextCompat.getColor(context, R.color.texto_secundario))
                }
                else -> {
                    b.tvDirVerificado.visibility = View.GONE
                }
            }
        }

        val abierto = HorarioUtils.estaAbierto(pub)
        if (abierto) {
            b.tvDirEstadoHorario.text = context.getString(R.string.estado_abierto)
            b.tvDirEstadoHorario.setBackgroundColor(ContextCompat.getColor(context, R.color.badge_abierto_bg))
            b.tvDirEstadoHorario.setTextColor(ContextCompat.getColor(context, R.color.badge_abierto_txt))
        } else {
            b.tvDirEstadoHorario.text = context.getString(R.string.estado_cerrado)
            b.tvDirEstadoHorario.setBackgroundColor(ContextCompat.getColor(context, R.color.badge_cerrado_bg))
            b.tvDirEstadoHorario.setTextColor(ContextCompat.getColor(context, R.color.badge_cerrado_txt))
        }

        val promedio = pub.calcularPromedioEstrellas()
        val total = pub.calificaciones.size
        b.tvDirCalificacion.text = if (total > 0) {
            String.format(Locale.getDefault(), "%.1f / 5 (%d)", promedio, total)
        } else {
            context.getString(R.string.calif_nuevo)
        }

        b.btnDirCalificar.setOnClickListener {
            mostrarDialogoCalificacion(context, pub)
        }

        ImageUtils.cargarImagen(
            imageView = b.ivDirPerfil,
            url = pub.fotoPerfilUrl,
            base64Fallback = pub.fotoPerfilBase64,
            placeholderRes = android.R.drawable.ic_menu_myplaces,
            habilitarZoom = true
        )

        val estaExpandida = tarjetasExpandidas.contains(pub.id)
        actualizarEstadoExpansion(b, pub, estaExpandida)

        b.btnDirExpandir.setOnClickListener {
            val nuevoEstado = !tarjetasExpandidas.contains(pub.id)
            if (nuevoEstado) {
                tarjetasExpandidas.add(pub.id)
            } else {
                tarjetasExpandidas.remove(pub.id)
            }
            actualizarEstadoExpansion(b, pub, nuevoEstado)
        }

        val tieneUbicacionEnMapa = (pub.latitud != 0.0 && pub.longitud != 0.0) || pub.zonasEntrega.isNotEmpty()
        if (tieneUbicacionEnMapa) {
            b.btnDirVerMapa.visibility = View.VISIBLE
            b.btnDirVerMapa.setOnClickListener {
                onVerEnMapa?.invoke(pub)
            }
        } else {
            b.btnDirVerMapa.visibility = View.GONE
        }

        if (pub.whatsapp.isNotBlank()) {
            b.btnDirWhatsapp.visibility = View.VISIBLE
            b.btnDirWhatsapp.setOnClickListener {
                mostrarSelectorProductoWhatsApp(context, pub)
            }
        } else {
            b.btnDirWhatsapp.visibility = View.GONE
        }

        b.btnDirReportar.setOnClickListener {
            mostrarDialogoReporte(context, pub)
        }
    }

    private fun actualizarEstadoExpansion(
        b: ItemPublicacionDirectorioBinding,
        pub: Publicacion,
        expandida: Boolean
    ) {
        val context = b.root.context
        val totalProds = pub.productos.size
        if (!expandida) {
            b.layoutDirExpandible.visibility = View.GONE
            b.btnDirExpandir.text = context.getString(R.string.btn_expandir_pub, totalProds)
            return
        }

        b.layoutDirExpandible.visibility = View.VISIBLE
        b.btnDirExpandir.text = context.getString(R.string.btn_ocultar_detalles)

        val tieneFotoUbicacion = pub.fotoUbicacionUrl.isNotBlank() || pub.fotoUbicacionBase64.isNotBlank()
        if (tieneFotoUbicacion) {
            b.tvLabelDirUbicacion.visibility = View.VISIBLE
            b.ivDirUbicacion.visibility = View.VISIBLE
            ImageUtils.cargarImagen(
                imageView = b.ivDirUbicacion,
                url = pub.fotoUbicacionUrl,
                base64Fallback = pub.fotoUbicacionBase64,
                placeholderRes = android.R.drawable.ic_menu_mapmode,
                habilitarZoom = true
            )
        } else {
            b.tvLabelDirUbicacion.visibility = View.GONE
            b.ivDirUbicacion.visibility = View.GONE
        }

        val tieneWhatsapp = pub.whatsapp.isNotBlank()
        b.contenedorDirProductos.removeAllViews()
        val inflater = LayoutInflater.from(context)

        for (prod in pub.productos) {
            val prodBinding = ItemProductoPublicoBinding.inflate(inflater, b.contenedorDirProductos, false)
            prodBinding.tvProdPubNombre.text = prod.nombre
            prodBinding.tvProdPubCategoria.text = prod.categoria.ifEmpty { "Comida" }
            prodBinding.tvProdPubDetalles.text = prod.detalles.ifEmpty {
                context.getString(R.string.prod_sin_detalles)
            }

            prodBinding.tvProdPubPrecio.text = String.format(Locale.getDefault(), "$%.2f", prod.precio)
            if (prod.precioAnterior > prod.precio && prod.precioAnterior > 0.0) {
                prodBinding.tvProdPubPrecioAnterior.visibility = View.VISIBLE
                prodBinding.tvProdPubPrecioAnterior.text =
                    String.format(Locale.getDefault(), "$%.2f", prod.precioAnterior)
                prodBinding.tvProdPubPrecioAnterior.paintFlags =
                    prodBinding.tvProdPubPrecioAnterior.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                prodBinding.tvProdPubPrecio.setTextColor(ContextCompat.getColor(context, R.color.precio_oferta))
            } else {
                prodBinding.tvProdPubPrecioAnterior.visibility = View.GONE
                prodBinding.tvProdPubPrecio.setTextColor(ContextCompat.getColor(context, R.color.texto_marca))
            }

            ImageUtils.cargarImagen(
                imageView = prodBinding.ivProdPubImagen,
                url = prod.imagenUrl,
                base64Fallback = prod.imagenBase64,
                placeholderRes = android.R.drawable.ic_menu_gallery,
                habilitarZoom = true
            )

            if (tieneWhatsapp) {
                prodBinding.btnProdPubWhatsapp.visibility = View.VISIBLE
                prodBinding.btnProdPubWhatsapp.setOnClickListener {
                    val etiquetaProducto = String.format(Locale.getDefault(), "%s ($%.2f)", prod.nombre, prod.precio)
                    WhatsAppHelper.abrirChat(context, pub.whatsapp, pub.nombreTienda, etiquetaProducto)
                }
            } else {
                prodBinding.btnProdPubWhatsapp.visibility = View.GONE
            }

            b.contenedorDirProductos.addView(prodBinding.root)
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
        opciones.add(context.getString(R.string.wa_consulta_general))

        AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.wa_dialogo_titulo))
            .setItems(opciones.toTypedArray()) { _, which ->
                val productoElegido = if (which < pub.productos.size) opciones[which] else null
                WhatsAppHelper.abrirChat(context, pub.whatsapp, pub.nombreTienda, productoElegido)
            }
            .setNegativeButton(context.getString(R.string.btn_cancelar), null)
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
            .setTitle(context.getString(R.string.calif_dialogo_titulo, pub.nombreTienda))
            .setMessage(context.getString(R.string.calif_dialogo_msg))
            .setView(layout)
            .setPositiveButton(context.getString(R.string.btn_enviar)) { _, _ ->
                val estrellas = ratingBar.rating.toDouble().coerceIn(1.0, 5.0)
                FirebaseFirestore.getInstance()
                    .collection("publicaciones")
                    .document(pub.id)
                    .update("calificaciones.$uidActual", estrellas)
                    .addOnSuccessListener {
                        Toast.makeText(
                            context,
                            context.getString(R.string.calif_guardada_toast, estrellas.toInt()),
                            Toast.LENGTH_SHORT
                        ).show()
                        onCalificacionGuardada?.invoke()
                    }
            }
            .setNegativeButton(context.getString(R.string.btn_cancelar), null)
            .show()
    }

    private fun mostrarDialogoReporte(context: Context, pub: Publicacion) {
        val userActual = FirebaseAuth.getInstance().currentUser ?: return
        val uidActual = userActual.uid
        val docIdReporte = "${pub.id}_$uidActual"
        val db = FirebaseFirestore.getInstance()

        db.collection("reportes").document(docIdReporte).get()
            .addOnSuccessListener { existente ->
                if (existente.exists()) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.rep_ya_enviado),
                        Toast.LENGTH_LONG
                    ).show()
                    return@addOnSuccessListener
                }

                val motivos = arrayOf(
                    context.getString(R.string.rep_motivo_1),
                    context.getString(R.string.rep_motivo_2),
                    context.getString(R.string.rep_motivo_3),
                    context.getString(R.string.rep_motivo_4)
                )
                var motivoSeleccionado = motivos[0]

                AlertDialog.Builder(context)
                    .setTitle(context.getString(R.string.rep_dialogo_titulo, pub.nombreTienda))
                    .setSingleChoiceItems(motivos, 0) { _, which ->
                        motivoSeleccionado = motivos[which]
                    }
                    .setPositiveButton(context.getString(R.string.btn_enviar_reporte)) { _, _ ->
                        val matriculaReportante = userActual.email
                            ?.substringAfter("z", "")
                            ?.substringBefore("@", "")
                            ?.uppercase(Locale.getDefault()) ?: uidActual

                        val reporte = hashMapOf(
                            "publicacionId" to pub.id,
                            "nombreTienda" to pub.nombreTienda,
                            "vendedorUid" to pub.vendedorUid,
                            "reportadoPorUid" to uidActual,
                            "reportadoPorMatricula" to matriculaReportante,
                            "motivo" to motivoSeleccionado.take(250),
                            "fecha" to System.currentTimeMillis(),
                            "revisado" to false
                        )
                        db.collection("reportes")
                            .document(docIdReporte)
                            .set(reporte)
                            .addOnSuccessListener {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.rep_enviado_ok),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            .addOnFailureListener {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.rep_enviado_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                    }
                    .setNegativeButton(context.getString(R.string.btn_cancelar), null)
                    .show()
            }
    }

    override fun getItemCount(): Int = lista.size

    fun actualizarLista(nuevaLista: List<Publicacion>) {
        lista = nuevaLista
        notifyDataSetChanged()
    }
}