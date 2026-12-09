package com.example.stepcounter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.example.stepcounter.ui.StepApp
import com.example.stepcounter.ui.StepTheme
import com.example.stepcounter.ui.StepViewModel

class MainActivity : ComponentActivity() {
    private val vm: StepViewModel by viewModels()

    private fun activityPermissionGranted() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.ACTIVITY_RECOGNITION
    ) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            var granted by remember { mutableStateOf(activityPermissionGranted()) }

            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {
                granted = activityPermissionGranted()
                if (granted) vm.ensureServiceRunning()
            }

            val request = {
                val perms = buildList {
                    add(Manifest.permission.ACTIVITY_RECOGNITION)
                    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                }
                launcher.launch(perms.toTypedArray())
            }

            // Ask on first launch if needed; start tracking if already granted.
            androidx.compose.runtime.LaunchedEffect(Unit) {
                if (granted) vm.ensureServiceRunning() else request()
            }

            StepTheme {
                StepApp(vm, hasPermission = granted, onRequestPermission = { request() })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (activityPermissionGranted()) vm.ensureServiceRunning()
    }
}
