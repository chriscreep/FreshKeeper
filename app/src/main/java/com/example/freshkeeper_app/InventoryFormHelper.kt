package com.example.freshkeeper_app

import android.view.View
import android.widget.EditText
import android.widget.TextView

/**
 * Helper compartido para inicializar y leer los controles de Cantidad y Lote.
 */
object InventoryFormHelper {

    data class Controls(
        val edtCantidad: EditText,
        val edtLote: EditText
    )

    fun setup(
        includeRoot: View,
        initialCantidad: Int = 1,
        initialLote: String = ""
    ): Controls {
        val btnRestar = includeRoot.findViewById<TextView>(R.id.btnRestarCantidad)
        val btnSumar = includeRoot.findViewById<TextView>(R.id.btnSumarCantidad)
        val edtCantidad = includeRoot.findViewById<EditText>(R.id.edtCantidad)
        val edtLote = includeRoot.findViewById<EditText>(R.id.edtLote)

        edtCantidad.setText(initialCantidad.coerceAtLeast(1).toString())
        edtLote.setText(initialLote)

        btnRestar.setOnClickListener {
            val actual = readCantidad(edtCantidad)
            if (actual > 1) {
                edtCantidad.setText((actual - 1).toString())
            }
        }

        btnSumar.setOnClickListener {
            val actual = readCantidad(edtCantidad)
            if (actual < 9999) {
                edtCantidad.setText((actual + 1).toString())
            }
        }

        return Controls(edtCantidad = edtCantidad, edtLote = edtLote)
    }

    fun readCantidad(edtCantidad: EditText): Int {
        return edtCantidad.text.toString().trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
    }
}
