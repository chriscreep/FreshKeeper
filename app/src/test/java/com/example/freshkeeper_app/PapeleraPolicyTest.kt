package com.example.freshkeeper_app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PapeleraPolicyTest {

    private val hoy = LocalDate.of(2026, 12, 11)

    @Test
    fun producto_que_vence_hoy_no_esta_en_papelera() {
        assertFalse(PapeleraPolicy.estaEnPapelera("11/12/2026", hoy))
        assertFalse(PapeleraPolicy.debeEliminarseDefinitivamente("11/12/2026", hoy))
    }

    @Test
    fun producto_vencido_hace_1_a_14_dias_esta_en_papelera_con_dias_restantes() {
        // Venció hace 1 día (10/12/2026) -> quedan 14 días
        assertTrue(PapeleraPolicy.estaEnPapelera("10/12/2026", hoy))
        assertFalse(PapeleraPolicy.debeEliminarseDefinitivamente("10/12/2026", hoy))
        assertEquals(14L, PapeleraPolicy.diasRestantesEnPapelera("10/12/2026", hoy))

        // Venció hace 14 días (27/11/2026) -> queda 1 día
        assertTrue(PapeleraPolicy.estaEnPapelera("27/11/2026", hoy))
        assertFalse(PapeleraPolicy.debeEliminarseDefinitivamente("27/11/2026", hoy))
        assertEquals(1L, PapeleraPolicy.diasRestantesEnPapelera("27/11/2026", hoy))
    }

    @Test
    fun producto_vencido_hace_15_dias_o_mas_debe_eliminarse_del_sistema() {
        // Venció hace exactamente 15 días (26/11/2026)
        assertFalse(PapeleraPolicy.estaEnPapelera("26/11/2026", hoy))
        assertTrue(PapeleraPolicy.debeEliminarseDefinitivamente("26/11/2026", hoy))
        assertEquals(0L, PapeleraPolicy.diasRestantesEnPapelera("26/11/2026", hoy))

        // Venció hace 20 días (21/11/2026)
        assertTrue(PapeleraPolicy.debeEliminarseDefinitivamente("21/11/2026", hoy))
    }
}
