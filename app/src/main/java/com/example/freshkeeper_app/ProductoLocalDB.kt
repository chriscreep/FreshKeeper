package com.example.freshkeeper_app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Almacenamiento local de productos escaneados.
 * Guarda un mapeo: código de barras → nombre del producto
 * usando SharedPreferences (persistencia local).
 */
class ProductoLocalDB(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("productos_escaneados", Context.MODE_PRIVATE)

    /**
     * Busca un producto por su código de barras.
     * @return el nombre del producto, o null si no está registrado.
     */
    fun buscarPorCodigo(codigoBarras: String): String? {
        return prefs.getString("barcode_$codigoBarras", null)
    }

    /**
     * Registra un nuevo producto con su código de barras y nombre.
     */
    fun registrarProducto(codigoBarras: String, nombre: String) {
        prefs.edit()
            .putString("barcode_$codigoBarras", nombre)
            .apply()
    }

    /**
     * Verifica si un código de barras ya está registrado.
     */
    fun estaRegistrado(codigoBarras: String): Boolean {
        return prefs.contains("barcode_$codigoBarras")
    }

    /**
     * Obtiene todos los productos registrados.
     * @return mapa de código de barras → nombre
     */
    fun obtenerTodos(): Map<String, String> {
        val todos = mutableMapOf<String, String>()
        prefs.all.forEach { (key, value) ->
            if (key.startsWith("barcode_") && value is String) {
                val codigo = key.removePrefix("barcode_")
                todos[codigo] = value
            }
        }
        return todos
    }

    /**
     * Elimina un producto registrado.
     */
    fun eliminarProducto(codigoBarras: String) {
        prefs.edit()
            .remove("barcode_$codigoBarras")
            .apply()
    }
}
