package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.CurrencyFormatter

object SpendingAlertNotifier {

    const val CHANNEL_ID = "spending_alerts"
    const val EXTRA_TRANSACTION_ID = "extra_review_transaction_id"
    const val EXTRA_NOTIFICATION_ID = "extra_review_notification_id"
    const val EXTRA_MERCHANT_NAME = "extra_review_merchant_name"

    const val ACTION_CONFIRM_ALERT = "com.example.notifications.ACTION_CONFIRM_ALERT"
    const val ACTION_DELETE_ALERT = "com.example.notifications.ACTION_DELETE_ALERT"
    const val ACTION_DISMISS_TEST_ALERT = "com.example.notifications.ACTION_DISMISS_TEST_ALERT"

    private const val TEST_NOTIFICATION_ID = 900_771

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.channel_spending_alerts_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.channel_spending_alerts_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasPostPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun cancelNotification(context: Context, transactionId: String, notificationId: Int = transactionId.hashCode()) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }
    }

    fun showTestPurchaseAlert(context: Context, currencyCode: String): Boolean {
        if (!hasPostPermission(context)) return false
        ensureChannel(context)

        val formattedAmount = CurrencyFormatter.formatCents(12_000L, currencyCode)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID + 1,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val looksGoodIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DISMISS_TEST_ALERT
            putExtra(EXTRA_NOTIFICATION_ID, TEST_NOTIFICATION_ID)
        }
        val looksGoodPendingIntent = PendingIntent.getBroadcast(
            context,
            TEST_NOTIFICATION_ID + 2,
            looksGoodIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ledger)
            .setContentTitle("Test Alert · Sample Coffee · $formattedAmount")
            .setContentText("Popup alerts are working! Nothing was added to your ledger.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Your SageLedger alert channel and action buttons are working properly. Tap \"Looks Good\" to dismiss — nothing was saved to your spending."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Looks Good", looksGoodPendingIntent)
            .build()

        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
                true
            } else {
                false
            }
        } catch (_: SecurityException) {
            false
        }
    }

    fun showPurchaseCapturedAlert(
        context: Context,
        transactionId: String,
        merchant: String,
        amountCents: Long,
        categoryLabel: String,
        currencyCode: String
    ) {
        if (!hasPostPermission(context)) return
        ensureChannel(context)

        val formattedAmount = CurrencyFormatter.formatCents(amountCents, currencyCode)
        val notificationId = transactionId.hashCode()
        val baseReq = notificationId * 31

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRANSACTION_ID, transactionId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            baseReq + 1,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val confirmIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_CONFIRM_ALERT
            putExtra(EXTRA_TRANSACTION_ID, transactionId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_MERCHANT_NAME, merchant)
        }
        val confirmPendingIntent = PendingIntent.getBroadcast(
            context,
            baseReq + 2,
            confirmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val quickEditIntent = Intent(context, QuickEditNotificationActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            putExtra(EXTRA_TRANSACTION_ID, transactionId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val quickEditPendingIntent = PendingIntent.getActivity(
            context,
            baseReq + 3,
            quickEditIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DELETE_ALERT
            putExtra(EXTRA_TRANSACTION_ID, transactionId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_MERCHANT_NAME, merchant)
        }
        val deletePendingIntent = PendingIntent.getBroadcast(
            context,
            baseReq + 4,
            deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ledger)
            .setContentTitle("Purchase from $merchant · $formattedAmount")
            .setContentText("Recorded under $categoryLabel. Confirm, Quick Edit, or Delete below.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$formattedAmount recorded under $categoryLabel. Use Confirm, Quick Edit, or Delete without opening the app — or tap to review in SageLedger."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Confirm", confirmPendingIntent)
            .addAction(0, "Quick Edit", quickEditPendingIntent)
            .addAction(0, "Delete", deletePendingIntent)
            .build()

        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
            }
        } catch (_: SecurityException) {
            // Permission may be revoked concurrently by the user.
        }
    }
}
