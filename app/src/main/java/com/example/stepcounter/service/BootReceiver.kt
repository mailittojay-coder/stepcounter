package com.example.stepcounter.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.stepcounter.data.StepRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Restarts tracking after the phone reboots (if the user left tracking on). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (StepRepository.get(context).settings.current().trackingEnabled) {
                    StepService.start(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
