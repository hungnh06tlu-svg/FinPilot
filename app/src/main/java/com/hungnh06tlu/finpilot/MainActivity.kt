package com.hungnh06tlu.finpilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hungnh06tlu.finpilot.composition.FinPilotCompositionRoot
import com.hungnh06tlu.finpilot.presentation.SessionReadinessScreen
import com.hungnh06tlu.finpilot.presentation.ui.theme.FinPilotTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val appGraph =
      FinPilotCompositionRoot.create(
        activity = this,
        serverClientId = getString(R.string.google_oauth_web_client_id),
      )
    enableEdgeToEdge()
    setContent {
      FinPilotTheme {
        Scaffold(
          modifier = Modifier.fillMaxSize(),
          contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
          SessionReadinessScreen(
            appName = stringResource(R.string.app_name),
            sessionSyncContract = appGraph.sessionSyncContract,
            modifier = Modifier.padding(innerPadding),
          )
        }
      }
    }
  }
}
