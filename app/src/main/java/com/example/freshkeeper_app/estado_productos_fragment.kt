package com.example.freshkeeper_app

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.google.firebase.auth.FirebaseAuth

class estado_productos_fragment : Fragment() {

    companion object {
        const val ARG_FILTRO = "filtro_estado"
        const val FILTRO_PROXIMOS = "proximos"
        const val FILTRO_VIGENTES = "vigentes"
        const val FILTRO_TODOS = "todos"
        private const val PAGE_SIZE = 10

        fun newInstance(filtro: String): estado_productos_fragment {
            return estado_productos_fragment().apply {
                arguments = Bundle().apply { putString(ARG_FILTRO, filtro) }
            }
        }
    }

    private lateinit var listView: ListView
    private lateinit var emptyLayout: LinearLayout
    private lateinit var tvTituloEstado: TextView
    private lateinit var tvContadorEstado: TextView
    private lateinit var tvEmptyTitulo: TextView
    private lateinit var tvEmptyDesc: TextView
    private lateinit var tabProximos: TextView
    private lateinit var tabVigentes: TextView
    private lateinit var tabTodos: TextView
    private lateinit var btnCargarMas: Button

    private var adapter: ProductoAdapter? = null
    private var todosLosProductos: List<Producto> = emptyList()
    private var filtradosActuales: List<Producto> = emptyList()
    private var filtroActual: String = FILTRO_PROXIMOS
    private var limiteVisible: Int = PAGE_SIZE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        filtroActual = arguments?.getString(ARG_FILTRO) ?: FILTRO_PROXIMOS
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_estado_productos, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        listView = view.findViewById(R.id.lvEstadoProductos)
        emptyLayout = view.findViewById(R.id.emptyEstadoLayout)
        tvTituloEstado = view.findViewById(R.id.tvTituloEstado)
        tvContadorEstado = view.findViewById(R.id.tvContadorEstado)
        tvEmptyTitulo = view.findViewById(R.id.tvEmptyEstadoTitulo)
        tvEmptyDesc = view.findViewById(R.id.tvEmptyEstadoDesc)
        tabProximos = view.findViewById(R.id.tabProximos)
        tabVigentes = view.findViewById(R.id.tabVigentes)
        tabTodos = view.findViewById(R.id.tabTodosEstado)

        view.findViewById<ImageView>(R.id.btnVolverEstado).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        val footerView = layoutInflater.inflate(R.layout.item_cargar_mas, listView, false)
        btnCargarMas = footerView.findViewById(R.id.btnCargarMas)
        btnCargarMas.visibility = View.GONE
        listView.addFooterView(footerView, null, false)

        val nuevoAdapter = ProductoAdapter(requireContext(), mutableListOf())
        adapter = nuevoAdapter
        listView.adapter = nuevoAdapter

