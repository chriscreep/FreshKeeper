package com.example.freshkeeper_app

import com.google.firebase.firestore.QuerySnapshot
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object PapeleraPolicy {

    const val DIAS_RETENCION_PAPELERA = 15L
    private val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun diasDesdeVencimiento(fechaVencimientoStr: String, hoy: LocalDate = LocalDate.now()): Long? {
        val clean = fechaVencimientoStr.trim()
        if (clean.isEmpty()) return null
        return try {
            val fechaVenc = LocalDate.parse(clean, formatter)
            ChronoUnit.DAYS.between(fechaVenc, hoy)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Un producto está en papelera si venció hace entre 1 y 14 días.
     */
    fun estaEnPapelera(fechaVencimientoStr: String, hoy: LocalDate = LocalDate.now()): Boolean {
        val diasVencido = diasDesdeVencimiento(fechaVencimientoStr, hoy) ?: return false
        return diasVencido in 1L until DIAS_RETENCION_PAPELERA
    }

    /**
     * A los 15 días o más de vencido debe eliminarse definitivamente del sistema.
     */
    fun debeEliminarseDefinitivamente(fechaVencimientoStr: String, hoy: LocalDate = LocalDate.now()): Boolean {
        val diasVencido = diasDesdeVencimiento(fechaVencimientoStr, hoy) ?: return false
        return diasVencido >= DIAS_RETENCION_PAPELERA
    }

    fun diasRestantesEnPapelera(fechaVencimientoStr: String, hoy: LocalDate = LocalDate.now()): Long {
        val diasVencido = diasDesdeVencimiento(fechaVencimientoStr, hoy) ?: return DIAS_RETENCION_PAPELERA
        return (DIAS_RETENCION_PAPELERA - diasVencido).coerceIn(0L, DIAS_RETENCION_PAPELERA)
    }

    /**
     * Elimina automáticamente de Firestore los documentos vencidos hace 15 días o más
     * y retorna la lista filtrada sin esos documentos.
     */
    fun depurarVencidosDe15Dias(
        snapshot: QuerySnapshot,
        hoy: LocalDate = LocalDate.now()
    ): List<Producto> {
        val vigentesYRecientes = mutableListOf<Producto>()

        for (doc in snapshot.documents) {
            val fechaVenc = doc.getString("fechaVencimiento") ?: ""
            if (debeEliminarseDefinitivamente(fechaVenc, hoy)) {
                doc.reference.delete()
            } else {
                vigentesYRecientes.add(
                    Producto(
                        categoria = doc.getString("categoria") ?: "",
                        nombre = doc.getString("nombre") ?: "",
                        fechaVencimiento = fechaVenc,
                        fechaCompra = doc.getString("fechaCompra") ?: "",
                        docId = doc.id,
                        lote = doc.getString("lote") ?: "",
                        cantidad = (doc.getLong("cantidad") ?: 1L).toInt().coerceAtLeast(1)
                    )
                )
            }
        }

        return vigentesYRecientes
    }
}
