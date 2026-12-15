package com.hungnh06tlu.finpilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hungnh06tlu.finpilot.application.ApplicationLayerMarker
import com.hungnh06tlu.finpilot.presentation.ui.theme.FinPilotTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FinPilotTheme {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
          FinPilotFoundationShell(
            appName = stringResource(R.string.app_name),
            applicationLayer = ApplicationLayerMarker.LAYER_NAME,
            modifier = Modifier.padding(innerPadding).padding(16.dp),
          )
        }
      }
    }
  }
}

@Composable
fun FinPilotFoundationShell(
  appName: String,
  applicationLayer: String,
  modifier: Modifier = Modifier,
) {
  Text(
    text = "$appName ($applicationLayer)",
    modifier = modifier.testTag("finpilot_foundation_title"),
  )
}

@Preview(showBackground = true)
@Composable
fun FinPilotFoundationShellPreview() {
  FinPilotTheme {
    FinPilotFoundationShell(appName = "FinPilot", applicationLayer = ApplicationLayerMarker.LAYER_NAME)
  }
}
