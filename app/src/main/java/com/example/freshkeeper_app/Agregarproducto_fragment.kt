package com.example.freshkeeper_app

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.*

class Agregarproducto_fragment : Fragment() {

    private lateinit var productoLocalDB: ProductoLocalDB
    private var codigoBarrasEscaneado: String? = null
    private lateinit var loteCantidadControls: InventoryFormHelper.Controls

    private val barcodeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val barcode = result.data?.getStringExtra(BarcodeScannerActivity.RESULT_BARCODE)
            if (barcode != null) {
                procesarCodigoEscaneado(barcode)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_agregarproducto_fragment, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        productoLocalDB = ProductoLocalDB(requireContext())

        val txtNombreProducto = view.findViewById<EditText>(R.id.txtnombreproducto)
        val spinner = view.findViewById<Spinner>(R.id.spinnercategoria)
        loteCantidadControls = InventoryFormHelper.setup(view.findViewById(R.id.includeLoteCantidad))
        val includeFecha = view.findViewById<View>(R.id.includeFecha)
        val editTextFecha = includeFecha.findViewById<EditText>(R.id.editTextFecha)
        val btnClear = includeFecha.findViewById<ImageView>(R.id.btnClear)
        val btnCalendar = includeFecha.findViewById<ImageView>(R.id.btnCalendar)
        val btnAgregar = view.findViewById<Button>(R.id.btnAgregarProducto)
        val imgCerrar = view.findViewById<ImageView>(R.id.btnsalirr)
        val btnEscanear = view.findViewById<Button>(R.id.btnEscanearCodigo)
        val txtCodigoEscaneado = view.findViewById<TextView>(R.id.txtCodigoEscaneado)

        val categorias = listOf(
            "Otros...",
            "Carnes y proteínas",
            "Aceites y condimentos",
            "Granos y cereales",
            "Enlatados",
            "Salsas y aderezos",
            "Frutas y verduras",
            "Snacks"
        )
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, categorias)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter

        btnEscanear.setOnClickListener {
            val intent = Intent(requireContext(), BarcodeScannerActivity::class.java)
            barcodeLauncher.launch(intent)
        }

