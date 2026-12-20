package com.example.freshkeeper_app

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.text.SimpleDateFormat
import java.util.*

@SuppressLint("ScheduleExactAlarm")
fun programarNotificacion(
    productoNombre: String,
    fechaVencimiento: String,
    context: Context,
    categoria: String = ""
) {
    if (!AppSettings.areNotificationsEnabled(context)) return

    val formato = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply {
        isLenient = false
    }
    val fechaVencimientoDate = try {
        formato.parse(fechaVencimiento.trim())
    } catch (_: Exception) {
        null
    } ?: return

    val ahora = System.currentTimeMillis()

    val calendarVencimiento = Calendar.getInstance().apply {
        time = fechaVencimientoDate
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    val calendarDosSemanasAntes = Calendar.getInstance().apply {
        time = fechaVencimientoDate
        add(Calendar.DAY_OF_MONTH, -14)
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    if (calendarVencimiento.timeInMillis > ahora) {
        val intentVencimiento = Intent(context, NotificacionReceiver::class.java).apply {
            putExtra("productoNombre", productoNombre)
            putExtra("mensaje", "¡Este producto vence hoy!")
            putExtra("tipoAlerta", "hoy")
            putExtra("categoria", categoria)
        }
        val requestCodeHoy = "${productoNombre}_${fechaVencimiento}_hoy".hashCode()
        val pendingIntentVencimiento = PendingIntent.getBroadcast(
            context,
            requestCodeHoy,
            intentVencimiento,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        programarAlarmaSegura(alarmManager, calendarVencimiento.timeInMillis, pendingIntentVencimiento)
    }

    if (calendarDosSemanasAntes.timeInMillis > ahora) {
        val intentDosSemanas = Intent(context, NotificacionReceiver::class.java).apply {
            putExtra("productoNombre", productoNombre)
            putExtra("mensaje", "¡Este producto vence en 2 semanas!")
            putExtra("tipoAlerta", "2semanas")
            putExtra("categoria", categoria)
        }
        val requestCode2Semanas = "${productoNombre}_${fechaVencimiento}_2semanas".hashCode()
        val pendingIntentDosSemanas = PendingIntent.getBroadcast(
            context,
            requestCode2Semanas,
            intentDosSemanas,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        programarAlarmaSegura(alarmManager, calendarDosSemanasAntes.timeInMillis, pendingIntentDosSemanas)
    }
}

private fun programarAlarmaSegura(
    alarmManager: AlarmManager,
    triggerAtMillis: Long,
    pendingIntent: PendingIntent
) {
    val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
    if (canExact) {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }
}
