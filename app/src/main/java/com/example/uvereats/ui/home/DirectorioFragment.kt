package com.example.uvereats.ui.home

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.MainActivity
import com.example.uvereats.R
import com.example.uvereats.databinding.FragmentDirectorioBinding
import com.example.uvereats.utils.HorarioUtils
import com.google.android.material.chip.Chip

class DirectorioFragment : Fragment(R.layout.fragment_directorio) {

    private var _binding: FragmentDirectorioBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PublicacionesViewModel by activityViewModels()
    private lateinit var adapter: DirectorioAdapter
    private var ignorarCambioTexto = false

    private val opcionesOrden = listOf(
        "Ordenar: Recientes",
        "Ordenar: Abiertos ahora",
        "Ordenar: A - Z",
        "Ordenar: Mejor calificación",
        "Ordenar: Menor precio"
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentDirectorioBinding.bind(view)

        adapter = DirectorioAdapter(
            lista = emptyList(),
            onVerEnMapa = { pub ->
                (activity as? MainActivity)?.irAMapaConVendedor(pub)
            },
            onCalificacionGuardada = {
                viewModel.cargarPublicaciones()
            }
        )
        binding.rvDirectorio.layoutManager = LinearLayoutManager(requireContext())
        binding.rvDirectorio.adapter = adapter

        binding.swipeRefreshDirectorio.setColorSchemeColors(0xFF153E75.toInt())
        binding.swipeRefreshDirectorio.setOnRefreshListener {
            viewModel.cargarPublicaciones()
        }

        configurarSelectorOrden()

        binding.etBuscarVendedor.addTextChangedListener { editable ->
            if (ignorarCambioTexto) return@addTextChangedListener
            viewModel.actualizarTextoBusqueda(editable?.toString().orEmpty())
        }

        binding.etPrecioMaximo.addTextChangedListener { editable ->
            val precioMax = editable?.toString()?.trim()?.toDoubleOrNull()
            viewModel.actualizarPrecioMaximo(precioMax)
        }

        binding.chipGroupCategorias.setOnCheckedStateChangeListener { group, checkedIds ->
            val idSeleccionado = checkedIds.firstOrNull()
            val categoria = if (idSeleccionado != null) {
                group.findViewById<Chip>(idSeleccionado)?.text?.toString() ?: "Todas"
            } else {
                "Todas"
            }
            viewModel.actualizarCategoria(categoria)
        }

        observarPublicaciones()
    }

    private fun configurarSelectorOrden() {
        val spinnerAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            opcionesOrden
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        binding.spinnerOrdenarDirectorio.adapter = spinnerAdapter

        binding.spinnerOrdenarDirectorio.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val criterio = when (position) {
                    1 -> PublicacionesViewModel.CriterioOrden.ABIERTOS_PRIMERO
                    2 -> PublicacionesViewModel.CriterioOrden.ABC
                    3 -> PublicacionesViewModel.CriterioOrden.CALIFICACION
                    4 -> PublicacionesViewModel.CriterioOrden.PRECIO_MENOR
                    else -> PublicacionesViewModel.CriterioOrden.RECIENTES
                }
                viewModel.actualizarOrden(criterio)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun observarPublicaciones() {
        viewModel.publicaciones.observe(viewLifecycleOwner) { ordenadas ->
            adapter.actualizarLista(ordenadas)
            val abiertasAhora = ordenadas.count { HorarioUtils.estaAbierto(it) }
            binding.tvContadorVendedores.text =
                "Tiendas activas: ${ordenadas.size} • Abiertas ahora: $abiertasAhora"
            binding.tvSinResultados.visibility = if (ordenadas.isEmpty()) View.VISIBLE else View.GONE
        }

        viewModel.textoBusqueda.observe(viewLifecycleOwner) { textoVm ->
            val textoActual = binding.etBuscarVendedor.text.toString()
            if (textoActual != textoVm) {
                ignorarCambioTexto = true
                binding.etBuscarVendedor.setText(textoVm)
                binding.etBuscarVendedor.setSelection(textoVm.length)
                ignorarCambioTexto = false
            }
        }

        viewModel.cargando.observe(viewLifecycleOwner) { cargando ->
            binding.swipeRefreshDirectorio.isRefreshing = cargando
        }

        viewModel.error.observe(viewLifecycleOwner) { mensajeError ->
            if (!mensajeError.isNullOrBlank()) {
                Toast.makeText(requireContext(), "Error al cargar directorio: $mensajeError", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}