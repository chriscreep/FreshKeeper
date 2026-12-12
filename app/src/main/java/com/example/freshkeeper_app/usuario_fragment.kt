package com.example.freshkeeper_app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.cardview.widget.CardView
import androidx.fragment.app.Fragment
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.time.LocalDate
import kotlin.math.roundToInt

class usuario_fragment : Fragment() {

    private val db = FirebaseFirestore.getInstance()
    private lateinit var tvCountTotal: TextView
    private lateinit var tvCountVigentes: TextView
    private lateinit var tvCountProximos: TextView
    private lateinit var tvCountVencidos: TextView
    private lateinit var tvEmailUsuario: TextView
    private lateinit var tvEstadoDespensa: TextView

    private lateinit var donutEstadoInventario: InventoryStatusDonutView
    private lateinit var tvLegendVigentes: TextView
    private lateinit var tvLegendProximos: TextView
    private lateinit var tvLegendVencidos: TextView
    private lateinit var chartCategorias: CategoryBarChartView

    private lateinit var cardConsumoDesperdicio: CardView
    private lateinit var tvResumenConsumoDetalle: TextView
    private lateinit var pbConsumoRatio: ProgressBar
    private lateinit var tvConsumidosStat: TextView
    private lateinit var tvDesperdiciadosStat: TextView

    private var productosListener: ListenerRegistration? = null
    private var historialListener: ListenerRegistration? = null

    private var ultimosProductos: List<Producto> = emptyList()
    private var ultimosConsumidos: Int = 0
    private var ultimosDesperdiciados: Int = 0

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_usuario_fragment, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvEmailUsuario = view.findViewById(R.id.txtgmial)
        tvCountTotal = view.findViewById(R.id.countProducts)
        tvCountVigentes = view.findViewById(R.id.countVigentes)
        tvCountProximos = view.findViewById(R.id.countProximos)
        tvCountVencidos = view.findViewById(R.id.countProdVen)
        tvEstadoDespensa = view.findViewById(R.id.tvEstadoDespensa)

        donutEstadoInventario = view.findViewById(R.id.donutEstadoInventario)
        tvLegendVigentes = view.findViewById(R.id.tvLegendVigentes)
        tvLegendProximos = view.findViewById(R.id.tvLegendProximos)
        tvLegendVencidos = view.findViewById(R.id.tvLegendVencidos)
        chartCategorias = view.findViewById(R.id.chartCategorias)

        cardConsumoDesperdicio = view.findViewById(R.id.cardConsumoDesperdicio)
        tvResumenConsumoDetalle = view.findViewById(R.id.tvResumenConsumoDetalle)
        pbConsumoRatio = view.findViewById(R.id.pbConsumoRatio)
        tvConsumidosStat = view.findViewById(R.id.tvConsumidosStat)
        tvDesperdiciadosStat = view.findViewById(R.id.tvDesperdiciadosStat)

        view.findViewById<View>(R.id.cardKpiTotal).setOnClickListener {
            abrirSeccion(estado_productos_fragment.newInstance(estado_productos_fragment.FILTRO_TODOS))
        }
        view.findViewById<View>(R.id.cardKpiVigentes).setOnClickListener {
            abrirSeccion(estado_productos_fragment.newInstance(estado_productos_fragment.FILTRO_VIGENTES))
        }
        view.findViewById<View>(R.id.cardKpiProximos).setOnClickListener {
            abrirSeccion(estado_productos_fragment.newInstance(estado_productos_fragment.FILTRO_PROXIMOS))
        }
        view.findViewById<View>(R.id.cardKpiVencidos).setOnClickListener {
            abrirSeccion(papelera_fragment())
        }
        view.findViewById<View>(R.id.cardProximosPerfil).setOnClickListener {
            abrirSeccion(estado_productos_fragment.newInstance(estado_productos_fragment.FILTRO_PROXIMOS))
        }
        view.findViewById<View>(R.id.cardPapeleraPerfil).setOnClickListener {
            abrirSeccion(papelera_fragment())
        }
        view.findViewById<View>(R.id.btnAjustesHeader).setOnClickListener {
            abrirSeccion(ajustes_fragment())
        }
        view.findViewById<View>(R.id.cardAjustesPerfil).setOnClickListener {
            abrirSeccion(ajustes_fragment())
        }

        val currentUser = FirebaseAuth.getInstance().currentUser
        tvEmailUsuario.text = currentUser?.email ?: "Usuario desconocido"
        if (currentUser != null) {
            escucharEstadisticas(currentUser.uid)
        } else {
            renderizarEstadisticas()
        }

