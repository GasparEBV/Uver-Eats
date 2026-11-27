package com.example.uvereats.ui.home

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.R
import com.example.uvereats.databinding.FragmentMisPublicacionesBinding
import com.example.uvereats.model.Publicacion
import com.example.uvereats.ui.auth.LoginActivity
import com.example.uvereats.ui.pos.PublicarProductoActivity
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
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

        binding.btnCambiarPassword.setOnClickListener {
            mostrarDialogoCambiarPassword()
        }

        binding.btnEliminarCuenta.setOnClickListener {
            confirmarEliminacionCuenta()
        }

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

    private fun mostrarDialogoCambiarPassword() {
        val user = auth.currentUser ?: return
        val email = user.email ?: return

        val contenedor = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }

        val etActual = EditText(requireContext()).apply {
            hint = "Contraseña actual"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val etNueva = EditText(requireContext()).apply {
            hint = "Nueva contraseña (mín. 6 caracteres)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val etConfirmar = EditText(requireContext()).apply {
            hint = "Repite la nueva contraseña"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        contenedor.addView(etActual)
        contenedor.addView(etNueva)
        contenedor.addView(etConfirmar)

        AlertDialog.Builder(requireContext())
            .setTitle("Cambiar contraseña")
            .setView(contenedor)
            .setPositiveButton("Actualizar") { _, _ ->
                val actual = etActual.text.toString().trim()
                val nueva = etNueva.text.toString().trim()
                val confirmar = etConfirmar.text.toString().trim()

                if (actual.isEmpty() || nueva.length < 6) {
                    Toast.makeText(requireContext(), "La nueva contraseña debe tener al menos 6 caracteres", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (nueva != confirmar) {
                    Toast.makeText(requireContext(), "Las contraseñas nuevas no coinciden", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val credencial = EmailAuthProvider.getCredential(email, actual)
                user.reauthenticate(credencial)
                    .addOnSuccessListener {
                        user.updatePassword(nueva)
                            .addOnSuccessListener {
                                Toast.makeText(requireContext(), "Contraseña actualizada correctamente", Toast.LENGTH_LONG).show()
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(requireContext(), "Error al actualizar: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                    }
                    .addOnFailureListener {
                        Toast.makeText(requireContext(), "La contraseña actual es incorrecta", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmarEliminacionCuenta() {
        val user = auth.currentUser ?: return
        val email = user.email ?: return

        val contenedor = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 20, 56, 8)
        }
        val etPass = EditText(requireContext()).apply {
            hint = "Confirma tu contraseña actual"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        contenedor.addView(etPass)

        AlertDialog.Builder(requireContext())
            .setTitle("Eliminar cuenta permanentemente")
            .setMessage(
                "Esta acción borrará permanentemente tu perfil, todas tus publicaciones y tu acceso a UVer Eats.\n\n" +
                        "Ingresa tu contraseña para confirmar:"
            )
            .setView(contenedor)
            .setPositiveButton("Eliminar todo") { _, _ ->
                val pass = etPass.text.toString().trim()
                if (pass.isEmpty()) {
                    Toast.makeText(requireContext(), "Debes ingresar tu contraseña", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val credencial = EmailAuthProvider.getCredential(email, pass)
                binding.btnEliminarCuenta.isEnabled = false
                user.reauthenticate(credencial)
                    .addOnSuccessListener {
                        borrarDatosYCuenta()
                    }
                    .addOnFailureListener {
                        binding.btnEliminarCuenta.isEnabled = true
                        Toast.makeText(requireContext(), "Contraseña incorrecta", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun borrarDatosYCuenta() {
        val user = auth.currentUser ?: return
        val uid = user.uid

        db.collection("publicaciones")
            .whereEqualTo("vendedorUid", uid)
            .get()
            .addOnSuccessListener { docs ->
                val batch = db.batch()
                for (doc in docs) {
                    batch.delete(doc.reference)
                }
                batch.delete(db.collection("usuarios").document(uid))

                batch.commit()
                    .addOnSuccessListener {
                        user.delete()
                            .addOnSuccessListener {
                                if (!isAdded) return@addOnSuccessListener
                                Toast.makeText(requireContext(), "Cuenta y datos eliminados correctamente", Toast.LENGTH_LONG).show()
                                val intent = Intent(requireContext(), LoginActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                }
                                startActivity(intent)
                                requireActivity().finish()
                            }
                            .addOnFailureListener { e ->
                                if (!isAdded) return@addOnFailureListener
                                binding.btnEliminarCuenta.isEnabled = true
                                val msg = if (e is FirebaseAuthRecentLoginRequiredException) {
                                    "Vuelve a iniciar sesión e inténtalo de nuevo."
                                } else {
                                    e.message ?: "Error al eliminar cuenta"
                                }
                                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                            }
                    }
                    .addOnFailureListener { e ->
                        binding.btnEliminarCuenta.isEnabled = true
                        Toast.makeText(requireContext(), "Error al borrar datos: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .addOnFailureListener { e ->
                binding.btnEliminarCuenta.isEnabled = true
                Toast.makeText(requireContext(), "Error de conexión: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        listenerRegistration?.remove()
        _binding = null
    }
}