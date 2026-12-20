package com.example.freshkeeper_app

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.Normalizer

class productos_fragment : Fragment() {

    companion object {
        private const val PAGE_SIZE = 10
    }

    private lateinit var listView: ListView
    private lateinit var searchEditText: EditText
    private lateinit var btnClearSearch: ImageView
    private lateinit var emptyLayout: LinearLayout
    private lateinit var tvEmptyTitle: TextView
    private lateinit var tvEmptySubtitle: TextView
    private lateinit var tvSubtituloProductos: TextView
    private lateinit var btnCargarMas: Button

    private var adapter: ProductoAdapter? = null
    private var listaProductos = mutableListOf<Producto>()
    private var listaActual = mutableListOf<Producto>()
    private var categoriaFiltro: String? = null
    private var categoriaSeleccionada: LinearLayout? = null
    private var limiteVisible: Int = PAGE_SIZE

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_productos_fragment, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        listView = view.findViewById(R.id.listview)
        searchEditText = view.findViewById(R.id.txtcorreoelectronico2)
        btnClearSearch = view.findViewById(R.id.btnClearSearch)
        emptyLayout = view.findViewById(R.id.emptyProductsLayout)
        tvEmptyTitle = view.findViewById(R.id.tvEmptyTitle)
        tvEmptySubtitle = view.findViewById(R.id.tvEmptySubtitle)
        tvSubtituloProductos = view.findViewById(R.id.tvSubtituloProductos)

        val footerView = layoutInflater.inflate(R.layout.item_cargar_mas, listView, false)
        btnCargarMas = footerView.findViewById(R.id.btnCargarMas)
        btnCargarMas.visibility = View.GONE
        listView.addFooterView(footerView, null, false)

        val newAdapter = ProductoAdapter(requireContext(), mutableListOf())
        adapter = newAdapter
        listView.adapter = newAdapter

        btnCargarMas.setOnClickListener {
            limiteVisible += PAGE_SIZE
            actualizarPaginaVisible()
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val productoSeleccionado = adapter?.getItem(position) as? Producto
                ?: return@setOnItemClickListener
            val fragment = verproducto_fragment().apply {
                arguments = Bundle().apply {
                    putString("docId", productoSeleccionado.docId)
                    putString("nombre", productoSeleccionado.nombre)
                    putString("categoria", productoSeleccionado.categoria)
                    putString("fecha_compra", productoSeleccionado.fechaCompra)
                    putString("fecha_vencimiento", productoSeleccionado.fechaVencimiento)
                    putString("lote", productoSeleccionado.lote)
                    putInt("cantidad", productoSeleccionado.cantidad)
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

        val catTodos = view.findViewById<LinearLayout>(R.id.catTodos)
        val catProteinas = view.findViewById<LinearLayout>(R.id.catProteinas)
        val catCondimentos = view.findViewById<LinearLayout>(R.id.catCondimentos)
        val catGranos = view.findViewById<LinearLayout>(R.id.catGranos)
        val catEnlatados = view.findViewById<LinearLayout>(R.id.catEnlatados)
        val catAderezos = view.findViewById<LinearLayout>(R.id.catAderezos)
        val catFrutas = view.findViewById<LinearLayout>(R.id.catFrutas)
        val catSnacks = view.findViewById<LinearLayout>(R.id.catSnacks)
        val catOtros = view.findViewById<LinearLayout>(R.id.catOtros)

        val categoriasMap = listOf(
            catTodos to null,
            catProteinas to "Carnes y proteínas",
            catCondimentos to "Aceites y condimentos",
            catGranos to "Granos y cereales",
            catEnlatados to "Enlatados",
            catAderezos to "Salsas y aderezos",
            catFrutas to "Frutas y verduras",
            catSnacks to "Snacks",
            catOtros to "Otros..."
        )

        marcarCategoriaSeleccionada(catTodos)

        categoriasMap.forEach { (layout, categoriaNombre) ->
            layout.setOnClickListener {
                categoriaFiltro = categoriaNombre
                marcarCategoriaSeleccionada(layout)
                aplicarFiltros()
            }
        }

        btnClearSearch.setOnClickListener {
            searchEditText.text.clear()
        }

        val btnAgregar = view.findViewById<ImageView>(R.id.btniragregar)
        btnAgregar.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    R.anim.slide_in_up,
                    R.anim.fade_out,
                    R.anim.fade_in,
                    R.anim.slide_out_down
                )
                .replace(R.id.frame_container, Agregarproducto_fragment())
                .addToBackStack(null)
                .commit()
        }

        val currentUser = FirebaseAuth.getInstance().currentUser

        if (currentUser == null) {
            Toast.makeText(requireContext(), "Inicia sesión para ver tus productos", Toast.LENGTH_SHORT).show()
            return
        }

        val uid = currentUser.uid

        val inventoryViewModel = ViewModelProvider(requireActivity())[InventoryViewModel::class.java]
        inventoryViewModel.productos.observe(viewLifecycleOwner) { depurados ->
            listaProductos.clear()
            listaProductos.addAll(
                depurados.filter { !PapeleraPolicy.estaEnPapelera(it.fechaVencimiento) }
            )
            aplicarFiltros()
        }
        inventoryViewModel.error.observe(viewLifecycleOwner) { msg ->
            if (!msg.isNullOrBlank()) {
                Toast.makeText(requireContext(), "Error al obtener productos: $msg", Toast.LENGTH_SHORT).show()
            }
        }
        inventoryViewModel.cargarProductos(uid)

        setupSearch()
    }

