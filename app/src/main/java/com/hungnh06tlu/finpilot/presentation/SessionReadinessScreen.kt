package com.hungnh06tlu.finpilot.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hungnh06tlu.finpilot.R
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.ConnectionStatusDto
import com.hungnh06tlu.finpilot.application.contract.SessionSyncContract
import com.hungnh06tlu.finpilot.application.contract.SyncHealthStatus
import kotlinx.coroutines.launch

/**
 * Presentation-only screen consuming [SessionSyncContract] exclusively (`ADR-013`–`ADR-015`).
 */
@Composable
fun SessionReadinessScreen(
  appName: String,
  sessionSyncContract: SessionSyncContract,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  var connectionStatus by remember {
    mutableStateOf(
      ConnectionStatusDto(
        isSignedIn = false,
        isDriveScopeGranted = false,
        isAccountMatchVerified = false,
        accountDisplayLabel = null,
        syncStatus = SyncHealthStatus.IDLE,
        pendingOperationsCount = 0,
        activeSpaceRef = null,
        lastSyncedEpochMillis = null,
      ),
    )
  }
  var isBusy by remember { mutableStateOf(false) }
  var feedbackMessage by remember { mutableStateOf<String?>(null) }
  var feedbackIsError by remember { mutableStateOf(false) }

  val readyMessage = stringResource(R.string.session_feedback_ready)
  val signedOutMessage = stringResource(R.string.session_feedback_signed_out)

  fun applyResult(result: AppResult<ConnectionStatusDto>, successMessage: String? = null) {
    when (result) {
      is AppResult.Success -> {
        connectionStatus = result.data
        feedbackIsError = result.data.syncStatus == SyncHealthStatus.ACCOUNT_MISMATCH
        feedbackMessage =
          when {
            result.data.syncStatus == SyncHealthStatus.ACCOUNT_MISMATCH ->
              null
            successMessage != null -> successMessage
            result.data.isAccountMatchVerified -> readyMessage
            else -> null
          }
      }
      is AppResult.Failure -> {
        feedbackIsError = true
        feedbackMessage = result.error.message
      }
    }
  }

  LaunchedEffect(sessionSyncContract) {
    isBusy = true
    val initial = sessionSyncContract.getConnectionStatus()
    applyResult(initial)
    isBusy = false
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = appName,
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.testTag("finpilot_foundation_title"),
        )
        Text(
          text = stringResource(R.string.session_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (isBusy) {
        LinearProgressIndicator(
          modifier = Modifier.fillMaxWidth().testTag("session_loading_indicator"),
        )
      }

      ElevatedCard(
        modifier = Modifier.fillMaxWidth().testTag("session_status_card"),
        colors = CardDefaults.elevatedCardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          val signInText =
            if (connectionStatus.isSignedIn) {
              val label = connectionStatus.accountDisplayLabel
              if (label.isNullOrBlank()) {
                stringResource(R.string.session_status_signed_in_unknown)
              } else {
                stringResource(R.string.session_status_signed_in_as, label)
              }
            } else {
              stringResource(R.string.session_status_not_signed_in)
            }
          SessionStatusRow(
            icon = if (connectionStatus.isSignedIn) Icons.Rounded.CheckCircle else Icons.Outlined.PersonOutline,
            label = stringResource(R.string.session_account_label),
            value = signInText,
            isPositive = connectionStatus.isSignedIn,
            isWarning = false,
          )

          HorizontalDivider()

          SessionStatusRow(
            icon = if (connectionStatus.isDriveScopeGranted) Icons.Rounded.CloudDone else Icons.Outlined.CloudOff,
            label = stringResource(R.string.session_drive_scope_label),
            value =
              if (connectionStatus.isDriveScopeGranted) {
                stringResource(R.string.session_status_drive_granted)
              } else {
                stringResource(R.string.session_status_drive_missing)
              },
            isPositive = connectionStatus.isDriveScopeGranted,
            isWarning = false,
          )

          HorizontalDivider()

          val isMismatch = connectionStatus.syncStatus == SyncHealthStatus.ACCOUNT_MISMATCH
          val matchValue =
            when {
              isMismatch -> stringResource(R.string.session_status_match_mismatch)
              connectionStatus.isAccountMatchVerified -> stringResource(R.string.session_status_match_verified)
              else -> stringResource(R.string.session_status_match_pending)
            }
          SessionStatusRow(
            icon =
              when {
                isMismatch -> Icons.Rounded.ErrorOutline
                connectionStatus.isAccountMatchVerified -> Icons.Rounded.VerifiedUser
                else -> Icons.Outlined.Lock
              },
            label = stringResource(R.string.session_account_match_label),
            value = matchValue,
            isPositive = connectionStatus.isAccountMatchVerified,
            isWarning = isMismatch,
          )
        }
      }

      val activeMessage =
        feedbackMessage
          ?: if (connectionStatus.syncStatus == SyncHealthStatus.ACCOUNT_MISMATCH) {
            stringResource(R.string.session_status_match_mismatch)
          } else {
            null
          }
      if (!activeMessage.isNullOrBlank()) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("session_feedback_banner"),
          shape = MaterialTheme.shapes.medium,
          color =
            if (feedbackIsError) {
              MaterialTheme.colorScheme.errorContainer
            } else {
              MaterialTheme.colorScheme.secondaryContainer
            },
        ) {
          Text(
            text = activeMessage,
            style = MaterialTheme.typography.bodyMedium,
            color =
              if (feedbackIsError) {
                MaterialTheme.colorScheme.onErrorContainer
              } else {
                MaterialTheme.colorScheme.onSecondaryContainer
              },
            modifier = Modifier.padding(14.dp),
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = {
            if (isBusy) return@Button
            scope.launch {
              isBusy = true
              applyResult(sessionSyncContract.requestGoogleSignIn())
              isBusy = false
            }
          },
          enabled = !isBusy,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("session_sign_in_button"),
        ) {
          Text(text = stringResource(R.string.session_action_sign_in))
        }

        FilledTonalButton(
          onClick = {
            if (isBusy) return@FilledTonalButton
            scope.launch {
              isBusy = true
              applyResult(sessionSyncContract.requestDriveAppDataAuthorization())
              isBusy = false
            }
          },
          enabled = !isBusy,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("session_drive_auth_button"),
        ) {
          Text(text = stringResource(R.string.session_action_connect_drive))
        }

        OutlinedButton(
          onClick = {
            if (isBusy) return@OutlinedButton
            scope.launch {
              isBusy = true
              applyResult(sessionSyncContract.verifyAccountSession())
              isBusy = false
            }
          },
          enabled = !isBusy,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("session_verify_button"),
        ) {
          Text(text = stringResource(R.string.session_action_verify_match))
        }

        if (connectionStatus.isSignedIn) {
          OutlinedButton(
            onClick = {
              if (isBusy) return@OutlinedButton
              scope.launch {
                isBusy = true
                applyResult(sessionSyncContract.signOutSession(), successMessage = signedOutMessage)
                isBusy = false
              }
            },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("session_sign_out_button"),
          ) {
            Text(text = stringResource(R.string.session_action_sign_out))
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      Text(
        text = stringResource(R.string.session_oauth_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SessionStatusRow(
  icon: ImageVector,
  label: String,
  value: String,
  isPositive: Boolean,
  isWarning: Boolean,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint =
        when {
          isWarning -> MaterialTheme.colorScheme.error
          isPositive -> MaterialTheme.colorScheme.primary
          else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
      modifier = Modifier.size(24.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color =
          when {
            isWarning -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
          },
      )
    }
  }
}
