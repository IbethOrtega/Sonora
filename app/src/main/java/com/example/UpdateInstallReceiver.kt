package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import com.example.data.network.GitHubUpdateChecker
import com.example.data.network.InAppUpdateInstallBus

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirmIntent != null) {
                    InAppUpdateInstallBus.dispatchPendingUserAction(context, confirmIntent)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                GitHubUpdateChecker.deleteAllCachedUpdateFiles(context)
                InAppUpdateInstallBus.emitSuccess()
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    runCatching { context.startActivity(launchIntent) }
                }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                InAppUpdateInstallBus.emitAborted()
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?.takeIf { it.isNotBlank() }
                    ?: "No se pudo completar la instalación ($status)."
                InAppUpdateInstallBus.emitFailure(msg)
            }
        }
    }
}
