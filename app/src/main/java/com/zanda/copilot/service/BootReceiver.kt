package com.zanda.copilot.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.zanda.copilot.ui.overlay.OverlayService
import timber.log.Timber

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            Timber.w("BootReceiver: overlay permission not granted, skipping auto-start")
            return
        }
        val serviceIntent = Intent(context, OverlayService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
            Timber.i("BootReceiver: started OverlayService")
        } catch (e: Exception) {
            Timber.e(e, "BootReceiver: failed to start OverlayService")
        }
    }
}