        val btnCerrarSesion = view.findViewById<Button>(R.id.btnCerrarSesion)
        btnCerrarSesion.setOnClickListener {
            FirebaseAuth.getInstance().signOut()
            cancelarTodasLasAlarmas()

            val intent = Intent(requireContext(), MainActivity::class.java)
            startActivity(intent)
            activity?.finish()
        }
    }

    private fun escucharEstadisticas(uid: String) {
        val userRef = db.collection("usuarios").document(uid)

        productosListener = userRef.collection("productos")
            .addSnapshotListener { snapshot, error ->
                if (!isAdded) return@addSnapshotListener
                if (error != null) {
                    Toast.makeText(requireContext(), "Error de red", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    ultimosProductos = PapeleraPolicy.depurarVencidosDe15Dias(snapshot)
                    renderizarEstadisticas()
                }
            }

        historialListener = userRef.collection("historial_inventario")
            .addSnapshotListener { snapshot, error ->
                if (!isAdded || error != null || snapshot == null) return@addSnapshotListener

                var consumidos = 0
                var desperdiciados = 0
                for (doc in snapshot.documents) {
                    when (doc.getString("tipo")?.trim()?.lowercase()) {
                        "consumido" -> consumidos++
                        "desperdiciado" -> desperdiciados++
                    }
                }
                ultimosConsumidos = consumidos
                ultimosDesperdiciados = desperdiciados
                renderizarEstadisticas()
            }
    }

    private fun renderizarEstadisticas() {
        val stats = InventoryStatsCalculator.calculate(
            productos = ultimosProductos,
            hoy = LocalDate.now(),
            consumidos = ultimosConsumidos,
            desperdiciados = ultimosDesperdiciados
        )

        tvCountTotal.text = stats.total.toString()
        tvCountVigentes.text = stats.vigentes.toString()
        tvCountProximos.text = stats.proximosAVencer.toString()
        tvCountVencidos.text = stats.vencidos.toString()

        donutEstadoInventario.setData(stats.vigentes, stats.proximosAVencer, stats.vencidos)

        val baseEstado = (stats.vigentes + stats.proximosAVencer + stats.vencidos).coerceAtLeast(1)
        val pctVigentes = if (stats.total == 0) 0 else ((stats.vigentes * 100f) / baseEstado).roundToInt()
        val pctProximos = if (stats.total == 0) 0 else ((stats.proximosAVencer * 100f) / baseEstado).roundToInt()
        val pctVencidos = if (stats.total == 0) 0 else ((stats.vencidos * 100f) / baseEstado).roundToInt()

        tvLegendVigentes.text = "Vigentes: ${stats.vigentes} ($pctVigentes%)"
        tvLegendProximos.text = "Próximos a vencer: ${stats.proximosAVencer} ($pctProximos%)"
        tvLegendVencidos.text = "Vencidos: ${stats.vencidos} ($pctVencidos%)"

        chartCategorias.setData(stats.porCategoria)

        if (stats.tieneHistorialConsumo) {
            cardConsumoDesperdicio.visibility = View.VISIBLE
            val totalMov = stats.consumidos + stats.desperdiciados
            val pctConsumido = ((stats.consumidos * 100f) / totalMov).roundToInt()
            val pctDesperdicio = 100 - pctConsumido

            pbConsumoRatio.progress = pctConsumido
            tvConsumidosStat.text = "Consumidos: ${stats.consumidos} ($pctConsumido%)"
            tvDesperdiciadosStat.text = "Desperdiciados: ${stats.desperdiciados} ($pctDesperdicio%)"
            tvResumenConsumoDetalle.text =
                "Basado en $totalMov registros reales de baja en tu despensa."
        } else {
            cardConsumoDesperdicio.visibility = View.GONE
        }

        tvEstadoDespensa.text = when {
            stats.total == 0 ->
                "Agrega tus primeros alimentos para empezar a controlar su frescura."
            stats.vencidos > 0 ->
                "Inventario: ${stats.total} registro(s) (${stats.totalUnidades} uds.). Tienes ${stats.vencidos} vencido(s) y ${stats.proximosAVencer} próximo(s) a vencer."
            stats.proximosAVencer > 0 ->
                "Inventario: ${stats.total} registro(s) (${stats.totalUnidades} uds.). ${stats.proximosAVencer} vence(n) en los próximos 7 días."
            else ->
                "¡Excelente! Tienes ${stats.total} registro(s) (${stats.totalUnidades} uds.) y todos están vigentes."
        }
    }

    private fun abrirSeccion(fragment: Fragment) {
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                R.anim.slide_in_right,
                R.anim.fade_out,
                R.anim.fade_in,
                R.anim.slide_out_right
            )
            .replace(R.id.frame_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        productosListener?.remove()
        historialListener?.remove()
    }

    private fun cancelarTodasLasAlarmas() {
        val alarmManager = requireContext().getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(requireContext(), NotificacionReceiver::class.java)

        val productosRef = db.collection("productos")
        productosRef.get().addOnSuccessListener { documents ->
            if (!isAdded) return@addOnSuccessListener
            for (document in documents) {
                val id = document.getString("Id_nombre")?.hashCode() ?: continue
                val pendingIntent = PendingIntent.getBroadcast(
                    requireContext(), id, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.cancel(pendingIntent)
            }
        }
    }
}
