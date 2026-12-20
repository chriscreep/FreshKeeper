package com.example.freshkeeper_app

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.example.freshkeeper_app.com.example.freshkeeper_app.RecomendacionAdapter
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class home_fragment : Fragment() {

    private lateinit var viewPager: ViewPager2
    private lateinit var rvVencimientos: RecyclerView
    private val sliderHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val vencimientoHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var totalVencimientos = 0

    private val listaRecomendaciones = listOf(
        Recomendacion("Guarda las papas y cebollas por separado para evitar que se dañen rápido.", R.drawable.bg_food),
        Recomendacion("Envuelve las hojas verdes en papel absorbente para reducir la humedad.", R.drawable.bg_food2),
        Recomendacion("No guardes la leche en la puerta del refrigerador por los cambios de temperatura.", R.drawable.bg_food3),
        Recomendacion("Conserva los bananos a temperatura ambiente para evitar que se pongan negros.", R.drawable.bg_food4),
        Recomendacion("Congela el pan en bolsas herméticas para mantener su textura por más tiempo.", R.drawable.bg_food5),
        Recomendacion("Los cítricos duran más tiempo si se guardan en el cajón inferior del refrigerador.", R.drawable.bg_food6),
        Recomendacion("Mantén la heladera limpia, así evitas que residuos aceleren la descomposición.", R.drawable.bg_food7),
        Recomendacion("No guardes tomates en la nevera; mantenlos a temperatura ambiente para conservar sabor.", R.drawable.bg_food8),
        Recomendacion("Mantén los huevos en su caja original dentro del refrigerador para mayor duración.", R.drawable.bg_food9),
        Recomendacion("Guarda los productos lácteos en la parte central del refrigerador, no en la puerta.", R.drawable.bg_food11)
    )

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home_fragment_, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvVencimientos = view.findViewById(R.id.rvVencimientos)
        viewPager = view.findViewById(R.id.vpRecomendaciones)
        val tabLayout = view.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tlIndicador)
        val btnAgregar = view.findViewById<android.widget.Button>(R.id.btnAgregarHome)
        val btnVerMasVencimientos = view.findViewById<Button>(R.id.btnVerMasVencimientos)
        val tvMensajeVencimiento = view.findViewById<TextView>(R.id.tvMensajeVencimiento)
        val emptyVencimientos = view.findViewById<LinearLayout>(R.id.emptyVencimientos)
        val tvBadgeSemana = view.findViewById<TextView>(R.id.tvBadgeSemana)

        val abrirProximos: (View) -> Unit = {
            parentFragmentManager.beginTransaction()
                .setCustomAnimations(
                    R.anim.slide_in_right,
                    R.anim.fade_out,
                    R.anim.fade_in,
                    R.anim.slide_out_right
                )
                .replace(
                    R.id.frame_container,
                    estado_productos_fragment.newInstance(estado_productos_fragment.FILTRO_PROXIMOS)
                )
                .addToBackStack(null)
                .commit()
        }
        tvBadgeSemana.setOnClickListener(abrirProximos)
        btnVerMasVencimientos.setOnClickListener(abrirProximos)

        rvVencimientos.layoutManager = LinearLayoutManager(requireContext())
        rvVencimientos.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    vencimientoHandler.removeCallbacks(vencimientoScrollRunnable)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    reiniciarCarruselVencimientos()
                }
            }
            false
        }

        viewPager.adapter = RecomendacionAdapter(listaRecomendaciones)
        TabLayoutMediator(tabLayout, viewPager) { _, _ -> }.attach()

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
        inventoryViewModel.productos.observe(viewLifecycleOwner) { listaProductos ->
            val productosFinal = productosPorVencer(listaProductos)
            totalVencimientos = productosFinal.size

            if (productosFinal.isEmpty()) {
                tvMensajeVencimiento.text = "No hay productos por vencer esta semana"
                rvVencimientos.visibility = View.GONE
                btnVerMasVencimientos.visibility = View.GONE
                emptyVencimientos.visibility = View.VISIBLE
                vencimientoHandler.removeCallbacks(vencimientoScrollRunnable)
            } else {
                rvVencimientos.visibility = View.VISIBLE
                btnVerMasVencimientos.visibility = View.VISIBLE
                emptyVencimientos.visibility = View.GONE
                actualizarMensajeVencimiento(productosFinal.size)

                val params = rvVencimientos.layoutParams
                params.height = if (productosFinal.size > 3) {
                    (204 * resources.displayMetrics.density).toInt()
                } else {
                    ViewGroup.LayoutParams.WRAP_CONTENT
                }
                rvVencimientos.layoutParams = params

                reiniciarCarruselVencimientos()
            }

            rvVencimientos.adapter =
                ProductoRecyclerAdapter(productosFinal) { producto ->
                    abrirDetalleProducto(producto)
                }
        }
        inventoryViewModel.error.observe(viewLifecycleOwner) { msg ->
            if (!msg.isNullOrBlank()) {
                Toast.makeText(requireContext(), "Error: $msg", Toast.LENGTH_SHORT).show()
            }
        }
        inventoryViewModel.cargarProductos(uid)

        sliderHandler.postDelayed(sliderRunnable, 8000)
    }

    private val sliderRunnable = object : Runnable {
        override fun run() {
            if (::viewPager.isInitialized && listaRecomendaciones.isNotEmpty()) {
                val nextItem = (viewPager.currentItem + 1) % listaRecomendaciones.size
                viewPager.setCurrentItem(nextItem, true)
                sliderHandler.postDelayed(this, 8000)
            }
        }
    }

    private val vencimientoScrollRunnable = object : Runnable {
        override fun run() {
            if (::rvVencimientos.isInitialized && totalVencimientos > 3) {
                val lm = rvVencimientos.layoutManager as? LinearLayoutManager
                if (lm != null) {
                    val first = lm.findFirstVisibleItemPosition().coerceAtLeast(0)
                    val nextPos = if (first + 3 >= totalVencimientos) 0 else first + 1
                    val smoothScroller = object : LinearSmoothScroller(rvVencimientos.context) {
                        override fun getVerticalSnapPreference(): Int = SNAP_TO_START
                    }
                    smoothScroller.targetPosition = nextPos
                    lm.startSmoothScroll(smoothScroller)
                }
                vencimientoHandler.postDelayed(this, 5000)
            }
        }
    }

    private fun reiniciarCarruselVencimientos() {
        vencimientoHandler.removeCallbacks(vencimientoScrollRunnable)
        if (totalVencimientos > 3) {
            vencimientoHandler.postDelayed(vencimientoScrollRunnable, 5000)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        sliderHandler.removeCallbacks(sliderRunnable)
        vencimientoHandler.removeCallbacks(vencimientoScrollRunnable)
    }

    private fun actualizarMensajeVencimiento(cantidad: Int) {
        val textoBase = if (cantidad == 1) {
            "¡Cocina algo increíble con este 1 alimento!"
        } else {
            "¡Cocina algo increíble con estos $cantidad alimentos!"
        }
        val spannable = SpannableStringBuilder(textoBase)

        val numeroStr = cantidad.toString()
        val inicio = textoBase.indexOf(numeroStr)
        val fin = inicio + numeroStr.length

        if (inicio != -1) {
            spannable.setSpan(
                ForegroundColorSpan(Color.parseColor("#E67E22")),
                inicio, fin, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            spannable.setSpan(
                StyleSpan(Typeface.BOLD),
                inicio, fin, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        view?.findViewById<TextView>(R.id.tvMensajeVencimiento)?.text = spannable
    }

    private fun abrirDetalleProducto(producto: Producto) {
        val fragment = verproducto_fragment().apply {
            arguments = Bundle().apply {
                putString("docId", producto.docId)
                putString("nombre", producto.nombre)
                putString("categoria", producto.categoria)
                putString("fecha_compra", producto.fechaCompra)
                putString("fecha_vencimiento", producto.fechaVencimiento)
                putString("lote", producto.lote)
                putInt("cantidad", producto.cantidad)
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
}

private fun productosPorVencer(productos: List<Producto>): List<Producto> {
    val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    val hoy = LocalDate.now()

    return productos.mapNotNull { producto ->
        try {
            val fechaV = LocalDate.parse(producto.fechaVencimiento, formatter)
            val dias = ChronoUnit.DAYS.between(hoy, fechaV)
            if (dias in 0..7) producto to dias else null
        } catch (_: Exception) {
            null
        }
    }.sortedBy { it.second }.map { it.first }
}

data class Recomendacion(
    val texto: String,
    val imagenResId: Int
)
