package com.example.freshkeeper_app

import android.app.DatePickerDialog
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.*

class verproducto_fragment : Fragment() {

    private lateinit var txtNombreProducto: EditText
    private lateinit var spinnerCategoria: Spinner
    private lateinit var includeFecha: View
    private lateinit var editTextFecha: EditText
    private lateinit var btnClear: ImageView
    private lateinit var btnCalendar: ImageView
    private lateinit var btnGuardar: Button
    private lateinit var btnEliminar: ImageButton
    private lateinit var loteCantidadControls: InventoryFormHelper.Controls

    private var docId: String = ""

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_verproducto_fragment, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val imgAbrir = view.findViewById<ImageView>(R.id.btnsalir)

        imgAbrir.setOnClickListener {
            parentFragmentManager.popBackStack()
        }


        txtNombreProducto = view.findViewById(R.id.txtnombreproducto)
        spinnerCategoria = view.findViewById(R.id.spinnercategoria)
        includeFecha = view.findViewById(R.id.includeFecha)
        editTextFecha = includeFecha.findViewById(R.id.editTextFecha)
        btnClear = includeFecha.findViewById(R.id.btnClear)
        btnCalendar = includeFecha.findViewById(R.id.btnCalendar)
        btnGuardar = view.findViewById(R.id.btnGuardarCambios)
        btnEliminar = view.findViewById(R.id.btneliminar)

        docId = arguments?.getString("docId") ?: ""
        val nombre = arguments?.getString("nombre") ?: ""
        val categoria = arguments?.getString("categoria") ?: ""
        val fechaVencimiento = arguments?.getString("fecha_vencimiento") ?: ""
        val lote = arguments?.getString("lote") ?: ""
        val cantidad = (arguments?.getInt("cantidad", 1) ?: 1).coerceAtLeast(1)

        txtNombreProducto.setText(nombre)
        editTextFecha.setText(fechaVencimiento)
        btnClear.visibility = if (fechaVencimiento.isNotEmpty()) View.VISIBLE else View.GONE
        loteCantidadControls = InventoryFormHelper.setup(
            includeRoot = view.findViewById(R.id.includeLoteCantidad),
            initialCantidad = cantidad,
            initialLote = lote
        )

        val listaCategorias = listOf(
            "Otros...",
            "Carnes y proteínas",
            "Aceites y condimentos",
            "Granos y cereales",
            "Enlatados",
            "Salsas y aderezos",
            "Frutas y verduras",
            "Snacks"
        )

