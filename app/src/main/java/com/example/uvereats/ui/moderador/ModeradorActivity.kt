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
import com.google.android.material.tabs.TabLayout
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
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
            onBanearVendedor = { pub -> confirmarBaneoVendedor(pub) }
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

                listaCompletaTab = (snapshots?.toObjects(Publicacion::class.java) ?: emptyList())
                    .sortedByDescending { it.anclada }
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
                Toast.makeText(this, "Error al actualizar: ${e.message}", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, "Error al rechazar: ${e.message}", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(this, "Error al eliminar: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun alternarVerificacion(pub: Publicacion) {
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
    }

    private fun alternarAnclado(pub: Publicacion) {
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
                Toast.makeText(this, "Error al anclar: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun confirmarBaneoVendedor(pub: Publicacion) {
        if (pub.vendedorUid.isBlank()) {
            Toast.makeText(this, "Esta publicación no tiene UID de vendedor válido", Toast.LENGTH_SHORT).show()
            return
        }

        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val etMotivo = EditText(this).apply {
            hint = "Motivo de suspensión (ej. Publicación engañosa)"
        }
        contenedor.addView(etMotivo)

        AlertDialog.Builder(this)
            .setTitle("Suspender cuenta del vendedor")
            .setMessage("Se bloqueará el acceso al dueño de \"${pub.nombreTienda}\" y se ocultarán sus publicaciones.")
            .setView(contenedor)
            .setPositiveButton("Suspender cuenta") { _, _ ->
                val motivo = etMotivo.text.toString().trim().ifEmpty {
                    "Incumplimiento de las normas de la comunidad UV."
                }
                ejecutarBaneoPorUid(pub.vendedorUid, motivo)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun ejecutarBaneoPorUid(uid: String, motivo: String) {
        db.collection("publicaciones")
            .whereEqualTo("vendedorUid", uid)
            .get()
            .addOnSuccessListener { docs ->
                val batch = db.batch()
                val userRef = db.collection("usuarios").document(uid)
                batch.update(
                    userRef,
                    mapOf(
                        "baneado" to true,
                        "motivoBaneo" to motivo
                    )
                )
                for (doc in docs) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "estado" to "RECHAZADA",
                            "activa" to false,
                            "anclada" to false,
                            "motivoRechazo" to "Cuenta suspendida: $motivo"
                        )
                    )
                }
                batch.commit()
                    .addOnSuccessListener {
                        Toast.makeText(this, "Cuenta suspendida y publicaciones retiradas", Toast.LENGTH_LONG).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Error al suspender: ${e.message}", Toast.LENGTH_LONG).show()
                    }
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
        db.collection("usuarios")
            .whereEqualTo("baneado", true)
            .get()
            .addOnSuccessListener { docs ->
                val listaBaneados = docs.documents
                val opciones = listaBaneados.map { d ->
                    val mat = d.getString("matricula") ?: d.id
                    val mot = d.getString("motivoBaneo") ?: "Sin motivo"
                    "$mat • $mot (toca para reactivar)"
                }.toTypedArray()

                val builder = AlertDialog.Builder(this)
                    .setTitle("Cuentas suspendidas (${listaBaneados.size})")
                    .setNeutralButton("Banear por matrícula") { _, _ ->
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
                            .setTitle("Reactivar cuenta $mat")
                            .setMessage("¿Deseas levantar la suspensión de este estudiante?")
                            .setPositiveButton("Reactivar") { _, _ ->
                                seleccionado.reference.update(
                                    mapOf(
                                        "baneado" to false,
                                        "motivoBaneo" to ""
                                    )
                                ).addOnSuccessListener {
                                    Toast.makeText(this, "Cuenta $mat reactivada", Toast.LENGTH_SHORT).show()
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
        val etMotivo = EditText(this).apply {
            hint = "Motivo de suspensión"
        }
        contenedor.addView(etMatricula)
        contenedor.addView(etMotivo)

        AlertDialog.Builder(this)
            .setTitle("Suspender cuenta por matrícula")
            .setView(contenedor)
            .setPositiveButton("Suspender") { _, _ ->
                val mat = etMatricula.text.toString().trim().uppercase(Locale.getDefault())
                if (mat.isEmpty()) return@setPositiveButton
                val motivo = etMotivo.text.toString().trim().ifEmpty {
                    "Incumplimiento de las normas de la comunidad UV."
                }
                db.collection("usuarios")
                    .whereEqualTo("matricula", mat)
                    .get()
                    .addOnSuccessListener { docs ->
                        if (docs.isEmpty) {
                            Toast.makeText(this, "No se encontró un usuario registrado con $mat", Toast.LENGTH_SHORT).show()
                        } else {
                            ejecutarBaneoPorUid(docs.first().id, motivo)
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
                                            ejecutarBaneoPorUid(vendedorUid, "Reportado: $motivo")
                                        }
                                        rep.reference.delete()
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
                                            ejecutarBaneoPorUid(reportadorUid, "Uso indebido del sistema de reportes")
                                        }
                                        rep.reference.delete()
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

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
    }
}