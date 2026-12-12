package com.example.freshkeeper_app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InventoryStatsTest {

    @Test
    fun clasifica_productos_en_vigentes_proximos_y_vencidos() {
        val hoy = LocalDate.of(2026, 11, 30)
        val productos = listOf(
            Producto("Frutas y verduras", "Manzanas", "15/12/2026", "30/11/2026"), // +15d -> vigente
            Producto("Lácteos", "Leche", "03/12/2026", "28/11/2026"),              // +3d  -> próximo
            Producto("Granos y cereales", "Pan", "30/11/2026", "25/11/2026"),      // 0d   -> próximo
            Producto("Carnes y proteínas", "Pollo", "28/11/2026", "20/11/2026")    // -2d  -> vencido
        )

        val stats = InventoryStatsCalculator.calculate(productos, hoy)

        assertEquals(4, stats.total)
        assertEquals(1, stats.vigentes)
        assertEquals(2, stats.proximosAVencer)
        assertEquals(1, stats.vencidos)
        assertFalse(stats.tieneHistorialConsumo)
    }

    @Test
    fun agrupa_por_categoria_ordenado_de_mayor_a_menor() {
        val hoy = LocalDate.of(2026, 11, 30)
        val productos = listOf(
            Producto("Snacks", "Galletas", "20/12/2026", "30/11/2026"),
            Producto("Enlatados", "Atún", "25/12/2026", "30/11/2026"),
            Producto("Enlatados", "Maíz", "28/12/2026", "30/11/2026")
        )

        val stats = InventoryStatsCalculator.calculate(productos, hoy)

        assertEquals(2, stats.porCategoria.size)
        assertEquals(CategoryStat("Enlatados", 2), stats.porCategoria[0])
        assertEquals(CategoryStat("Snacks", 1), stats.porCategoria[1])
    }

    @Test
    fun inventario_vacio_retorna_ceros_sin_datos_ficticios() {
        val stats = InventoryStatsCalculator.calculate(emptyList(), LocalDate.of(2026, 11, 30))

        assertEquals(0, stats.total)
        assertEquals(0, stats.vigentes)
        assertEquals(0, stats.proximosAVencer)
        assertEquals(0, stats.vencidos)
        assertTrue(stats.porCategoria.isEmpty())
        assertFalse(stats.tieneHistorialConsumo)
    }

    @Test
    fun historial_consumo_solo_se_activa_cuando_existen_datos() {
        val stats = InventoryStatsCalculator.calculate(
            emptyList(),
            LocalDate.of(2026, 11, 30),
            consumidos = 3,
            desperdiciados = 1
        )
        assertTrue(stats.tieneHistorialConsumo)
        assertEquals(3, stats.consumidos)
        assertEquals(1, stats.desperdiciados)
    }

    @Test
    fun suma_unidades_totales_de_lotes() {
        val hoy = LocalDate.of(2026, 11, 30)
        val productos = listOf(
            Producto("Enlatados", "Atún", "25/12/2026", "30/11/2026", lote = "L-10", cantidad = 4),
            Producto("Lácteos", "Leche", "20/12/2026", "30/11/2026", lote = "L-22", cantidad = 2)
        )

        val stats = InventoryStatsCalculator.calculate(productos, hoy)

        assertEquals(2, stats.total)
        assertEquals(6, stats.totalUnidades)
    }
}
