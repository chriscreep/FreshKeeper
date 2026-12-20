package com.example.freshkeeper_app

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions

/**
 * Repositorio centralizado de inventario (capa de datos MVVM).
 *
 * Estructura organizada en Firestore bajo `usuarios/{uid}`:
 * - `usuarios/{uid}/inventario/datos` (documento contenedor y metadatos de esquema)
 * - `usuarios/{uid}/inventario/datos/productos/{productoId}` (productos del usuario)
 * - `usuarios/{uid}/inventario/datos/movimientos/{movimientoId}` (historial vinculado por `productoId`)
 *
 * Si las reglas de seguridad de Firebase Console solo permiten las rutas heredadas
 * (`usuarios/{uid}/productos` y `usuarios/{uid}/historial_inventario`), el repositorio
 * hace fallback automático a dichas rutas para que la app nunca deje de cargar datos.
 */
object InventoryRepository {

    private const val CACHE_TTL_MS = 120_000L
    private const val SCHEMA_VERSION = 2

    private val db: FirebaseFirestore
        get() = FirebaseFirestore.getInstance()

    private var cachedUid: String? = null
    private var cachedProductos: List<Producto>? = null
    private var lastFetchMs: Long = 0L
    private val migratedUids = mutableSetOf<String>()
    private val legacyFallbackUids = mutableSetOf<String>()

    fun inventarioDocRef(uid: String): DocumentReference =
        db.collection("usuarios").document(uid)
            .collection("inventario").document("datos")

    fun productosCollection(uid: String): CollectionReference =
        if (legacyFallbackUids.contains(uid)) {
            legacyProductosCollection(uid)
        } else {
            inventarioDocRef(uid).collection("productos")
        }

    fun movimientosCollection(uid: String): CollectionReference =
        if (legacyFallbackUids.contains(uid)) {
            legacyHistorialCollection(uid)
        } else {
            inventarioDocRef(uid).collection("movimientos")
        }

    private fun legacyProductosCollection(uid: String): CollectionReference =
        db.collection("usuarios").document(uid).collection("productos")

    private fun legacyHistorialCollection(uid: String): CollectionReference =
        db.collection("usuarios").document(uid).collection("historial_inventario")

    /**
     * Migración no destructiva e idempotente desde las colecciones heredadas
     * `usuarios/{uid}/productos` y `usuarios/{uid}/historial_inventario`
     * hacia `usuarios/{uid}/inventario/datos/{productos, movimientos}`.
     *
     * Si las reglas de Firestore rechazan el acceso a `inventario/datos`, activa
     * el modo fallback sin perder ni bloquear los datos del usuario.
     */
    fun migrarDatosSiEsNecesario(
        uid: String,
        onComplete: () -> Unit
    ) {
        if (migratedUids.contains(uid) || legacyFallbackUids.contains(uid)) {
            onComplete()
            return
        }

        val docRef = inventarioDocRef(uid)
        docRef.get()
            .addOnSuccessListener { metaDoc ->
                if (metaDoc.getBoolean("migracionCompletada") == true) {
                    migratedUids.add(uid)
                    onComplete()
                    return@addOnSuccessListener
                }

                val legacyProductosTask = legacyProductosCollection(uid).get()
                val legacyHistorialTask = legacyHistorialCollection(uid).get()

                Tasks.whenAllSuccess<QuerySnapshot>(
                    legacyProductosTask,
                    legacyHistorialTask
                ).addOnSuccessListener { snapshots ->
                    val legacyProductos = snapshots[0]
                    val legacyHistorial = snapshots[1]

                    val ops = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()

                    for (doc in legacyProductos.documents) {
                        val data = doc.data ?: continue
                        ops.add(inventarioDocRef(uid).collection("productos").document(doc.id) to data)
                    }

                    for (doc in legacyHistorial.documents) {
                        val data = doc.data ?: continue
                        val normalized = hashMapOf<String, Any>(
                            "productoId" to (doc.getString("productoId") ?: ""),
                            "productoNombre" to (doc.getString("productoNombre") ?: doc.getString("nombre") ?: ""),
                            "tipo" to (doc.getString("tipo") ?: ""),
                            "cantidad" to ((doc.getLong("cantidad") ?: 1L).toInt().coerceAtLeast(1)),
                            "lote" to (doc.getString("lote") ?: "")
                        )
                        val fecha = data["fechaRegistro"]
                        if (fecha != null) {
                            normalized["fechaRegistro"] = fecha
                        }
                        ops.add(inventarioDocRef(uid).collection("movimientos").document(doc.id) to normalized)
                    }

                    val metaPayload = hashMapOf<String, Any>(
                        "versionEsquema" to SCHEMA_VERSION,
                        "migracionCompletada" to true,
                        "fechaMigracion" to FieldValue.serverTimestamp()
                    )
                    ops.add(docRef to metaPayload)

                    ejecutarBatchesEnBloques(
                        ops = ops,
                        onSuccess = {
                            migratedUids.add(uid)
                            onComplete()
                        },
                        onError = {
                            legacyFallbackUids.add(uid)
                            onComplete()
                        }
                    )
                }.addOnFailureListener {
                    legacyFallbackUids.add(uid)
                    onComplete()
                }
            }
            .addOnFailureListener {
                legacyFallbackUids.add(uid)
                onComplete()
            }
    }

