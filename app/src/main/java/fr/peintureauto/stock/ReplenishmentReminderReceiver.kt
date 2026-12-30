package fr.peintureauto.stock

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

object ReplenishmentReminder {
    private const val CHANNEL_ID = "replenishment"
    private const val CHANNEL_NAME = "Rappels de réapprovisionnement"

    fun schedule(context: Context, product: Product) {
        val intent = reminderIntent(context, product.id.toInt())
            .putExtra("productName", product.name)
            .putExtra("quantity", product.quantity)
        val pendingIntent = PendingIntent.getBroadcast(context, product.id.toInt(), intent, pendingFlags())
        val alarm = context.getSystemService(AlarmManager::class.java)
        alarm.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }

    fun cancel(context: Context, productId: Long) {
        val requestCode = productId.toInt()
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            reminderIntent(context, requestCode),
            pendingFlags() or PendingIntent.FLAG_NO_CREATE
        ) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun notify(context: Context, productName: String, quantity: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Réapprovisionnement à prévoir")
            .setContentText("$productName : $quantity en stock. Pensez à commander.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        manager.notify(productName.hashCode(), notification)
    }

    private fun reminderIntent(context: Context, requestCode: Int) =
        Intent(context, ReplenishmentReminderReceiver::class.java).setAction("replenishment.$requestCode")

    private fun pendingFlags() = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}

class ReplenishmentReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val productName = intent.getStringExtra("productName") ?: return
        ReplenishmentReminder.notify(context, productName, intent.getIntExtra("quantity", 0))
    }
}
