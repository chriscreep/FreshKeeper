package com.example.freshkeeper_app

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class ProductoAdapter(
    private val context: Context,
    private var productos: MutableList<Producto>
) : BaseAdapter() {

    override fun getCount(): Int = productos.size

    override fun getItem(position: Int): Any = productos[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.item_producto, parent, false)

        val imgIcono = view.findViewById<ImageView>(R.id.imgIcono)
        val txtNombre = view.findViewById<TextView>(R.id.txtNombre)
        val txtCategoria = view.findViewById<TextView>(R.id.txtCategoria)
        val txtFechaVencimiento = view.findViewById<TextView>(R.id.txtFechaVencimiento)
        val imgEstado = view.findViewById<ImageView>(R.id.imgEstado)
        val tvEstadoTexto = view.findViewById<TextView>(R.id.tvEstadoTexto)
        val badgeEstado = view.findViewById<LinearLayout>(R.id.badgeEstado)

        val producto = productos[position]

        txtNombre.text = producto.nombre
        val cantidad = producto.cantidad.coerceAtLeast(1)
        val unidadTexto = if (cantidad == 1) "unidad" else "unidades"
        val detalleInventario = buildString {
            append("Cantidad: $cantidad $unidadTexto")
            if (producto.lote.isNotBlank()) {
                append(" • Lote: ${producto.lote}")
            }
        }
        txtCategoria.text = detalleInventario
        txtFechaVencimiento.text = "Vence: ${producto.fechaVencimiento}"
        imgIcono.setImageResource(obtenerIconoCategoria(producto.categoria))

        val diasRestantes = calcularDiasRestantes(producto.fechaVencimiento)

        when {
            diasRestantes > 7 -> {
                imgEstado.setImageResource(R.drawable.ic_clock_green)
                badgeEstado.setBackgroundResource(R.drawable.bg_status_chip_fresh)
                tvEstadoTexto.text = "${diasRestantes}d"
                tvEstadoTexto.setTextColor(ContextCompat.getColor(context, R.color.status_fresh))
            }
            diasRestantes in 1..7 -> {
                imgEstado.setImageResource(R.drawable.ic_clock_orange)
                badgeEstado.setBackgroundResource(R.drawable.bg_status_chip_soon)
                tvEstadoTexto.text = if (diasRestantes == 1L) "Mañana" else "${diasRestantes}d"
                tvEstadoTexto.setTextColor(ContextCompat.getColor(context, R.color.status_soon))
            }
            diasRestantes == 0L -> {
                imgEstado.setImageResource(R.drawable.ic_clock_red)
                badgeEstado.setBackgroundResource(R.drawable.bg_status_chip_expired)
                tvEstadoTexto.text = "Hoy"
                tvEstadoTexto.setTextColor(ContextCompat.getColor(context, R.color.status_expired))
            }
            else -> {
                imgEstado.setImageResource(R.drawable.ic_clock_red)
                badgeEstado.setBackgroundResource(R.drawable.bg_status_chip_expired)
                tvEstadoTexto.text = "Vencido"
                tvEstadoTexto.setTextColor(ContextCompat.getColor(context, R.color.status_expired))
            }
        }

        return view
    }

    fun updateList(newList: List<Producto>) {
        productos.clear()
        productos.addAll(newList)
        notifyDataSetChanged()
    }
}

internal fun obtenerIconoCategoria(categoria: String): Int {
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

internal fun calcularDiasRestantes(
    fechaVencimientoStr: String,
    hoy: LocalDate = LocalDate.now()
): Long {
    return try {
        val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val fechaVencimiento = LocalDate.parse(fechaVencimientoStr.trim(), formatter)
        ChronoUnit.DAYS.between(hoy, fechaVencimiento)
    } catch (_: Exception) {
        Long.MAX_VALUE
    }
}

/**
 * Ordena productos dando prioridad a:
 * 1) Vencidos (<= 0 días),
 * 2) Pronto a vencer (1..7 días),
 * 3) Normales (> 7 días),
 * siempre priorizando los que tienen menor tiempo restante.
 */
internal fun ordenarPorPrioridadVencimiento(
    productos: List<Producto>,
    hoy: LocalDate = LocalDate.now()
): List<Producto> {
    return productos.sortedWith(
        compareBy<Producto>(
            { producto ->
                val dias = calcularDiasRestantes(producto.fechaVencimiento, hoy)
                when {
                    dias <= 0L -> 0
                    dias in 1L..7L -> 1
                    else -> 2
                }
            },
            { producto -> calcularDiasRestantes(producto.fechaVencimiento, hoy) },
            { producto -> producto.nombre.trim().lowercase() }
        )
    )
}

class ProductoRecyclerAdapter(
    private val productos: List<Producto>,
    private val onItemClick: (Producto) -> Unit
) : RecyclerView.Adapter<ProductoRecyclerAdapter.ProductoViewHolder>() {

    class ProductoViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val txtNombre: TextView = view.findViewById(R.id.itemName)
        val txtFechaVencimiento: TextView = view.findViewById(R.id.itemDate)
        val imgStatus: ImageView = view.findViewById(R.id.imgStatus)
        val tvDiasBadge: TextView = view.findViewById(R.id.tvDiasBadge)
        val badgeEstado: LinearLayout = view.findViewById(R.id.badgeEstado)
        val imgCategoria: ImageView = view.findViewById(R.id.imgCategoriaVencimiento)
        val divider: View = view.findViewById(R.id.divider)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProductoViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_vencimiento, parent, false)
        return ProductoViewHolder(view)
    }

    override fun onBindViewHolder(holder: ProductoViewHolder, position: Int) {
        val producto = productos[position]
        val context = holder.itemView.context

        holder.txtNombre.text = producto.nombre
        holder.imgCategoria.setImageResource(obtenerIconoCategoria(producto.categoria))
        val fechaTexto = buildString {
            append("Vence: ${producto.fechaVencimiento} • Cant: ${producto.cantidad.coerceAtLeast(1)}")
            if (producto.lote.isNotBlank()) {
                append(" • Lote: ${producto.lote}")
            }
        }
        holder.txtFechaVencimiento.text = fechaTexto

        val dias = calcularDiasRestantes(producto.fechaVencimiento)
        when {
            dias <= 0L -> {
                holder.imgStatus.setImageResource(R.drawable.ic_clock_red)
                holder.badgeEstado.setBackgroundResource(R.drawable.bg_status_chip_expired)
                holder.tvDiasBadge.text = if (dias == 0L) "Hoy" else "Vencido"
                holder.tvDiasBadge.setTextColor(ContextCompat.getColor(context, R.color.status_expired))
            }
            dias == 1L -> {
                holder.imgStatus.setImageResource(R.drawable.ic_clock_orange)
                holder.badgeEstado.setBackgroundResource(R.drawable.bg_status_chip_soon)
                holder.tvDiasBadge.text = "Mañana"
                holder.tvDiasBadge.setTextColor(ContextCompat.getColor(context, R.color.status_soon))
            }
            else -> {
                holder.imgStatus.setImageResource(R.drawable.ic_clock_orange)
                holder.badgeEstado.setBackgroundResource(R.drawable.bg_status_chip_soon)
                holder.tvDiasBadge.text = "En ${dias}d"
                holder.tvDiasBadge.setTextColor(ContextCompat.getColor(context, R.color.status_soon))
            }
        }

        holder.divider.visibility = if (position == productos.lastIndex) View.GONE else View.VISIBLE
        holder.itemView.setOnClickListener { onItemClick(producto) }
    }

    override fun getItemCount(): Int = productos.size
}