    private fun String.normalizar(): String {
        val normalized = Normalizer.normalize(this.trim().lowercase(), Normalizer.Form.NFD)
        return normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    private fun aplicarFiltros() {
        val query = searchEditText.text.toString().trim().normalizar()
        val targetCat = categoriaFiltro?.normalizar()

        val filtrados = listaProductos.filter { producto ->
            val coincideCategoria = targetCat == null || producto.categoria.normalizar() == targetCat
            val coincideBusqueda = query.isEmpty() ||
                producto.nombre.normalizar().contains(query) ||
                producto.categoria.normalizar().contains(query) ||
                producto.lote.normalizar().contains(query)
            coincideCategoria && coincideBusqueda
        }
        listaActual = ordenarPorPrioridadVencimiento(filtrados).toMutableList()
        limiteVisible = PAGE_SIZE

        actualizarPaginaVisible()

        val total = listaActual.size
        tvSubtituloProductos.text = if (total == 1) "1 producto activo" else "$total productos activos"

        if (listaActual.isEmpty()) {
            listView.visibility = View.GONE
            emptyLayout.visibility = View.VISIBLE
            if (listaProductos.isEmpty()) {
                tvEmptyTitle.text = "Tu despensa está vacía"
                tvEmptySubtitle.text = "Toca el botón + para registrar tu primer alimento y recibir alertas."
            } else {
                tvEmptyTitle.text = "Sin resultados"
                tvEmptySubtitle.text = "No encontramos productos con ese filtro o búsqueda."
            }
        } else {
            listView.visibility = View.VISIBLE
            emptyLayout.visibility = View.GONE
        }
    }

    private fun actualizarPaginaVisible() {
        val visibles = listaActual.take(limiteVisible)
        adapter?.updateList(visibles)
        val restantes = (listaActual.size - visibles.size).coerceAtLeast(0)
        if (restantes > 0) {
            btnCargarMas.visibility = View.VISIBLE
            btnCargarMas.text = "Cargar más ($restantes restantes)"
        } else {
            btnCargarMas.visibility = View.GONE
        }
    }

    private fun marcarCategoriaSeleccionada(layout: LinearLayout) {
        val root = view ?: return
        val categorias = listOf(
            root.findViewById<LinearLayout>(R.id.catTodos),
            root.findViewById<LinearLayout>(R.id.catProteinas),
            root.findViewById<LinearLayout>(R.id.catCondimentos),
            root.findViewById<LinearLayout>(R.id.catGranos),
            root.findViewById<LinearLayout>(R.id.catEnlatados),
            root.findViewById<LinearLayout>(R.id.catAderezos),
            root.findViewById<LinearLayout>(R.id.catFrutas),
            root.findViewById<LinearLayout>(R.id.catSnacks),
            root.findViewById<LinearLayout>(R.id.catOtros)
        )

        categorias.forEach {
            it?.setBackgroundResource(R.drawable.bg_categoria_normal)
        }

        layout.setBackgroundResource(R.drawable.bg_categoria_selected)
        categoriaSeleccionada = layout
    }

    private fun setupSearch() {
        searchEditText.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {}
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                btnClearSearch.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                aplicarFiltros()
            }
        })
    }
}
