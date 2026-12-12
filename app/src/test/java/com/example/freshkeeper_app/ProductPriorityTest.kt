package com.example.freshkeeper_app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ProductPriorityTest {

    private fun crearProducto(nombre: String, fechaVencimiento: String) = Producto(
        categoria = "Otros...",
        nombre = nombre,
        fechaVencimiento = fechaVencimiento,
        fechaCompra = "01/12/2026"
    )

    @Test
    fun ordena_vencidos_luego_pronto_a_vencer_y_luego_normales_con_menor_tiempo_primero() {
        val hoy = LocalDate.of(2026, 12, 12)
        val productos = listOf(
            crearProducto("Arroz", "30/12/2026"),   // +18d (normal)
            crearProducto("Yogurt", "15/12/2026"),  // +3d (pronto)
            crearProducto("Leche", "10/12/2026"),   // -2d (vencido)
            crearProducto("Queso", "13/12/2026"),   // +1d (pronto)
            crearProducto("Pan", "12/12/2026"),     // 0d (vencido hoy)
            crearProducto("Pasta", "22/12/2026")    // +10d (normal)
        )

        val ordenados = ordenarPorPrioridadVencimiento(productos, hoy).map { it.nombre }

        assertEquals(
            listOf("Leche", "Pan", "Queso", "Yogurt", "Pasta", "Arroz"),
            ordenados
        )
    }

    @Test
    fun fechas_invalidas_quedan_al_final() {
        val hoy = LocalDate.of(2026, 12, 12)
        val productos = listOf(
            crearProducto("SinFecha", ""),
            crearProducto("Manzana", "14/12/2026")
        )

        val ordenados = ordenarPorPrioridadVencimiento(productos, hoy).map { it.nombre }
        assertEquals(listOf("Manzana", "SinFecha"), ordenados)
    }
}
