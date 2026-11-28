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
                binding.tvTituloMisPosts.text = getString(R.string.mis_posts_titulo, mias.size)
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
            hint = getString(R.string.pass_actual_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val etNueva = EditText(requireContext()).apply {
            hint = getString(R.string.pass_nueva_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val etConfirmar = EditText(requireContext()).apply {
            hint = getString(R.string.pass_confirmar_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        contenedor.addView(etActual)
        contenedor.addView(etNueva)
        contenedor.addView(etConfirmar)

        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.pass_cambiar_titulo))
            .setView(contenedor)
            .setPositiveButton(getString(R.string.btn_actualizar)) { _, _ ->
                val actual = etActual.text.toString().trim()
                val nueva = etNueva.text.toString().trim()
                val confirmar = etConfirmar.text.toString().trim()

                if (actual.isEmpty() || nueva.length < 6) {
                    Toast.makeText(requireContext(), getString(R.string.pass_error_corta), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (nueva != confirmar) {
                    Toast.makeText(requireContext(), getString(R.string.pass_error_no_coinciden), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val credencial = EmailAuthProvider.getCredential(email, actual)
                user.reauthenticate(credencial)
                    .addOnSuccessListener {
                        user.updatePassword(nueva)
                            .addOnSuccessListener {
                                Toast.makeText(requireContext(), getString(R.string.pass_actualizada_ok), Toast.LENGTH_LONG).show()
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(
                                    requireContext(),
                                    getString(R.string.pass_error_actualizar, e.message ?: "Error"),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                    .addOnFailureListener {
                        Toast.makeText(requireContext(), getString(R.string.pass_actual_incorrecta), Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton(getString(R.string.btn_cancelar), null)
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
            hint = getString(R.string.cuenta_confirmar_pass_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        contenedor.addView(etPass)

        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.cuenta_eliminar_titulo))
            .setMessage(getString(R.string.cuenta_eliminar_msg))
            .setView(contenedor)
            .setPositiveButton(getString(R.string.btn_eliminar_todo)) { _, _ ->
                val pass = etPass.text.toString().trim()
                if (pass.isEmpty()) {
                    Toast.makeText(requireContext(), getString(R.string.cuenta_ingresa_pass), Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(requireContext(), getString(R.string.pass_actual_incorrecta), Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton(getString(R.string.btn_cancelar), null)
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
                                Toast.makeText(requireContext(), getString(R.string.cuenta_eliminada_ok), Toast.LENGTH_LONG).show()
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
                                    getString(R.string.cuenta_reautenticar)
                                } else {
                                    e.message ?: getString(R.string.cuenta_error_eliminar)
                                }
                                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                            }
                    }
                    .addOnFailureListener { e ->
                        binding.btnEliminarCuenta.isEnabled = true
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.cuenta_error_borrar_datos, e.message ?: "Error"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .addOnFailureListener { e ->
                binding.btnEliminarCuenta.isEnabled = true
                Toast.makeText(
                    requireContext(),
                    getString(R.string.error_conexion, e.message ?: "Error"),
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        listenerRegistration?.remove()
        _binding = null
    }
}