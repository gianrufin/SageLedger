package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Rebinds SageLedger's notification listener automatically after device reboot or app updates.
 */
class CaptureRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Log.d(TAG, "Received $action — checking notification listener binding.")
            TransactionNotificationListenerService.requestRebindIfNeeded(
                context = context.applicationContext,
                force = true
            )
        }
    }

    private companion object {
        const val TAG = "CaptureRecoveryReceiver"
    }
}