        btnCalendar.setOnClickListener {
            val calendar = Calendar.getInstance()
            val datePickerDialog = DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    calendar.set(year, month, dayOfMonth)
                    val formato = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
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

        imgCerrar.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        btnAgregar.setOnClickListener {
            val nombreProducto = txtNombreProducto.text.toString().trim()
            val categoria = spinner.selectedItem.toString()
            val fechaVencimiento = editTextFecha.text.toString().trim()
            val cantidad = InventoryFormHelper.readCantidad(loteCantidadControls.edtCantidad)
            val lote = loteCantidadControls.edtLote.text.toString().trim()

            if (nombreProducto.isEmpty() || fechaVencimiento.isEmpty()) {
                Toast.makeText(requireContext(), "Completa todos los campos", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            codigoBarrasEscaneado?.let { codigo ->
                if (!productoLocalDB.estaRegistrado(codigo)) {
                    productoLocalDB.registrarProducto(codigo, nombreProducto)
                }
            }

            val fechaCompra = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
            val currentUser = FirebaseAuth.getInstance().currentUser
            if (currentUser == null) {
                Toast.makeText(requireContext(), "Inicia sesión para guardar tus productos", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val uid = currentUser.uid

            val safeContext = requireContext().applicationContext
            val safeActivity = requireActivity()
            val safeFragmentManager = parentFragmentManager

            val productoData = hashMapOf(
                "nombre" to nombreProducto,
                "categoria" to categoria,
                "fechaCompra" to fechaCompra,
                "fechaVencimiento" to fechaVencimiento,
                "codigoBarras" to (codigoBarrasEscaneado ?: ""),
                "lote" to lote,
                "cantidad" to cantidad,
                "fechaCreacion" to FieldValue.serverTimestamp()
            )

            btnAgregar.isEnabled = false

            FirebaseFirestore.getInstance()
                .collection("usuarios")
                .document(uid)
                .collection("productos")
                .add(productoData)
                .addOnSuccessListener {
                    InventoryRepository.invalidarCache()
                    if (!isAdded) return@addOnSuccessListener

                    Toast.makeText(safeContext, "Producto agregado correctamente", Toast.LENGTH_SHORT).show()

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

                    try {
                        programarNotificacion(nombreProducto, fechaVencimiento, safeContext, categoria)
                    } catch (_: Exception) { }
                }
                .addOnFailureListener { e ->
                    if (!isAdded) return@addOnFailureListener
                    btnAgregar.isEnabled = true
                    Toast.makeText(safeContext, "Error al guardar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun procesarCodigoEscaneado(codigoBarras: String) {
        if (!isAdded) return

        val rootView = view ?: return
        val txtNombreProducto = rootView.findViewById<EditText>(R.id.txtnombreproducto)
        val txtCodigoEscaneado = rootView.findViewById<TextView>(R.id.txtCodigoEscaneado)

        codigoBarrasEscaneado = codigoBarras
        txtCodigoEscaneado.text = "Código: $codigoBarras"
        txtCodigoEscaneado.visibility = View.VISIBLE

        val nombreGuardado = productoLocalDB.buscarPorCodigo(codigoBarras)

        val dialog = BottomSheetDialog(requireContext())
        val sheetView = layoutInflater.inflate(R.layout.dialog_codigo_reconocido, null)
        dialog.setContentView(sheetView)
        dialog.setCancelable(false)

        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundColor(Color.TRANSPARENT)
        }

        val badgeIcono = sheetView.findViewById<View>(R.id.badgeIconoCodigo)
        val tvTitulo = sheetView.findViewById<TextView>(R.id.tvScanDialogTitulo)
        val tvCodigo = sheetView.findViewById<TextView>(R.id.tvScanDialogCodigo)
        val layoutReconocido = sheetView.findViewById<View>(R.id.layoutProductoReconocido)
        val tvNombreReconocido = sheetView.findViewById<TextView>(R.id.tvNombreReconocido)
        val layoutNuevo = sheetView.findViewById<View>(R.id.layoutCodigoNuevo)
        val edtNombreNuevo = sheetView.findViewById<EditText>(R.id.edtNombreNuevoCodigo)
        val btnConfirmar = sheetView.findViewById<Button>(R.id.btnConfirmarCodigo)
        val btnSecundario = sheetView.findViewById<Button>(R.id.btnSecundarioCodigo)

        tvCodigo.text = "Código: $codigoBarras"

        if (nombreGuardado != null) {
            badgeIcono.setBackgroundResource(R.drawable.bg_status_chip_fresh)
            tvTitulo.text = "Producto reconocido"
            layoutReconocido.visibility = View.VISIBLE
            layoutNuevo.visibility = View.GONE
            tvNombreReconocido.text = nombreGuardado
            btnConfirmar.text = "Usar este producto"
            btnSecundario.text = "Escribir otro nombre"

            btnConfirmar.setOnClickListener {
                txtNombreProducto.setText(nombreGuardado)
                loteCantidadControls.edtLote.requestFocus()
                dialog.dismiss()
                Toast.makeText(requireContext(), "Producto reconocido", Toast.LENGTH_SHORT).show()
            }

            btnSecundario.setOnClickListener {
                dialog.dismiss()
                txtNombreProducto.setText("")
                txtNombreProducto.requestFocus()
            }
        } else {
            badgeIcono.setBackgroundResource(R.drawable.bg_status_chip_soon)
            tvTitulo.text = "Código no registrado"
            layoutReconocido.visibility = View.GONE
            layoutNuevo.visibility = View.VISIBLE
            btnConfirmar.text = "Registrar producto"
            btnSecundario.text = "Cancelar"

            btnConfirmar.setOnClickListener {
                val nombreEscrito = edtNombreNuevo.text.toString().trim()
                if (nombreEscrito.isNotEmpty()) {
                    txtNombreProducto.setText(nombreEscrito)
                    productoLocalDB.registrarProducto(codigoBarras, nombreEscrito)
                    dialog.dismiss()
                    loteCantidadControls.edtLote.requestFocus()
                    Toast.makeText(requireContext(), "Producto asignado al código", Toast.LENGTH_SHORT).show()
                } else {
                    dialog.dismiss()
                    txtNombreProducto.requestFocus()
                    Toast.makeText(
                        requireContext(),
                        "Escribe el nombre, lote o cantidad y presiona Agregar",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            btnSecundario.setOnClickListener {
                codigoBarrasEscaneado = null
                txtCodigoEscaneado.visibility = View.GONE
                dialog.dismiss()
            }
        }

        dialog.show()
    }
}