    private fun ejecutarBatchesEnBloques(
        ops: List<Pair<DocumentReference, Map<String, Any>>>,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        if (ops.isEmpty()) {
            onSuccess()
            return
        }
        val chunks = ops.chunked(400)
        val batchTasks = chunks.map { chunk ->
            val batch = db.batch()
            for ((ref, payload) in chunk) {
                batch.set(ref, payload, SetOptions.merge())
            }
            batch.commit()
        }
        Tasks.whenAllComplete(batchTasks)
            .addOnSuccessListener { results ->
                val failed = results.firstOrNull { !it.isSuccessful }
                if (failed?.exception != null) {
                    onError(failed.exception!!)
                } else {
                    onSuccess()
                }
            }
            .addOnFailureListener { e ->
                onError(e)
            }
    }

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

        migrarDatosSiEsNecesario(uid) {
            productosCollection(uid)
                .get()
                .addOnSuccessListener { snapshot ->
                    val depurados = PapeleraPolicy.depurarVencidosDe15Dias(snapshot)
                    cachedUid = uid
                    cachedProductos = depurados
                    lastFetchMs = System.currentTimeMillis()
                    onSuccess(depurados)
                }
                .addOnFailureListener { e ->
                    if (!legacyFallbackUids.contains(uid)) {
                        legacyFallbackUids.add(uid)
                        legacyProductosCollection(uid)
                            .get()
                            .addOnSuccessListener { snapshot ->
                                val depurados = PapeleraPolicy.depurarVencidosDe15Dias(snapshot)
                                cachedUid = uid
                                cachedProductos = depurados
                                lastFetchMs = System.currentTimeMillis()
                                onSuccess(depurados)
                            }
                            .addOnFailureListener { legacyErr -> onError(legacyErr) }
                    } else {
                        onError(e)
                    }
                }
        }
    }

    fun agregarProducto(
        uid: String,
        productoData: Map<String, Any>,
        onSuccess: (String) -> Unit,
        onError: (Exception) -> Unit
    ) {
        migrarDatosSiEsNecesario(uid) {
            val docRef = productosCollection(uid).document()
            docRef.set(productoData)
                .addOnSuccessListener {
                    invalidarCache()
                    onSuccess(docRef.id)
                }
                .addOnFailureListener { e -> onError(e) }
        }
    }

    fun actualizarProducto(
        uid: String,
        docId: String,
        updatedData: Map<String, Any>,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        productosCollection(uid)
            .document(docId)
            .update(updatedData)
            .addOnSuccessListener {
                invalidarCache()
                onSuccess()
            }
            .addOnFailureListener { e -> onError(e) }
    }

    fun recuperarProducto(
        uid: String,
        docId: String,
        nuevaFechaVencimiento: String,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        productosCollection(uid)
            .document(docId)
            .update("fechaVencimiento", nuevaFechaVencimiento)
            .addOnSuccessListener {
                invalidarCache()
                onSuccess()
            }
            .addOnFailureListener { e -> onError(e) }
    }

    /**
     * Elimina el producto y, si [movimiento] no es nulo, registra atómicamente en un
     * WriteBatch el movimiento en `movimientos` vinculado por `productoId`.
     */
    fun eliminarProducto(
        uid: String,
        docId: String,
        movimiento: MovimientoInventario?,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val batch = db.batch()
        batch.delete(productosCollection(uid).document(docId))

        if (movimiento != null) {
            val movRef = movimientosCollection(uid).document()
            val registro = hashMapOf<String, Any>(
                "productoId" to docId,
                "productoNombre" to movimiento.productoNombre,
                "tipo" to movimiento.tipo,
                "cantidad" to movimiento.cantidad.coerceAtLeast(1),
                "lote" to movimiento.lote,
                "fechaRegistro" to FieldValue.serverTimestamp()
            )
            batch.set(movRef, registro)
        }

        batch.commit()
            .addOnSuccessListener {
                invalidarCache()
                onSuccess()
            }
            .addOnFailureListener { e -> onError(e) }
    }

    fun invalidarCache() {
        cachedProductos = null
        lastFetchMs = 0L
    }
}
