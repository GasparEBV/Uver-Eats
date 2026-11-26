package com.example.uvereats.ui.home

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.MainActivity
import com.example.uvereats.R
import com.example.uvereats.databinding.FragmentDirectorioBinding
import com.example.uvereats.model.Publicacion
import com.google.android.material.chip.Chip
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class DirectorioFragment : Fragment(R.layout.fragment_directorio) {

    private var _binding: FragmentDirectorioBinding? = null
    private val binding get() = _binding!!

    private val db = FirebaseFirestore.getInstance()
    private lateinit var adapter: DirectorioAdapter
    private var todasLasPublicaciones: List<Publicacion> = emptyList()
    private var listenerRegistration: ListenerRegistration? = null
    private var categoriaSeleccionada: String = "Todas"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentDirectorioBinding.bind(view)

        adapter = DirectorioAdapter(emptyList()) { pub ->
            (activity as? MainActivity)?.irAMapaConVendedor(pub)
        }
        binding.rvDirectorio.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDirectorio.adapter = adapter

        binding.etBuscarVendedor.addTextChangedListener {
            aplicarFiltros()
        }

        binding.etPrecioMaximo.addTextChangedListener {
            aplicarFiltros()
        }

        binding.chipGroupCategorias.setOnCheckedStateChangeListener { group, checkedIds ->
            val idSeleccionado = checkedIds.firstOrNull()
            categoriaSeleccionada = if (idSeleccionado != null) {
                group.findViewById<Chip>(idSeleccionado)?.text?.toString() ?: "Todas"
            } else {
                "Todas"
            }
            aplicarFiltros()
        }

        escucharPublicacionesAprobadas()
    }

    private fun escucharPublicacionesAprobadas() {
        listenerRegistration = db.collection("publicaciones")
            .whereEqualTo("estado", "APROBADA")
            .addSnapshotListener { snapshots, error ->
                if (_binding == null) return@addSnapshotListener
                if (error != null) {
                    Toast.makeText(requireContext(), "Error al cargar directorio: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                todasLasPublicaciones = (snapshots?.toObjects(Publicacion::class.java) ?: emptyList())
                    .filter { it.activa }
                aplicarFiltros()
            }
    }

    private fun aplicarFiltros() {
        val textoFiltro = binding.etBuscarVendedor.text.toString().trim().lowercase()
        val precioMax = binding.etPrecioMaximo.text.toString().trim().toDoubleOrNull()

        val filtradas = todasLasPublicaciones.filter { pub ->
            val coincideTexto = textoFiltro.isEmpty() ||
                    pub.nombreTienda.lowercase().contains(textoFiltro) ||
                    pub.descripcion.lowercase().contains(textoFiltro) ||
                    pub.productos.any {
                        it.nombre.lowercase().contains(textoFiltro) ||
                                it.detalles.lowercase().contains(textoFiltro)
                    }

            val coincideCategoria = categoriaSeleccionada == "Todas" ||
                    pub.productos.any {
                        it.categoria.ifEmpty { "Comida" }.equals(categoriaSeleccionada, ignoreCase = true)
                    }

            val coincidePrecio = precioMax == null ||
                    pub.productos.any { it.precio <= precioMax }

            coincideTexto && coincideCategoria && coincidePrecio
        }

        val ordenadas = filtradas.sortedByDescending { it.anclada }
        adapter.actualizarLista(ordenadas)
        binding.tvContadorVendedores.text = "Tiendas activas (${ordenadas.size})"
        binding.tvSinResultados.visibility = if (ordenadas.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        listenerRegistration?.remove()
        _binding = null
    }
}