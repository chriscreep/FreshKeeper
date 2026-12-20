package com.example.freshkeeper_app

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class papelera_fragment : Fragment() {

    private lateinit var rvPapelera: RecyclerView
    private lateinit var emptyLayout: LinearLayout
    private lateinit var tvContadorPapelera: TextView
    private lateinit var inventoryViewModel: InventoryViewModel

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_papelera_fragment, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvPapelera = view.findViewById(R.id.rvPapelera)
        emptyLayout = view.findViewById(R.id.emptyPapeleraLayout)
        tvContadorPapelera = view.findViewById(R.id.tvContadorPapelera)

        view.findViewById<ImageView>(R.id.btnVolverPapelera).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Toast.makeText(requireContext(), "Inicia sesión para ver la papelera", Toast.LENGTH_SHORT).show()
            return
        }

        inventoryViewModel = ViewModelProvider(requireActivity())[InventoryViewModel::class.java]
        inventoryViewModel.productos.observe(viewLifecycleOwner) { productosActivosYRecientes ->
            val enPapelera = productosActivosYRecientes
                .filter { PapeleraPolicy.estaEnPapelera(it.fechaVencimiento) }
                .sortedBy { PapeleraPolicy.diasRestantesEnPapelera(it.fechaVencimiento) }

            tvContadorPapelera.text =
                if (enPapelera.size == 1) "1 vencido" else "${enPapelera.size} vencidos"

            if (enPapelera.isEmpty()) {
                rvPapelera.visibility = View.GONE
                emptyLayout.visibility = View.VISIBLE
            } else {
                rvPapelera.visibility = View.VISIBLE
                emptyLayout.visibility = View.GONE
                rvPapelera.adapter = PapeleraAdapter(
                    items = enPapelera,
                    onRecuperar = { producto -> abrirSelectorRecuperacion(uid, producto) },
                    onEliminarDefinitivo = { producto -> confirmarEliminacionDefinitiva(uid, producto) }
                )
            }
        }
        inventoryViewModel.error.observe(viewLifecycleOwner) { msg ->
            if (!msg.isNullOrBlank()) {
                Toast.makeText(requireContext(), "Error al cargar la papelera", Toast.LENGTH_SHORT).show()
            }
        }
        inventoryViewModel.cargarProductos(uid)
    }

    private fun abrirSelectorRecuperacion(uid: String, producto: Producto) {
        val calendar = Calendar.getInstance()
        val datePicker = DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val calElegida = Calendar.getInstance().apply { set(year, month, dayOfMonth) }
                val nuevaFecha = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(calElegida.time)
                recuperarProducto(uid, producto, nuevaFecha)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
        // Solo permite fechas desde hoy en adelante para sacarlo de la papelera
        datePicker.datePicker.minDate = System.currentTimeMillis() - 1000L
        datePicker.setTitle("Nueva fecha para ${producto.nombre}")
        datePicker.show()
    }

    private fun recuperarProducto(uid: String, producto: Producto, nuevaFecha: String) {
        val safeContext = requireContext().applicationContext
        InventoryRepository.recuperarProducto(
            uid = uid,
            docId = producto.docId,
            nuevaFechaVencimiento = nuevaFecha,
            onSuccess = {
                if (isAdded) {
                    inventoryViewModel.recargarTrasCambio(uid)
                }
                Toast.makeText(
                    safeContext,
                    "${producto.nombre} recuperado con fecha $nuevaFecha",
                    Toast.LENGTH_SHORT
                ).show()
                try {
                    programarNotificacion(producto.nombre, nuevaFecha, safeContext, producto.categoria)
                } catch (_: Exception) { }
            },
            onError = { e ->
                if (isAdded) {
                    Toast.makeText(requireContext(), "Error al recuperar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun confirmarEliminacionDefinitiva(uid: String, producto: Producto) {
        AlertDialog.Builder(requireContext())
            .setTitle("Eliminar definitivamente")
            .setMessage("¿Deseas eliminar \"${producto.nombre}\" del sistema ahora?")
            .setPositiveButton("Registrar desperdicio y eliminar") { _, _ ->
                val mov = MovimientoInventario(
                    productoId = producto.docId,
                    productoNombre = producto.nombre,
                    tipo = "desperdiciado",
                    cantidad = producto.cantidad,
                    lote = producto.lote
                )
                InventoryRepository.eliminarProducto(
                    uid = uid,
                    docId = producto.docId,
                    movimiento = mov,
                    onSuccess = {
                        if (isAdded) {
                            inventoryViewModel.recargarTrasCambio(uid)
                            Toast.makeText(requireContext(), "Producto eliminado de la papelera", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onError = { e ->
                        if (isAdded) {
                            Toast.makeText(requireContext(), "Error al eliminar: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
            .setNeutralButton("Solo eliminar") { _, _ ->
                InventoryRepository.eliminarProducto(
                    uid = uid,
                    docId = producto.docId,
                    movimiento = null,
                    onSuccess = {
                        if (isAdded) {
                            inventoryViewModel.recargarTrasCambio(uid)
                            Toast.makeText(requireContext(), "Producto eliminado de la papelera", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onError = { e ->
                        if (isAdded) {
                            Toast.makeText(requireContext(), "Error al eliminar: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}

private class PapeleraAdapter(
    private val items: List<Producto>,
    private val onRecuperar: (Producto) -> Unit,
    private val onEliminarDefinitivo: (Producto) -> Unit
) : RecyclerView.Adapter<PapeleraAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imgIcono: ImageView = view.findViewById(R.id.imgIconoPapelera)
        val tvNombre: TextView = view.findViewById(R.id.tvNombrePapelera)
        val tvMeta: TextView = view.findViewById(R.id.tvMetaPapelera)
        val tvFechaVencio: TextView = view.findViewById(R.id.tvFechaVencioPapelera)
        val tvDiasRestantes: TextView = view.findViewById(R.id.tvDiasPapelera)
        val btnRecuperar: TextView = view.findViewById(R.id.btnRecuperarProducto)
        val btnEliminarYa: ImageButton = view.findViewById(R.id.btnEliminarDefinitivo)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_papelera, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val producto = items[position]

        holder.tvNombre.text = producto.nombre
        val cat = producto.categoria.ifBlank { "Sin categoría" }
        holder.tvMeta.text = buildString {
            append(cat)
            append(" • Cant: ${producto.cantidad.coerceAtLeast(1)}")
            if (producto.lote.isNotBlank()) append(" • Lote: ${producto.lote}")
        }
        holder.tvFechaVencio.text = "Venció el: ${producto.fechaVencimiento}"

        val diasRestantes = PapeleraPolicy.diasRestantesEnPapelera(producto.fechaVencimiento)
        holder.tvDiasRestantes.text = when (diasRestantes) {
            1L -> "Queda 1 día"
            else -> "Quedan ${diasRestantes}d"
        }

        holder.imgIcono.setImageResource(obtenerIconoCategoria(producto.categoria))
        holder.btnRecuperar.setOnClickListener { onRecuperar(producto) }
        holder.btnEliminarYa.setOnClickListener { onEliminarDefinitivo(producto) }
    }

    override fun getItemCount(): Int = items.size

    private fun obtenerIconoCategoria(categoria: String): Int {
        val normalizada = Normalizer.normalize(categoria.trim().lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return when (normalizada) {
            "carnes y proteinas" -> R.drawable.ic_proteina
            "aceites y condimentos" -> R.drawable.ic_condimentos
            "granos y cereales" -> R.drawable.ic_granos
            "enlatados" -> R.drawable.ic_enlatados
            "salsas y aderezos" -> R.drawable.ic_aderezos
            "frutas y verduras" -> R.drawable.ic_vegetales
            "snacks" -> R.drawable.ic_snacks
            "otros..." -> R.drawable.ic_otros
            else -> R.drawable.ic_todos
        }
    }
}
