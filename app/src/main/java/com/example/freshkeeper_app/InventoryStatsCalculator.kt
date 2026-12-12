package com.example.freshkeeper_app

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class CategoryStat(
    val category: String,
    val count: Int
)

data class InventoryStats(
    val total: Int,
    val totalUnidades: Int,
    val vigentes: Int,
    val proximosAVencer: Int,
    val vencidos: Int,
    val porCategoria: List<CategoryStat>,
    val consumidos: Int,
    val desperdiciados: Int
) {
    val tieneHistorialConsumo: Boolean
        get() = consumidos > 0 || desperdiciados > 0
}

object InventoryStatsCalculator {

    private val dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun calculate(
        productos: List<Producto>,
        hoy: LocalDate = LocalDate.now(),
        consumidos: Int = 0,
        desperdiciados: Int = 0
    ): InventoryStats {
        var vigentes = 0
        var proximos = 0
        var vencidos = 0
        var totalUnidades = 0
        val conteoCategorias = linkedMapOf<String, Int>()

        for (producto in productos) {
            totalUnidades += producto.cantidad.coerceAtLeast(1)

            val cat = producto.categoria.trim().ifEmpty { "Sin categoría" }
            conteoCategorias[cat] = (conteoCategorias[cat] ?: 0) + 1

            val fechaStr = producto.fechaVencimiento.trim()
            if (fechaStr.isNotEmpty()) {
                try {
                    val fechaVencimiento = LocalDate.parse(fechaStr, dateFormatter)
                    val dias = ChronoUnit.DAYS.between(hoy, fechaVencimiento)
                    when {
                        dias > 7L -> vigentes++
                        dias in 0L..7L -> proximos++
                        else -> vencidos++
                    }
                } catch (_: Exception) {
                    // Fecha inválida: no se clasifica ni se inventa estado
                }
            }
        }

        val categoriasOrdenadas = conteoCategorias.entries
            .map { CategoryStat(it.key, it.value) }
            .sortedWith(compareByDescending<CategoryStat> { it.count }.thenBy { it.category })

        return InventoryStats(
            total = productos.size,
            totalUnidades = totalUnidades,
            vigentes = vigentes,
            proximosAVencer = proximos,
            vencidos = vencidos,
            porCategoria = categoriasOrdenadas,
            consumidos = consumidos.coerceAtLeast(0),
            desperdiciados = desperdiciados.coerceAtLeast(0)
        )
    }
}
