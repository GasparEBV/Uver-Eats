package com.example.uvereats.ui.moderador

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.core.widget.addTextChangedListener
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.databinding.ActivityModeradorBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.utils.CampusZonas
import com.google.android.material.tabs.TabLayout
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ModeradorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityModeradorBinding
    private val db = FirebaseFirestore.getInstance()
    private lateinit var adapter: ModeradorAdapter
    private var listenerRegistration: ListenerRegistration? = null

    private var listaCompletaTab: List<Publicacion> = emptyList()
    private var modoActivasActual = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityModeradorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configurarModoMantenimiento()

        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false

        val header = (binding.root as? ViewGroup)?.getChildAt(0) ?: binding.root
        val headerTopInicial = header.paddingTop
        val rootBottomInicial = binding.root.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            header.updatePadding(top = headerTopInicial + insets.top)
            view.updatePadding(bottom = rootBottomInicial + insets.bottom)
            windowInsets
        }

        adapter = ModeradorAdapter(
            lista = emptyList(),
            onAprobar = { pub -> aprobarPublicacion(pub) },
            onRechazar = { pub -> mostrarDialogoRechazo(pub) },
            onEliminar = { pub -> confirmarEliminacion(pub) },
            onAlternarVerificado = { pub -> alternarVerificacion(pub) },
            onAlternarAnclado = { pub -> alternarAnclado(pub) },
            onBanearVendedor = { pub -> confirmarBaneoVendedor(pub) },
            onVerMapa = { pub -> mostrarMapaRevision(pub) }
        )

        binding.rvPendientes.layoutManager = LinearLayoutManager(this)
        binding.rvPendientes.adapter = adapter

        binding.btnVerReportes.setOnClickListener { mostrarDialogoReportes() }
        binding.btnAvisoGlobal.setOnClickListener { mostrarDialogoAvisoGlobal() }
        binding.btnGestionarBaneos.setOnClickListener { mostrarDialogoCuentasBaneadas() }
        binding.btnRegresarModerador.setOnClickListener { finish() }

        binding.etBuscarModerador.addTextChangedListener { editable ->
            val texto = editable?.toString().orEmpty()
            binding.btnLimpiarBusquedaMod.visibility = if (texto.isNotEmpty()) View.VISIBLE else View.GONE
            aplicarFiltroBusqueda()
        }

        binding.btnLimpiarBusquedaMod.setOnClickListener {
            binding.etBuscarModerador.setText("")
        }

        binding.tabLayoutModerador.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                val verActivas = tab?.position == 1
                escucharPublicaciones(verActivas)
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        escucharPublicaciones(verActivas = false)
    }

    private fun mostrarMapaRevision(pub: Publicacion) {
        val tienePinFijo = pub.latitud != 0.0 && pub.longitud != 0.0
        val primeraZona = pub.zonasEntrega.firstOrNull()?.let { CampusZonas.obtenerPorId(it) }
        if (!tienePinFijo && primeraZona == null) {
            Toast.makeText(this, "Esta publicación no tiene ubicación registrada", Toast.LENGTH_SHORT).show()
            return
        }

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 20, 32, 8)
        }

        val infoTexto = when {
            tienePinFijo && pub.zonasEntrega.isNotEmpty() ->
                "Pin fijo + Entrega en: ${CampusZonas.textoZonasLista(pub.zonasEntrega)}"
            tienePinFijo ->
                String.format(Locale.US, "Coordenadas: %.5f, %.5f", pub.latitud, pub.longitud)
            else ->
                "Punto de encuentro en: ${CampusZonas.textoZonasLista(pub.zonasEntrega)}"
        }

        val tvDetalle = TextView(this).apply {
            text = infoTexto
            textSize = 13f
            setPadding(0, 0, 0, 12)
        }

        val esriStreetMap = object : OnlineTileSourceBase(
            "EsriWorldStreetMap",
            0,
            19,
            256,
            "",
            arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/")
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val zoom = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                return "$baseUrl$zoom/$y/$x"
            }
        }

        val centroInicial = if (tienePinFijo) {
            GeoPoint(pub.latitud, pub.longitud)
        } else {
            primeraZona!!.centro
        }

        val limitesVeracruzBoca = BoundingBox(19.2150, -96.0950, 19.1350, -96.1650)

        val mapView = MapView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.density * 340).toInt()
            )
            setTileSource(esriStreetMap)
            setMultiTouchControls(true)
            minZoomLevel = 14.0
            maxZoomLevel = 20.5
            setScrollableAreaLimitDouble(limitesVeracruzBoca)
            controller.setZoom(if (tienePinFijo) 18.5 else 17.5)
            controller.setCenter(centroInicial)
        }

        for (zona in CampusZonas.ZONAS) {
            val esZonaEntrega = pub.zonasEntrega.any { it.equals(zona.id, ignoreCase = true) }
            val poligono = Polygon(mapView).apply {
                points = Polygon.pointsAsCircle(zona.centro, zona.radioMetros)
                fillPaint.color = if (esZonaEntrega) zona.colorRelleno else 0x1264748B
                outlinePaint.color = if (esZonaEntrega) zona.colorBorde else 0x6664748B
                outlinePaint.strokeWidth = if (esZonaEntrega) 5f else 2f
                title = zona.nombre
            }
            mapView.overlays.add(poligono)
        }

        if (tienePinFijo) {
            val marker = Marker(mapView).apply {
                position = GeoPoint(pub.latitud, pub.longitud)
                title = pub.nombreTienda
                snippet = pub.descripcion.ifEmpty { "Punto de venta reportado" }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
            mapView.overlays.add(marker)
            marker.showInfoWindow()
        }

        mapView.onResume()
        contenedor.addView(tvDetalle)
        contenedor.addView(mapView)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Ubicación: ${pub.nombreTienda}")
            .setView(contenedor)
            .setPositiveButton("Cerrar", null)
            .create()

        dialog.setOnDismissListener {
            mapView.onPause()
            mapView.onDetach()
        }

        dialog.show()
    }

    private fun escucharPublicaciones(verActivas: Boolean) {
        listenerRegistration?.remove()
        modoActivasActual = verActivas
        val estadoFiltro = if (verActivas) "APROBADA" else "PENDIENTE"

        listenerRegistration = db.collection("publicaciones")
            .whereEqualTo("estado", estadoFiltro)
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Toast.makeText(this, "Error al cargar: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                listaCompletaTab = snapshots?.documents?.mapNotNull { doc ->
                    doc.toObject(Publicacion::class.java)?.apply { id = doc.id }
                }?.sortedByDescending { it.anclada } ?: emptyList()

                aplicarFiltroBusqueda()
            }
    }

    private fun aplicarFiltroBusqueda() {
        val query = binding.etBuscarModerador.text.toString().trim().lowercase(Locale.getDefault())

        val filtrada = if (query.isEmpty()) {
            listaCompletaTab
        } else {
            listaCompletaTab.filter { pub ->
                pub.nombreTienda.lowercase(Locale.getDefault()).contains(query) ||
                        pub.descripcion.lowercase(Locale.getDefault()).contains(query) ||
                        pub.productos.any {
                            it.nombre.lowercase(Locale.getDefault()).contains(query) ||
                                    it.detalles.lowercase(Locale.getDefault()).contains(query)
                        }
            }
        }

        adapter.actualizarLista(filtrada, activas = modoActivasActual)

        binding.tvSubtituloModerador.text = if (modoActivasActual) {
            "Publicaciones activas en campus: ${filtrada.size}"
        } else {
            "Publicaciones pendientes de revisión: ${filtrada.size}"
        }

        binding.tvSinPendientes.text = when {
            query.isNotEmpty() && filtrada.isEmpty() -> "No se encontraron publicaciones con \"$query\"."
            modoActivasActual -> "No hay publicaciones activas en este momento."
            else -> "No hay publicaciones pendientes por revisar."
        }
        binding.tvSinPendientes.visibility = if (filtrada.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun aprobarPublicacion(pub: Publicacion) {
        if (pub.id.isBlank()) return
        val cambios = mapOf<String, Any>(
            "estado" to "APROBADA",
            "activa" to true,
            "motivoRechazo" to ""
        )

        db.collection("publicaciones").document(pub.id)
            .update(cambios)
            .addOnSuccessListener {
                Toast.makeText(this, "Publicación aprobada y visible", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al aprobar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun mostrarDialogoRechazo(pub: Publicacion) {
        val motivosPredefinidos = listOf(
            "Falta información clara o fotografías reales del producto",
            "Producto o servicio no permitido dentro del campus",
            "Ubicación o puntos de entrega imprecisos",
            "Otro motivo (detallar abajo)"
        )

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val radioGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
        }

        motivosPredefinidos.forEachIndexed { idx, texto ->
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = texto
                textSize = 13f
                isChecked = idx == 0
            }
            radioGroup.addView(rb)
        }

        val etDetalle = EditText(this).apply {
            hint = "Detalle adicional para el vendedor (opcional)"
            minLines = 2
        }

        contenedor.addView(radioGroup)
        contenedor.addView(etDetalle)

        AlertDialog.Builder(this)
            .setTitle("Rechazar \"${pub.nombreTienda}\"")
            .setMessage("El motivo se mostrará en la app del vendedor y podrás enviárselo también por correo:")
            .setView(contenedor)
            .setPositiveButton("Rechazar y notificar") { _, _ ->
                val rbSeleccionado = radioGroup.findViewById<RadioButton>(radioGroup.checkedRadioButtonId)
                val baseMotivo = rbSeleccionado?.text?.toString().orEmpty()
                val detalleExtra = etDetalle.text.toString().trim()

                val motivoFinal = when {
                    baseMotivo.startsWith("Otro motivo") && detalleExtra.isNotEmpty() -> detalleExtra
                    detalleExtra.isNotEmpty() -> "$baseMotivo ($detalleExtra)"
                    baseMotivo.startsWith("Otro motivo") -> "No cumple con las normas de la comunidad UV."
                    else -> baseMotivo
                }

                ejecutarRechazoConCorreo(pub, motivoFinal)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun ejecutarRechazoConCorreo(pub: Publicacion, motivo: String) {
        if (pub.id.isBlank()) return
        val cambios = mapOf<String, Any>(
            "estado" to "RECHAZADA",
            "activa" to false,
            "anclada" to false,
            "motivoRechazo" to motivo
        )

        db.collection("publicaciones").document(pub.id)
            .update(cambios)
            .addOnSuccessListener {
                Toast.makeText(this, "Publicación rechazada", Toast.LENGTH_SHORT).show()
                abrirCorreoNotificacionRechazo(pub, motivo)
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al rechazar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun abrirCorreoNotificacionRechazo(pub: Publicacion, motivo: String) {
        if (pub.vendedorUid.isBlank()) return

        db.collection("usuarios").document(pub.vendedorUid).get()
            .addOnSuccessListener { doc ->
                val correo = doc.getString("correo")?.takeIf { it.isNotBlank() }
                    ?: doc.getString("matricula")?.let { "z${it.lowercase()}@estudiantes.uv.mx" }
                    ?: return@addOnSuccessListener

                val asunto = "UVer Eats • Revisión de tu publicación: ${pub.nombreTienda}"
                val cuerpo = "Hola,\n\n" +
                        "Tu publicación \"${pub.nombreTienda}\" en UVer Eats no fue aprobada por el siguiente motivo:\n\n" +
                        "Motivo: $motivo\n\n" +
                        "Puedes corregir los datos desde la pestaña 'Mis Posts' dentro de la aplicación y volver a enviarla a revisión.\n\n" +
                        "Atentamente,\nEquipo de Moderación UVer Eats"

                val uri = Uri.parse(
                    "mailto:${Uri.encode(correo)}" +
                            "?subject=${Uri.encode(asunto)}" +
                            "&body=${Uri.encode(cuerpo)}"
                )
                val intentCorreo = Intent(Intent.ACTION_SENDTO, uri)
                try {
                    startActivity(Intent.createChooser(intentCorreo, "Enviar correo al vendedor"))
                } catch (_: Exception) {
                    Toast.makeText(this, "Motivo guardado en la app del vendedor", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun confirmarEliminacion(pub: Publicacion) {
        if (pub.id.isBlank()) return
        AlertDialog.Builder(this)
            .setTitle("Eliminar publicación activa")
            .setMessage("¿Seguro que deseas eliminar \"${pub.nombreTienda}\"? Desaparecerá del directorio y del mapa.")
            .setPositiveButton("Eliminar") { _, _ ->
                db.collection("publicaciones").document(pub.id)
                    .delete()
                    .addOnSuccessListener {
                        Toast.makeText(this, "Publicación eliminada", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Error al eliminar: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun alternarVerificacion(pub: Publicacion) {
        if (pub.id.isBlank()) return
        val nuevoEstadoVerificado = !pub.verificado
        db.collection("publicaciones").document(pub.id)
            .update("verificado", nuevoEstadoVerificado)
            .addOnSuccessListener {
                val msg = if (nuevoEstadoVerificado) {
                    "Vendedor verificado"
                } else {
                    "Verificación removida"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al verificar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun alternarAnclado(pub: Publicacion) {
        if (pub.id.isBlank()) return
        val nuevoAnclado = !pub.anclada
        db.collection("publicaciones").document(pub.id)
            .update("anclada", nuevoAnclado)
            .addOnSuccessListener {
                val msg = if (nuevoAnclado) {
                    "Publicación fijada arriba del directorio"
                } else {
                    "Publicación desanclada"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al anclar: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun mostrarDialogoSuspension(
        titulo: String,
        mensaje: String,
        motivoInicial: String = "",
        onConfirmar: (motivo: String, duracionMs: Long, etiquetaDuracion: String) -> Unit
    ) {
        val opcionesDuracion = listOf(
            "24 horas" to (24L * 60 * 60 * 1000),
            "3 días" to (3L * 24 * 60 * 60 * 1000),
            "7 días" to (7L * 24 * 60 * 60 * 1000),
            "30 días" to (30L * 24 * 60 * 60 * 1000),
            "Permanente" to 0L
        )

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val tvDuracionLabel = TextView(this).apply {
            text = "Duración de la suspensión:"
            textSize = 13f
            setPadding(0, 0, 0, 6)
        }

        val radioGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
        }

        opcionesDuracion.forEachIndexed { idx, (etiqueta, _) ->
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = etiqueta
                textSize = 13f
                isChecked = idx == 1
            }
            radioGroup.addView(rb)
        }

        val etMotivo = EditText(this).apply {
            hint = "Motivo de suspensión (ej. Publicación engañosa)"
            setText(motivoInicial)
        }

        contenedor.addView(tvDuracionLabel)
        contenedor.addView(radioGroup)
        contenedor.addView(etMotivo)

        AlertDialog.Builder(this)
            .setTitle(titulo)
            .setMessage(mensaje)
            .setView(contenedor)
            .setPositiveButton("Suspender cuenta") { _, _ ->
                val rbSeleccionado = radioGroup.findViewById<RadioButton>(radioGroup.checkedRadioButtonId)
                val etiqueta = rbSeleccionado?.text?.toString() ?: "Permanente"
                val duracionMs = opcionesDuracion.find { it.first == etiqueta }?.second ?: 0L
                val motivo = etMotivo.text.toString().trim().ifEmpty {
                    "Incumplimiento de las normas de la comunidad UV."
                }
                onConfirmar(motivo, duracionMs, etiqueta)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmarBaneoVendedor(pub: Publicacion) {
        if (pub.vendedorUid.isBlank()) {
            Toast.makeText(this, "Esta publicación no tiene UID de vendedor válido", Toast.LENGTH_SHORT).show()
            return
        }

        mostrarDialogoSuspension(
            titulo = "Suspender cuenta del vendedor",
            mensaje = "Se bloqueará el acceso al dueño de \"${pub.nombreTienda}\" y se ocultarán sus publicaciones."
        ) { motivo, duracionMs, etiqueta ->
            ejecutarBaneoPorUid(pub.vendedorUid, motivo, duracionMs, etiqueta)
        }
    }

    private fun ejecutarBaneoPorUid(
        uid: String,
        motivo: String,
        duracionMs: Long = 0L,
        etiquetaDuracion: String = "Permanente"
    ) {
        val baneadoHasta = if (duracionMs > 0L) {
            System.currentTimeMillis() + duracionMs
        } else {
            0L
        }

        db.collection("publicaciones")
            .whereEqualTo("vendedorUid", uid)
            .get()
            .addOnSuccessListener { docs ->
                val batch = db.batch()
                val userRef = db.collection("usuarios").document(uid)
                batch.set(
                    userRef,
                    mapOf(
                        "uid" to uid,
                        "baneado" to true,
                        "motivoBaneo" to motivo,
                        "baneadoHasta" to baneadoHasta
                    ),
                    SetOptions.merge()
                )
                for (doc in docs) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "estado" to "RECHAZADA",
                            "activa" to false,
                            "anclada" to false,
                            "motivoRechazo" to "Cuenta suspendida ($etiquetaDuracion): $motivo"
                        )
                    )
                }
                batch.commit()
                    .addOnSuccessListener {
                        Toast.makeText(
                            this,
                            "Cuenta suspendida ($etiquetaDuracion) y publicaciones retiradas",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Error al suspender: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Error al consultar publicaciones: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun mostrarDialogoAvisoGlobal() {
        db.collection("configuracion").document("aviso_global").get()
            .addOnSuccessListener { doc ->
                val tituloActual = doc.getString("titulo") ?: "Aviso de Moderación UV"
                val mensajeActual = doc.getString("mensaje") ?: ""
                val activoActual = doc.getBoolean("activo") ?: false

                val contenedor = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(56, 20, 56, 8)
                }

                val etTitulo = EditText(this).apply {
                    hint = "Título del aviso"
                    setText(tituloActual)
                }
                val etMensaje = EditText(this).apply {
                    hint = "Escribe el comunicado para todos los estudiantes..."
                    minLines = 3
                    setText(mensajeActual)
                }
                contenedor.addView(etTitulo)
                contenedor.addView(etMensaje)

                val estadoStr = if (activoActual) "Estado actual: ACTIVO" else "Estado actual: INACTIVO"

                AlertDialog.Builder(this)
                    .setTitle("Aviso emergente global")
                    .setMessage("$estadoStr\nSe mostrará una vez a cada usuario al abrir la app.")
                    .setView(contenedor)
                    .setPositiveButton("Publicar aviso") { _, _ ->
                        val titulo = etTitulo.text.toString().trim().ifEmpty { "Aviso de Moderación UV" }
                        val mensaje = etMensaje.text.toString().trim()
                        if (mensaje.isEmpty()) {
                            Toast.makeText(this, "Escribe un mensaje para publicar", Toast.LENGTH_SHORT).show()
                            return@setPositiveButton
                        }
                        val datos = mapOf(
                            "activo" to true,
                            "idAviso" to System.currentTimeMillis().toString(),
                            "titulo" to titulo,
                            "mensaje" to mensaje
                        )
                        db.collection("configuracion").document("aviso_global")
                            .set(datos)
                            .addOnSuccessListener {
                                Toast.makeText(this, "Aviso emergente publicado", Toast.LENGTH_SHORT).show()
                            }
                    }
                    .setNeutralButton("Desactivar aviso") { _, _ ->
                        db.collection("configuracion").document("aviso_global")
                            .set(mapOf("activo" to false))
                            .addOnSuccessListener {
                                Toast.makeText(this, "Aviso emergente desactivado", Toast.LENGTH_SHORT).show()
                            }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
    }

    private fun mostrarDialogoCuentasBaneadas() {
        val formatoFecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        val ahora = System.currentTimeMillis()

        db.collection("usuarios")
            .whereEqualTo("baneado", true)
            .get()
            .addOnSuccessListener { docs ->
                val listaBaneados = docs.documents
                val opciones = listaBaneados.map { d ->
                    val mat = d.getString("matricula") ?: d.id
                    val mot = d.getString("motivoBaneo") ?: "Sin motivo"
                    val hasta = d.getLong("baneadoHasta") ?: 0L
                    val vigencia = when {
                        hasta == 0L -> "Permanente"
                        hasta <= ahora -> "Ya venció (${formatoFecha.format(Date(hasta))})"
                        else -> "Hasta ${formatoFecha.format(Date(hasta))}"
                    }
                    "$mat [$vigencia] • $mot"
                }.toTypedArray()

                val builder = AlertDialog.Builder(this)
                    .setTitle("Cuentas suspendidas (${listaBaneados.size})")
                    .setNeutralButton("Suspender por matrícula") { _, _ ->
                        mostrarDialogoBanearPorMatricula()
                    }
                    .setNegativeButton("Cerrar", null)

                if (opciones.isEmpty()) {
                    builder.setMessage("No hay cuentas suspendidas actualmente.")
                } else {
                    builder.setItems(opciones) { _, which ->
                        val seleccionado = listaBaneados[which]
                        val mat = seleccionado.getString("matricula") ?: seleccionado.id
                        AlertDialog.Builder(this)
                            .setTitle("Quitar suspensión a $mat")
                            .setMessage("¿Deseas levantar la suspensión y devolver el acceso a este estudiante ahora mismo?")
                            .setPositiveButton("Quitar suspensión") { _, _ ->
                                seleccionado.reference.update(
                                    mapOf(
                                        "baneado" to false,
                                        "motivoBaneo" to "",
                                        "baneadoHasta" to 0L
                                    )
                                ).addOnSuccessListener {
                                    Toast.makeText(this, "Suspensión levantada para $mat", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .setNegativeButton("Cancelar", null)
                            .show()
                    }
                }
                builder.show()
            }
    }

    private fun mostrarDialogoBanearPorMatricula() {
        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val etMatricula = EditText(this).apply {
            hint = "Matrícula (ej. S26001234)"
        }
        contenedor.addView(etMatricula)

        AlertDialog.Builder(this)
            .setTitle("Buscar estudiante por matrícula")
            .setView(contenedor)
            .setPositiveButton("Continuar") { _, _ ->
                val mat = etMatricula.text.toString().trim().uppercase(Locale.getDefault())
                if (mat.isEmpty()) return@setPositiveButton
                db.collection("usuarios")
                    .whereEqualTo("matricula", mat)
                    .get()
                    .addOnSuccessListener { docs ->
                        if (docs.isEmpty) {
                            Toast.makeText(this, "No se encontró un usuario registrado con $mat", Toast.LENGTH_SHORT).show()
                        } else {
                            val uidTarget = docs.first().id
                            mostrarDialogoSuspension(
                                titulo = "Suspender a $mat",
                                mensaje = "Elige cuánto tiempo permanecerá suspendida la cuenta:"
                            ) { motivo, duracionMs, etiqueta ->
                                ejecutarBaneoPorUid(uidTarget, motivo, duracionMs, etiqueta)
                            }
                        }
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun mostrarDialogoReportes() {
        db.collection("reportes")
            .get()
            .addOnSuccessListener { docs ->
                val listaReportes = docs.documents
                if (listaReportes.isEmpty()) {
                    AlertDialog.Builder(this)
                        .setTitle("Reportes de usuarios (0)")
                        .setMessage("No hay reportes pendientes por atender.")
                        .setNeutralButton("Bugs técnicos") { _, _ -> mostrarDialogoBugsTecnicos() }
                        .setPositiveButton("Cerrar", null)
                        .show()
                    return@addOnSuccessListener
                }

                val opciones = listaReportes.map { d ->
                    val tienda = d.getString("nombreTienda") ?: "Tienda"
                    val motivo = d.getString("motivo") ?: "Sin motivo"
                    val quien = d.getString("reportadoPorMatricula") ?: ""
                    "$tienda • $motivo (por $quien)"
                }.toTypedArray()

                AlertDialog.Builder(this)
                    .setTitle("Reportes pendientes (${listaReportes.size})")
                    .setItems(opciones) { _, which ->
                        val rep = listaReportes[which]
                        val tienda = rep.getString("nombreTienda") ?: "Tienda"
                        val motivo = rep.getString("motivo") ?: ""
                        val vendedorUid = rep.getString("vendedorUid") ?: ""
                        val reportadorUid = rep.getString("reportadoPorUid") ?: ""
                        val reportadorMat = rep.getString("reportadoPorMatricula") ?: "Usuario"
                        val pubId = rep.getString("publicacionId") ?: ""

                        val acciones = arrayOf(
                            "Suspender cuenta del VENDEDOR ($tienda)",
                            "Ocultar publicación y cerrar reporte",
                            "Suspender cuenta del COMPRADOR que reportó ($reportadorMat)",
                            "Descartar reporte"
                        )

                        AlertDialog.Builder(this)
                            .setTitle("Reporte sobre $tienda")
                            .setItems(acciones) { _, accionIdx ->
                                when (accionIdx) {
                                    0 -> {
                                        if (vendedorUid.isNotBlank()) {
                                            mostrarDialogoSuspension(
                                                titulo = "Suspender vendedor ($tienda)",
                                                mensaje = "Selecciona la duración de la sanción:",
                                                motivoInicial = "Reportado: $motivo"
                                            ) { motFinal, durMs, etiq ->
                                                ejecutarBaneoPorUid(vendedorUid, motFinal, durMs, etiq)
                                                rep.reference.delete()
                                            }
                                        }
                                    }
                                    1 -> {
                                        if (pubId.isNotBlank()) {
                                            db.collection("publicaciones").document(pubId)
                                                .update(
                                                    mapOf(
                                                        "estado" to "RECHAZADA",
                                                        "activa" to false,
                                                        "anclada" to false,
                                                        "motivoRechazo" to "Retirada por reporte: $motivo"
                                                    )
                                                )
                                        }
                                        rep.reference.delete()
                                        Toast.makeText(this, "Publicación retirada y reporte cerrado", Toast.LENGTH_SHORT).show()
                                    }
                                    2 -> {
                                        if (reportadorUid.isNotBlank()) {
                                            mostrarDialogoSuspension(
                                                titulo = "Suspender a $reportadorMat",
                                                mensaje = "Selecciona la duración de la sanción:",
                                                motivoInicial = "Uso indebido del sistema de reportes"
                                            ) { motFinal, durMs, etiq ->
                                                ejecutarBaneoPorUid(reportadorUid, motFinal, durMs, etiq)
                                                rep.reference.delete()
                                            }
                                        }
                                    }
                                    3 -> {
                                        rep.reference.delete()
                                        Toast.makeText(this, "Reporte descartado", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            .setNegativeButton("Cancelar", null)
                            .show()
                    }
                    .setNeutralButton("Bugs técnicos") { _, _ -> mostrarDialogoBugsTecnicos() }
                    .setNegativeButton("Cerrar", null)
                    .show()
            }
    }

    private fun mostrarDialogoBugsTecnicos() {
        db.collection("bugs_reportados")
            .get()
            .addOnSuccessListener { docs ->
                val listaBugs = docs.documents
                if (listaBugs.isEmpty()) {
                    AlertDialog.Builder(this)
                        .setTitle("Bugs reportados (0)")
                        .setMessage("No hay reportes técnicos pendientes.")
                        .setPositiveButton("Cerrar", null)
                        .show()
                    return@addOnSuccessListener
                }

                val opciones = listaBugs.map { d ->
                    val cat = d.getString("categoria") ?: "Error"
                    val mat = d.getString("matricula") ?: "Usuario"
                    val desc = d.getString("descripcion") ?: ""
                    "[$cat] $mat: $desc"
                }.toTypedArray()

                AlertDialog.Builder(this)
                    .setTitle("Bugs reportados (${listaBugs.size})")
                    .setItems(opciones) { _, which ->
                        val bug = listaBugs[which]
                        val cat = bug.getString("categoria") ?: "Error"
                        val mat = bug.getString("matricula") ?: ""
                        val desc = bug.getString("descripcion") ?: ""
                        val disp = bug.getString("dispositivo") ?: ""

                        AlertDialog.Builder(this)
                            .setTitle("$cat • $mat")
                            .setMessage("$desc\n\nDispositivo: $disp")
                            .setPositiveButton("Marcar como resuelto") { _, _ ->
                                bug.reference.delete()
                                Toast.makeText(this, "Bug cerrado y eliminado", Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Cerrar", null)
                            .show()
                    }
                    .setNegativeButton("Cerrar", null)
                    .show()
            }
    }

    private fun configurarModoMantenimiento() {
        val docRef = FirebaseFirestore.getInstance()
            .collection("configuracion")
            .document("estado_app")

        docRef.addSnapshotListener { doc, _ ->
            val activo = doc?.getBoolean("mantenimiento") ?: false
            binding.btnModoMantenimiento.text = if (activo) {
                "Modo mantenimiento: ACTIVADO (Solo moderadores)"
            } else {
                "Modo mantenimiento: DESACTIVADO"
            }
        }

        binding.btnModoMantenimiento.setOnClickListener {
            docRef.get().addOnSuccessListener { doc ->
                val actual = doc.getBoolean("mantenimiento") ?: false
                val mensajeActual = doc.getString("mensaje")
                    ?: "Estamos realizando mejoras en UVer Eats. Vuelve en unos minutos."

                val input = EditText(this).apply {
                    setText(mensajeActual)
                    hint = "Mensaje para los estudiantes"
                }

                AlertDialog.Builder(this)
                    .setTitle(if (actual) "Desactivar modo mantenimiento" else "Activar modo mantenimiento")
                    .setMessage("Cuando está activo, únicamente los moderadores pueden iniciar sesión o navegar en la app.")
                    .setView(input)
                    .setPositiveButton(if (actual) "Desactivar" else "Activar ahora") { _, _ ->
                        val nuevoEstado = !actual
                        val datos = hashMapOf(
                            "mantenimiento" to nuevoEstado,
                            "mensaje" to input.text.toString().trim().ifEmpty { mensajeActual },
                            "actualizadoEn" to System.currentTimeMillis()
                        )
                        docRef.set(datos).addOnSuccessListener {
                            Toast.makeText(
                                this,
                                if (nuevoEstado) "Modo mantenimiento activado" else "App abierta para todos",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
    }
}