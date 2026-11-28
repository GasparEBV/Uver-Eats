package com.example.uvereats.ui.home

import android.os.Bundle
import android.transition.TransitionManager
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.uvereats.MainActivity
import com.example.uvereats.R
import com.example.uvereats.databinding.FragmentDirectorioBinding
import com.example.uvereats.utils.CampusZonas
import com.example.uvereats.utils.HorarioUtils
import com.google.android.material.chip.Chip

class DirectorioFragment : Fragment(R.layout.fragment_directorio) {

    private var _binding: FragmentDirectorioBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PublicacionesViewModel by activityViewModels()
    private lateinit var adapter: DirectorioAdapter
    private var filtrosExpandidos = false

    private var ignorarCambioTexto = false
    private var ignorarCambioPrecio = false
    private var ignorarCambioCategoria = false
    private var ignorarCambioZona = false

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

        configurarMinimizadorFiltros()
        configurarSelectorOrden()
        configurarChipsFacultades()

        binding.etBuscarVendedor.addTextChangedListener { editable ->
            if (ignorarCambioTexto) return@addTextChangedListener
            viewModel.actualizarTextoBusqueda(editable?.toString().orEmpty())
        }

        binding.etPrecioMaximo.addTextChangedListener { editable ->
            if (ignorarCambioPrecio) return@addTextChangedListener
            val precioMax = editable?.toString()?.trim()?.toDoubleOrNull()
            viewModel.actualizarPrecioMaximo(precioMax)
            actualizarEstadoBotonFiltros()
        }

        binding.chipGroupCategorias.setOnCheckedStateChangeListener { group, checkedIds ->
            if (ignorarCambioCategoria) return@setOnCheckedStateChangeListener
            val idSeleccionado = checkedIds.firstOrNull()
            val categoria = if (idSeleccionado != null) {
                group.findViewById<Chip>(idSeleccionado)?.tag?.toString()
                    ?: group.findViewById<Chip>(idSeleccionado)?.text?.toString()
                    ?: "Todas"
            } else {
                "Todas"
            }
            viewModel.actualizarCategoria(categoria)
            actualizarEstadoBotonFiltros()
        }

