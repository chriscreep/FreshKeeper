package com.example.freshkeeper_app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class NotificacionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!AppSettings.areNotificationsEnabled(context)) return

        val productoNombre = intent.getStringExtra("productoNombre") ?: "Producto"
        val mensaje = intent.getStringExtra("mensaje") ?: "Revisa tu producto en FreshKeeper"
        val tipoAlerta = intent.getStringExtra("tipoAlerta")
        val categoria = intent.getStringExtra("categoria") ?: ""

        val esAlertaHoy = when (tipoAlerta) {
            "hoy" -> true
            "2semanas", "semana" -> false
            else -> mensaje.contains("hoy", ignoreCase = true)
        }

        val soundResId = if (esAlertaHoy) R.raw.sonido_hoy else R.raw.sonido_1_semana
        val soundUri = Uri.parse("android.resource://${context.packageName}/$soundResId")

        val channelId = if (esAlertaHoy) {
            "freshkeeper_channel_hoy"
        } else {
            "freshkeeper_channel_2semanas"
        }
        val channelName = if (esAlertaHoy) {
            "Alertas: vence hoy"
        } else {
            "Alertas: vence en 2 semanas"
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                channelId,
                channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(soundUri, audioAttributes)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notificationIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val categoryIconRes = obtenerIconoCategoria(categoria)
        val largeIcon = BitmapFactory.decodeResource(context.resources, categoryIconRes)

        val notificationBuilder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_logo_sinfondo)
            .setColor(ContextCompat.getColor(context, R.color.green_primary))
            .setContentTitle("FreshKeeper - Vencimiento")
            .setContentText("$productoNombre - $mensaje")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(soundUri)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        if (largeIcon != null) {
            notificationBuilder.setLargeIcon(largeIcon)
        }

        val notification = notificationBuilder.build()

        notificationManager.notify(System.currentTimeMillis().toInt(), notification)
    }
}
