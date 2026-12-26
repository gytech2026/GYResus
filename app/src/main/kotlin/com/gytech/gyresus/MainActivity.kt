package com.gytech.gyresus

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.gytech.gyresus.audio.ResusForegroundService
import com.gytech.gyresus.ui.GYResusRoot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class MainActivity : AppCompatActivity() {
    private val openSessionRequests = MutableStateFlow(0)
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (intent?.action == ResusForegroundService.ACTION_OPEN_ACTIVE_SESSION) {
            openSessionRequests.update { it + 1 }
        }
        setContent {
            GYResusRoot(
                viewModel = appViewModel,
                openSessionRequests = openSessionRequests,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ResusForegroundService.ACTION_OPEN_ACTIVE_SESSION) {
            openSessionRequests.update { it + 1 }
        }
    }
}
