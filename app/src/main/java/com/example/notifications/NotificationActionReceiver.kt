package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.example.core.configureAppCheck
import com.example.data.repository.LedgerRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val notifId = intent.getIntExtra(SpendingAlertNotifier.EXTRA_NOTIFICATION_ID, 0)

        if (action == SpendingAlertNotifier.ACTION_DISMISS_TEST_ALERT) {
            SpendingAlertNotifier.cancelNotification(appContext, "test", notifId)
            showToast(appContext, "Popup alert verified!")
            return
        }

        val txId = intent.getStringExtra(SpendingAlertNotifier.EXTRA_TRANSACTION_ID).orEmpty()
        val resolvedNotifId = if (notifId != 0) notifId else txId.hashCode()
        val merchant = intent.getStringExtra(SpendingAlertNotifier.EXTRA_MERCHANT_NAME)
            ?.takeIf { it.isNotBlank() } ?: "purchase"

        if (txId.isBlank()) return

        if (FirebaseApp.getApps(appContext).isEmpty()) {
            runCatching {
                FirebaseApp.initializeApp(appContext)
                configureAppCheck(appContext, null)
            }
        }
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            showToast(appContext, "Sign in to SageLedger to manage alerts")
            return
        }

        val pendingResult = goAsync()
        val repository = LedgerRepository(appContext)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    SpendingAlertNotifier.ACTION_CONFIRM_ALERT -> {
                        repository.confirmTransactionById(uid, txId)
                            .onSuccess {
                                SpendingAlertNotifier.cancelNotification(appContext, txId, resolvedNotifId)
                                showToast(appContext, "Confirmed $merchant")
                            }
                            .onFailure {
                                showToast(appContext, "Could not confirm right now")
                            }
                    }
                    SpendingAlertNotifier.ACTION_DELETE_ALERT -> {
                        repository.deleteTransaction(uid, txId)
                            .onSuccess {
                                SpendingAlertNotifier.cancelNotification(appContext, txId, resolvedNotifId)
                                showToast(appContext, "Removed $merchant alert")
                            }
                            .onFailure {
                                showToast(appContext, "Could not delete alert")
                            }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed handling notification action $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val TAG = "NotifActionReceiver"
    }
}
