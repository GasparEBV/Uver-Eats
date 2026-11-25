package com.example.uvereats.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.R
import com.example.uvereats.databinding.FragmentMisPublicacionesBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.ui.pos.PublicarProductoActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class MisPublicacionesFragment : Fragment(R.layout.fragment_mis_publicaciones) {

    private var _binding: FragmentMisPublicacionesBinding? = null
    private val binding get() = _binding!!

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private lateinit var adapter: MisPublicacionesAdapter
    private var listenerRegistration: ListenerRegistration? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMisPublicacionesBinding.bind(view)

        adapter = MisPublicacionesAdapter(emptyList()) { pub ->
            val intent = Intent(requireContext(), PublicarProductoActivity::class.java).apply {
                putExtra("PUBLICACION_ID", pub.id)
            }
            startActivity(intent)
        }

        binding.rvMisPublicaciones.layoutManager = LinearLayoutManager(requireContext())
        binding.rvMisPublicaciones.adapter = adapter

        escucharMisPublicaciones()
    }

    private fun escucharMisPublicaciones() {
        val uid = auth.currentUser?.uid ?: return

        listenerRegistration = db.collection("publicaciones")
            .whereEqualTo("vendedorUid", uid)
            .addSnapshotListener { snapshots, error ->
                if (_binding == null) return@addSnapshotListener
                if (error != null) {
                    Toast.makeText(requireContext(), "Error: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                val mias = snapshots?.toObjects(Publicacion::class.java) ?: emptyList()
                adapter.actualizarLista(mias)
                binding.tvTituloMisPosts.text = "Mis publicaciones (${mias.size})"
                binding.tvSinMisPosts.visibility = if (mias.isEmpty()) View.VISIBLE else View.GONE
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        listenerRegistration?.remove()
        _binding = null
    }
}