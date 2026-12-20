package com.example.freshkeeper_app

data class Producto(
    val categoria: String,
    val nombre: String = "",
    val fechaVencimiento: String,
    val fechaCompra: String,
    val docId: String = "",
    val lote: String = "",
    val cantidad: Int = 1
)

/**
 * Movimiento de inventario vinculado a un producto mediante [productoId].
 * Se almacena en `usuarios/{uid}/inventario/datos/movimientos/{docId}`.
 */
data class MovimientoInventario(
    val docId: String = "",
    val productoId: String = "",
    val productoNombre: String = "",
    val tipo: String = "",
    val cantidad: Int = 1,
    val lote: String = ""
)