        val adapterSpinner = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, listaCategorias)
        adapterSpinner.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCategoria.adapter = adapterSpinner
        spinnerCategoria.isEnabled = false

        val index = listaCategorias.indexOf(categoria)
        if (index >= 0) spinnerCategoria.setSelection(index)

        spinnerCategoria.isEnabled = true
        txtNombreProducto.isEnabled = true
        editTextFecha.isEnabled = true
        btnCalendar.visibility = View.VISIBLE
        btnGuardar.visibility = View.VISIBLE


        btnCalendar.setOnClickListener {
            val calendar = Calendar.getInstance()
            val datePickerDialog = DatePickerDialog(
                requireContext(),
                { _, y, m, d ->
                    val formato = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                    calendar.set(y, m, d)
                    editTextFecha.setText(formato.format(calendar.time))
                    btnClear.visibility = View.VISIBLE
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            )
            datePickerDialog.show()
        }

        btnClear.setOnClickListener {
            editTextFecha.setText("")
            btnClear.visibility = View.GONE
        }

        editTextFecha.setOnClickListener {
            btnCalendar.performClick()
        }


        btnGuardar.setOnClickListener {
            val nuevoNombre = txtNombreProducto.text.toString().trim()
            val nuevaCategoria = spinnerCategoria.selectedItem.toString()
            val nuevaFechaVencimiento = editTextFecha.text.toString().trim()
            val nuevaCantidad = InventoryFormHelper.readCantidad(loteCantidadControls.edtCantidad)
            val nuevoLote = loteCantidadControls.edtLote.text.toString().trim()

            if (nuevoNombre.isEmpty() || nuevaFechaVencimiento.isEmpty()) {
                Toast.makeText(requireContext(), "Completa todos los campos", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val currentUser = FirebaseAuth.getInstance().currentUser ?: run {
                Toast.makeText(requireContext(), "Usuario no autenticado", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val uid = currentUser.uid

            // Capturar referencias antes del callback async
            val safeContext = requireContext().applicationContext
            val safeActivity = requireActivity()
            val safeFragmentManager = parentFragmentManager

            val updatedData = hashMapOf(
                "nombre" to nuevoNombre,
                "categoria" to nuevaCategoria,
                "fechaVencimiento" to nuevaFechaVencimiento,
                "lote" to nuevoLote,
                "cantidad" to nuevaCantidad
            )

            btnGuardar.isEnabled = false

            FirebaseFirestore.getInstance()
                .collection("usuarios")
                .document(uid)
                .collection("productos")
                .document(docId)
                .update(updatedData as Map<String, Any>)
                .addOnSuccessListener {
                    InventoryRepository.invalidarCache()
                    if (!isAdded) return@addOnSuccessListener

                    Toast.makeText(safeContext, "Producto actualizado", Toast.LENGTH_SHORT).show()

                    safeFragmentManager.beginTransaction()
                        .setCustomAnimations(
                            R.anim.fade_in,
                            R.anim.slide_out_down
                        )
                        .replace(R.id.frame_container, productos_fragment())
                        .commitAllowingStateLoss()

                    safeActivity
                        .findViewById<BottomNavigationView>(R.id.bottomNavigationView)
                        ?.selectedItemId = R.id.navigation_add
                }
                .addOnFailureListener { e ->
                    if (!isAdded) return@addOnFailureListener
                    btnGuardar.isEnabled = true
                    Toast.makeText(safeContext, "Error al actualizar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }


        btnEliminar.setOnClickListener {
            mostrarOpcionesEliminar()
        }
    }

    private fun mostrarOpcionesEliminar() {
        val dialog = BottomSheetDialog(requireContext())
        val sheetView = layoutInflater.inflate(R.layout.dialog_eliminar_producto, null)
        dialog.setContentView(sheetView)

        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundColor(Color.TRANSPARENT)
        }

        val nombreActual = txtNombreProducto.text.toString().trim()
        val tvSubtitulo = sheetView.findViewById<TextView>(R.id.tvDialogSubtituloEliminar)
        if (nombreActual.isNotEmpty()) {
            tvSubtitulo.text = "Elige cómo registrar la baja de \"$nombreActual\" en tu despensa"
        }

        sheetView.findViewById<View>(R.id.opConsumido).setOnClickListener {
            dialog.dismiss()
            eliminarProducto("consumido")
        }

        sheetView.findViewById<View>(R.id.opDesperdiciado).setOnClickListener {
            dialog.dismiss()
            eliminarProducto("desperdiciado")
        }

        sheetView.findViewById<View>(R.id.opSoloEliminar).setOnClickListener {
            dialog.dismiss()
            eliminarProducto(null)
        }

        sheetView.findViewById<View>(R.id.btnCancelarEliminar).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun eliminarProducto(tipoHistorial: String?) {
        if (docId.isEmpty()) {
            Toast.makeText(requireContext(), "No se pudo identificar el producto", Toast.LENGTH_SHORT).show()
            return
        }
        val currentUser = FirebaseAuth.getInstance().currentUser ?: run {
            Toast.makeText(requireContext(), "Usuario no autenticado", Toast.LENGTH_SHORT).show()
            return
        }
        val uid = currentUser.uid
        val safeContext = requireContext().applicationContext
        val safeFragmentManager = parentFragmentManager
        val db = FirebaseFirestore.getInstance()
        val userRef = db.collection("usuarios").document(uid)

        if (tipoHistorial != null) {
            val registro = hashMapOf(
                "nombre" to txtNombreProducto.text.toString().trim(),
                "categoria" to (spinnerCategoria.selectedItem?.toString() ?: ""),
                "lote" to loteCantidadControls.edtLote.text.toString().trim(),
                "cantidad" to InventoryFormHelper.readCantidad(loteCantidadControls.edtCantidad),
                "tipo" to tipoHistorial,
                "fechaRegistro" to FieldValue.serverTimestamp()
            )
            userRef.collection("historial_inventario").add(registro)
        }

        userRef.collection("productos")
            .document(docId)
            .delete()
            .addOnSuccessListener {
                InventoryRepository.invalidarCache()
                val msg = when (tipoHistorial) {
                    "consumido" -> "Registrado como consumido"
                    "desperdiciado" -> "Registrado como desperdiciado"
                    else -> "Producto eliminado"
                }
                Toast.makeText(safeContext, msg, Toast.LENGTH_SHORT).show()
                if (!isAdded) return@addOnSuccessListener
                safeFragmentManager.popBackStack()
            }
            .addOnFailureListener { e ->
                Toast.makeText(safeContext, "Error al eliminar: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }
}
