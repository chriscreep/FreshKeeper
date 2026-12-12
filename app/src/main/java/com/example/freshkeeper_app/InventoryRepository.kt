package com.example.freshkeeper_app

import com.google.firebase.firestore.FirebaseFirestore

/**
 * Repositorio centralizado de productos con caché en memoria (TTL de 2 minutos)
 * para evitar lecturas repetidas y listeners en tiempo real en Firestore.
 */
object InventoryRepository {

    private const val CACHE_TTL_MS = 120_000L

    private var cachedUid: String? = null
    private var cachedProductos: List<Producto>? = null
    private var lastFetchMs: Long = 0L

    fun obtenerProductos(
        uid: String,
        forceRefresh: Boolean = false,
        onSuccess: (List<Producto>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        val now = System.currentTimeMillis()
        val cached = cachedProductos
        if (!forceRefresh &&
            cachedUid == uid &&
            cached != null &&
            (now - lastFetchMs) < CACHE_TTL_MS
        ) {
            onSuccess(cached)
            return
        }

        FirebaseFirestore.getInstance()
            .collection("usuarios")
            .document(uid)
            .collection("productos")
            .get()
            .addOnSuccessListener { snapshot ->
                val depurados = PapeleraPolicy.depurarVencidosDe15Dias(snapshot)
                cachedUid = uid
                cachedProductos = depurados
                lastFetchMs = System.currentTimeMillis()
                onSuccess(depurados)
            }
            .addOnFailureListener { e ->
                onError(e)
            }
    }

    fun invalidarCache() {
        cachedProductos = null
        lastFetchMs = 0L
    }
}