        actualizarEstadoBotonFiltros()
        observarPublicacionesYFiltros()
    }

    private fun configurarMinimizadorFiltros() {
        binding.btnToggleFiltros.setOnClickListener {
            filtrosExpandidos = !filtrosExpandidos
            TransitionManager.beginDelayedTransition(binding.rootDirectorio)
            binding.contenedorFiltrosDirectorio.visibility =
                if (filtrosExpandidos) View.VISIBLE else View.GONE
            actualizarEstadoBotonFiltros()
        }
    }

    private fun actualizarEstadoBotonFiltros() {
        val categoriaActiva = viewModel.categoriaActiva.value ?: "Todas"
        val zonaActiva = viewModel.zonaActiva.value ?: "Todas"
        val tienePrecioMax = viewModel.precioMaximo.value != null

        var filtrosActivos = 0
        if (!categoriaActiva.equals("Todas", ignoreCase = true)) filtrosActivos++
        if (!zonaActiva.equals("Todas", ignoreCase = true)) filtrosActivos++
        if (tienePrecioMax) filtrosActivos++

        binding.btnToggleFiltros.text = when {
            filtrosExpandidos -> "Ocultar ▲"
            filtrosActivos > 0 -> "Filtros ($filtrosActivos) ▼"
            else -> "Filtros ▼"
        }

        val colorRes = if (filtrosExpandidos || filtrosActivos > 0) {
            R.color.texto_marca
        } else {
            R.color.texto_secundario
        }
        binding.btnToggleFiltros.setTextColor(ContextCompat.getColor(requireContext(), colorRes))
    }

    private fun configurarChipsFacultades() {
        val group = binding.chipGroupFacultades
        group.removeAllViews()

        val zonaGuardada = viewModel.zonaActiva.value ?: "Todas"

        val opciones = listOf("Todas" to "Todas las zonas") +
                CampusZonas.ZONAS.map { it.id to it.nombreCorto }

        for ((idZona, etiqueta) in opciones) {
            val chip = Chip(requireContext()).apply {
                id = View.generateViewId()
                text = etiqueta
                tag = idZona
                isCheckable = true
                isChecked = idZona.equals(zonaGuardada, ignoreCase = true)
                textSize = 12f
            }
            group.addView(chip)
        }

        group.setOnCheckedStateChangeListener { chipGroup, checkedIds ->
            if (ignorarCambioZona) return@setOnCheckedStateChangeListener
            val idSeleccionado = checkedIds.firstOrNull()
            val zonaId = if (idSeleccionado != null) {
                chipGroup.findViewById<Chip>(idSeleccionado)?.tag?.toString() ?: "Todas"
            } else {
                "Todas"
            }
            viewModel.actualizarZona(zonaId)
            actualizarEstadoBotonFiltros()
        }
    }

    private fun configurarSelectorOrden() {
        val opcionesOrden = listOf(
            getString(R.string.orden_recientes),
            getString(R.string.orden_abiertos),
            getString(R.string.orden_az),
            getString(R.string.orden_calificacion),
            getString(R.string.orden_precio_menor)
        )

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

    private fun observarPublicacionesYFiltros() {
        viewModel.publicaciones.observe(viewLifecycleOwner) { ordenadas ->
            adapter.actualizarLista(ordenadas)
            val abiertasAhora = ordenadas.count { HorarioUtils.estaAbierto(it) }
            binding.tvContadorVendedores.text =
                getString(R.string.dir_contador_tiendas, ordenadas.size, abiertasAhora)
            binding.tvSinResultados.visibility = if (ordenadas.isEmpty()) View.VISIBLE else View.GONE

            val pendienteId = (activity as? MainActivity)?.publicacionPendienteDirectorioId
            if (pendienteId != null) {
                enfocarPublicacion(pendienteId)
            }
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

        viewModel.categoriaActiva.observe(viewLifecycleOwner) { catVm ->
            val group = binding.chipGroupCategorias
            for (i in 0 until group.childCount) {
                val chip = group.getChildAt(i) as? Chip ?: continue
                if (chip.tag?.toString().equals(catVm, ignoreCase = true) && !chip.isChecked) {
                    ignorarCambioCategoria = true
                    chip.isChecked = true
                    ignorarCambioCategoria = false
                    break
                }
            }
            actualizarEstadoBotonFiltros()
        }

        viewModel.zonaActiva.observe(viewLifecycleOwner) { zonaVm ->
            val group = binding.chipGroupFacultades
            for (i in 0 until group.childCount) {
                val chip = group.getChildAt(i) as? Chip ?: continue
                if (chip.tag?.toString().equals(zonaVm, ignoreCase = true) && !chip.isChecked) {
                    ignorarCambioZona = true
                    chip.isChecked = true
                    ignorarCambioZona = false
                    break
                }
            }
            actualizarEstadoBotonFiltros()
        }

        viewModel.precioMaximo.observe(viewLifecycleOwner) { precioVm ->
            val actual = binding.etPrecioMaximo.text?.toString()?.trim()?.toDoubleOrNull()
            if (actual != precioVm) {
                ignorarCambioPrecio = true
                val textoNuevo = if (precioVm == null) {
                    ""
                } else if (precioVm % 1.0 == 0.0) {
                    precioVm.toInt().toString()
                } else {
                    precioVm.toString()
                }
                binding.etPrecioMaximo.setText(textoNuevo)
                binding.etPrecioMaximo.setSelection(textoNuevo.length)
                ignorarCambioPrecio = false
            }
            actualizarEstadoBotonFiltros()
        }

        viewModel.cargando.observe(viewLifecycleOwner) { cargando ->
            binding.swipeRefreshDirectorio.isRefreshing = cargando
        }

        viewModel.error.observe(viewLifecycleOwner) { mensajeError ->
            if (!mensajeError.isNullOrBlank()) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.dir_error_cargar, mensajeError),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun enfocarPublicacion(pubId: String) {
        if (_binding == null) return
        val listaActual = viewModel.publicaciones.value ?: return
        val indice = listaActual.indexOfFirst { it.id == pubId }
        if (indice >= 0) {
            (activity as? MainActivity)?.publicacionPendienteDirectorioId = null
            binding.rvDirectorio.post {
                if (_binding == null) return@post
                (binding.rvDirectorio.layoutManager as? LinearLayoutManager)
                    ?.scrollToPositionWithOffset(indice, 16)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val pendienteId = (activity as? MainActivity)?.publicacionPendienteDirectorioId
        if (pendienteId != null) {
            enfocarPublicacion(pendienteId)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}