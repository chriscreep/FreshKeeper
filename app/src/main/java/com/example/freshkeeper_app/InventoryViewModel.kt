package com.example.freshkeeper_app

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

/**
 * ViewModel compartido entre los fragmentos de `home_activity` para exponer
 * el inventario del usuario sin repetir lecturas innecesarias a Firestore.
 */
class InventoryViewModel : ViewModel() {

    private val _productos = MutableLiveData<List<Producto>>()
    val productos: LiveData<List<Producto>> = _productos

    private val _error = MutableLiveData<String?>()
    val error: LiveData<String?> = _error

    fun cargarProductos(uid: String, forceRefresh: Boolean = false) {
        InventoryRepository.obtenerProductos(
            uid = uid,
            forceRefresh = forceRefresh,
            onSuccess = { lista ->
                _error.value = null
                _productos.value = lista
            },
            onError = { e ->
                _error.value = e.message ?: "Error al obtener productos"
            }
        )
    }

    fun recargarTrasCambio(uid: String) {
        InventoryRepository.invalidarCache()
        cargarProductos(uid, forceRefresh = true)
    }
}