        btnCargarMas.setOnClickListener {
            limiteVisible += PAGE_SIZE
            actualizarPaginaVisible()
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val item = adapter?.getItem(position) as? Producto ?: return@setOnItemClickListener
            val fragment = verproducto_fragment().apply {
                arguments = Bundle().apply {
                    putString("docId", item.docId)
                    putString("nombre", item.nombre)
                    putString("categoria", item.categoria)
                    putString("fecha_compra", item.fechaCompra)
                    putString("fecha_vencimiento", item.fechaVencimiento)
                    putString("lote", item.lote)
                    putInt("cantidad", item.cantidad)
                }
            }
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    R.anim.slide_in_up,
                    R.anim.fade_out,
                    R.anim.fade_in,
                    R.anim.slide_out_down
                )
                .replace(R.id.frame_container, fragment)
                .addToBackStack(null)
                .commit()
        }

        tabProximos.setOnClickListener {
            filtroActual = FILTRO_PROXIMOS
            aplicarFiltro()
        }
        tabVigentes.setOnClickListener {
            filtroActual = FILTRO_VIGENTES
            aplicarFiltro()
        }
        tabTodos.setOnClickListener {
            filtroActual = FILTRO_TODOS
            aplicarFiltro()
        }

        actualizarTabs()

        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Toast.makeText(requireContext(), "Inicia sesión para ver tus productos", Toast.LENGTH_SHORT).show()
            return
        }

        val inventoryViewModel = ViewModelProvider(requireActivity())[InventoryViewModel::class.java]
        inventoryViewModel.productos.observe(viewLifecycleOwner) { productos ->
            todosLosProductos = productos
            aplicarFiltro()
        }
        inventoryViewModel.error.observe(viewLifecycleOwner) { msg ->
            if (!msg.isNullOrBlank()) {
                Toast.makeText(requireContext(), "Error al cargar productos", Toast.LENGTH_SHORT).show()
            }
        }
        inventoryViewModel.cargarProductos(uid)
    }

    private fun actualizarTabs() {
        val ctx = requireContext()
        val tabs = listOf(
            tabProximos to FILTRO_PROXIMOS,
            tabVigentes to FILTRO_VIGENTES,
            tabTodos to FILTRO_TODOS
        )
        tabs.forEach { (tv, key) ->
            if (key == filtroActual) {
                tv.setBackgroundResource(R.drawable.bg_categoria_selected)
                tv.setTextColor(ContextCompat.getColor(ctx, R.color.green_dark))
            } else {
                tv.setBackgroundResource(R.drawable.bg_categoria_normal)
                tv.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
            }
        }

        tvTituloEstado.text = when (filtroActual) {
            FILTRO_PROXIMOS -> "Pronto a vencer"
            FILTRO_VIGENTES -> "Productos vigentes"
            else -> "Todos registrados"
        }
    }

    private fun aplicarFiltro() {
        actualizarTabs()

        val filtrados = when (filtroActual) {
            FILTRO_PROXIMOS -> todosLosProductos.filter {
                calcularDiasRestantes(it.fechaVencimiento) in 0L..7L
            }
            FILTRO_VIGENTES -> todosLosProductos.filter {
                calcularDiasRestantes(it.fechaVencimiento) > 7L
            }
            else -> todosLosProductos
        }
        filtradosActuales = ordenarPorPrioridadVencimiento(filtrados)
        limiteVisible = PAGE_SIZE
        actualizarPaginaVisible()

        tvContadorEstado.text =
            if (filtradosActuales.size == 1) "1 producto" else "${filtradosActuales.size} productos"

        if (filtradosActuales.isEmpty()) {
            listView.visibility = View.GONE
            emptyLayout.visibility = View.VISIBLE
            when (filtroActual) {
                FILTRO_PROXIMOS -> {
                    tvEmptyTitulo.text = "Nada vence pronto"
                    tvEmptyDesc.text = "No tienes alimentos que venzan en los próximos 7 días."
                }
                FILTRO_VIGENTES -> {
                    tvEmptyTitulo.text = "Sin productos vigentes"
                    tvEmptyDesc.text = "Agrega alimentos con más de 7 días de vida útil para verlos aquí."
                }
                else -> {
                    tvEmptyTitulo.text = "Sin productos registrados"
                    tvEmptyDesc.text = "Tu inventario está vacío por el momento."
                }
            }
        } else {
            listView.visibility = View.VISIBLE
            emptyLayout.visibility = View.GONE
        }
    }

    private fun actualizarPaginaVisible() {
        val visibles = filtradosActuales.take(limiteVisible)
        adapter?.updateList(visibles)
        val restantes = (filtradosActuales.size - visibles.size).coerceAtLeast(0)
        if (restantes > 0) {
            btnCargarMas.visibility = View.VISIBLE
            btnCargarMas.text = "Cargar más ($restantes restantes)"
        } else {
            btnCargarMas.visibility = View.GONE
        }
    }
}
