package com.example.freshkeeper_app

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File

class ajustes_fragment : Fragment() {

    private lateinit var switchModoOscuro: SwitchMaterial
    private lateinit var switchNotificaciones: SwitchMaterial
    private lateinit var tvEstadoModoOscuro: TextView
    private lateinit var tvEstadoNotificaciones: TextView
    private lateinit var tvEstadoActualizar: TextView
    private lateinit var pbActualizar: ProgressBar
    private lateinit var pbDescargaApk: ProgressBar
    private lateinit var tvChevronActualizar: TextView

    private var isUpdating = false
    private var pendingApkFile: File? = null

    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (!isAdded) return@registerForActivityResult
        val file = pendingApkFile
        if (file != null && file.exists() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || requireContext().packageManager.canRequestPackageInstalls())
        ) {
            pendingApkFile = null
            lanzarInstalador(file)
        } else if (file != null) {
            Toast.makeText(
                requireContext(),
                "Activa el permiso para instalar aplicaciones desconocidas y vuelve a intentarlo.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!isAdded) return@registerForActivityResult
        if (granted) {
            reprogramarNotificacionesUsuario()
            Toast.makeText(requireContext(), "Notificaciones activadas", Toast.LENGTH_SHORT).show()
        } else {
            AppSettings.setNotificationsEnabled(requireContext(), false)
            switchNotificaciones.isChecked = false
            actualizarSubtitulos()
            Toast.makeText(
                requireContext(),
                "Permiso de notificaciones denegado en el sistema",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_ajustes_fragment, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        switchModoOscuro = view.findViewById(R.id.switchModoOscuro)
        switchNotificaciones = view.findViewById(R.id.switchNotificaciones)
        tvEstadoModoOscuro = view.findViewById(R.id.tvEstadoModoOscuro)
        tvEstadoNotificaciones = view.findViewById(R.id.tvEstadoNotificaciones)
        tvEstadoActualizar = view.findViewById(R.id.tvEstadoActualizar)
        pbActualizar = view.findViewById(R.id.pbActualizar)
        pbDescargaApk = view.findViewById(R.id.pbDescargaApk)
        tvChevronActualizar = view.findViewById(R.id.tvChevronActualizar)

        view.findViewById<ImageView>(R.id.btnVolverAjustes).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        val ctx = requireContext()
        val versionActual = AppUpdater.getCurrentVersionName(ctx)
        tvEstadoActualizar.text = "Versión actual: $versionActual • Buscar en producción"

        view.findViewById<View>(R.id.rowActualizarApp).setOnClickListener {
            if (!isUpdating) {
                comprobarActualizacion()
            }
        }
        switchModoOscuro.isChecked = AppSettings.isDarkModeEnabled(ctx)
        switchNotificaciones.isChecked = AppSettings.areNotificationsEnabled(ctx)
        actualizarSubtitulos()

        view.findViewById<View>(R.id.rowModoOscuro).setOnClickListener {
            switchModoOscuro.toggle()
        }

        view.findViewById<View>(R.id.rowNotificaciones).setOnClickListener {
            switchNotificaciones.toggle()
        }

        switchModoOscuro.setOnCheckedChangeListener { _, isChecked ->
            AppSettings.setDarkModeEnabled(requireContext(), isChecked)
            actualizarSubtitulos()
        }

        switchNotificaciones.setOnCheckedChangeListener { _, isChecked ->
            AppSettings.setNotificationsEnabled(requireContext(), isChecked)
            actualizarSubtitulos()

            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        requireContext(),
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    reprogramarNotificacionesUsuario()
                    Toast.makeText(requireContext(), "Notificaciones activadas", Toast.LENGTH_SHORT).show()
                }
            } else {
                val nm = requireContext().getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancelAll()
                Toast.makeText(requireContext(), "Notificaciones desactivadas", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun actualizarSubtitulos() {
        val dark = switchModoOscuro.isChecked
        val notif = switchNotificaciones.isChecked

        tvEstadoModoOscuro.text = if (dark) "Activado (tema oscuro)" else "Desactivado (tema claro)"
        tvEstadoNotificaciones.text = if (notif) {
            "Activadas • Alertas 7 días antes y el día del vencimiento"
        } else {
            "Desactivadas • No recibirás alertas de vencimiento"
        }
    }

    private fun reprogramarNotificacionesUsuario() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val safeContext = requireContext().applicationContext
        FirebaseFirestore.getInstance()
            .collection("usuarios")
            .document(uid)
            .collection("productos")
            .get()
            .addOnSuccessListener { snapshot ->
                for (doc in snapshot.documents) {
                    val nombre = doc.getString("nombre") ?: continue
                    val fechaVenc = doc.getString("fechaVencimiento") ?: continue
                    try {
                        programarNotificacion(nombre, fechaVenc, safeContext)
                    } catch (_: Exception) { }
                }
            }
    }

    private fun comprobarActualizacion() {
        isUpdating = true
        pbActualizar.visibility = View.VISIBLE
        tvChevronActualizar.visibility = View.GONE
        tvEstadoActualizar.text = "Buscando actualización en producción..."

        val ctx = requireContext()
        AppUpdater.checkForUpdate(ctx) { result ->
            if (!isAdded) return@checkForUpdate
            pbActualizar.visibility = View.GONE
            tvChevronActualizar.visibility = View.VISIBLE

            result.onSuccess { info ->
                isUpdating = false
                val versionActual = AppUpdater.getCurrentVersionName(requireContext())
                tvEstadoActualizar.text = "Versión actual: $versionActual • Buscar en producción"

                if (info.isUpdateAvailable) {
                    AlertDialog.Builder(requireContext())
                        .setTitle("Nueva actualización disponible")
                        .setMessage(
                            "Versión disponible: ${info.remoteVersionName}\n\n${info.changelog}"
                        )
                        .setPositiveButton("Descargar e instalar") { _, _ ->
                            iniciarDescargaEInstalacion(info.apkUrl)
                        }
                        .setNegativeButton("Más tarde", null)
                        .show()
                } else {
                    AlertDialog.Builder(requireContext())
                        .setTitle("Aplicación actualizada")
                        .setMessage(
                            "Ya tienes la última versión disponible (${info.remoteVersionName}) de la rama producción."
                        )
                        .setPositiveButton("Aceptar", null)
                        .setNeutralButton("Reinstalar APK") { _, _ ->
                            iniciarDescargaEInstalacion(info.apkUrl)
                        }
                        .show()
                }
            }.onFailure { err ->
                isUpdating = false
                val versionActual = AppUpdater.getCurrentVersionName(requireContext())
                tvEstadoActualizar.text = "Versión actual: $versionActual • Error al comprobar"
                Toast.makeText(
                    requireContext(),
                    "No se pudo verificar la actualización: ${err.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun iniciarDescargaEInstalacion(apkUrl: String) {
        isUpdating = true
        pbActualizar.visibility = View.VISIBLE
        tvChevronActualizar.visibility = View.GONE
        pbDescargaApk.visibility = View.VISIBLE
        pbDescargaApk.progress = 0
        tvEstadoActualizar.text = "Descargando actualización... 0%"

        AppUpdater.downloadApk(
            context = requireContext(),
            apkUrl = apkUrl,
            onProgress = { percent ->
                if (!isAdded) return@downloadApk
                pbDescargaApk.progress = percent
                tvEstadoActualizar.text = "Descargando actualización... $percent%"
            },
            onComplete = { result ->
                if (!isAdded) return@downloadApk
                isUpdating = false
                pbActualizar.visibility = View.GONE
                tvChevronActualizar.visibility = View.VISIBLE
                pbDescargaApk.visibility = View.GONE
                val versionActual = AppUpdater.getCurrentVersionName(requireContext())
                tvEstadoActualizar.text = "Versión actual: $versionActual • Buscar en producción"

                result.onSuccess { apkFile ->
                    instalarApk(apkFile)
                }.onFailure { err ->
                    Toast.makeText(
                        requireContext(),
                        "Error al descargar el APK: ${err.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }

    private fun instalarApk(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !requireContext().packageManager.canRequestPackageInstalls()
        ) {
            pendingApkFile = apkFile
            AlertDialog.Builder(requireContext())
                .setTitle("Permiso requerido")
                .setMessage(
                    "Para actualizar FreshKeeper directamente, permite instalar aplicaciones desde esta fuente en los ajustes del sistema."
                )
                .setPositiveButton("Permitir") { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${requireContext().packageName}")
                    )
                    installPermissionLauncher.launch(intent)
                }
                .setNegativeButton("Cancelar", null)
                .show()
            return
        }
        lanzarInstalador(apkFile)
    }

    private fun lanzarInstalador(apkFile: File) {
        try {
            startActivity(AppUpdater.buildInstallIntent(requireContext(), apkFile))
        } catch (e: Exception) {
            Toast.makeText(
                requireContext(),
                "No se pudo abrir el instalador: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
