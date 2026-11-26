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
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class DirectorioFragment : Fragment(R.layout.fragment_directorio) {

    private var _binding: FragmentDirectorioBinding? = null
    private val binding get() = _binding!!

    private val db = FirebaseFirestore.getInstance()
    private lateinit var adapter: DirectorioAdapter
    private var todasLasPublicaciones: List<Publicacion> = emptyList()
    private var listenerRegistration: ListenerRegistration? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentDirectorioBinding.bind(view)

        adapter = DirectorioAdapter(emptyList()) { pub ->
            (activity as? MainActivity)?.irAMapaConVendedor(pub)
        }
        binding.rvDirectorio.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDirectorio.adapter = adapter

        binding.etBuscarVendedor.addTextChangedListener { texto ->
            filtrarPublicaciones(texto?.toString().orEmpty())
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

                todasLasPublicaciones = snapshots?.toObjects(Publicacion::class.java) ?: emptyList()
                filtrarPublicaciones(binding.etBuscarVendedor.text.toString())
            }
    }

    private fun filtrarPublicaciones(consulta: String) {
        val filtro = consulta.trim().lowercase()
        val filtradas = if (filtro.isEmpty()) {
            todasLasPublicaciones
        } else {
            todasLasPublicaciones.filter { pub ->
                pub.nombreTienda.lowercase().contains(filtro) ||
                        pub.descripcion.lowercase().contains(filtro) ||
                        pub.productos.any { it.nombre.lowercase().contains(filtro) }
            }
        }

        adapter.actualizarLista(filtradas)
        binding.tvContadorVendedores.text = "Tiendas activas (${filtradas.size})"
        binding.tvSinResultados.visibility = if (filtradas.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        listenerRegistration?.remove()
        _binding = null
    }
}