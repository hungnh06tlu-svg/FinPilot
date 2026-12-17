package com.hungnh06tlu.finpilot.composition

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.hungnh06tlu.finpilot.infrastructure.auth.AuthActivityHost
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveResolutionResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Activity-scoped implementation of [AuthActivityHost] bridging foreground [ComponentActivity]
 * context and `StartIntentSenderForResult` resolution strictly inside the composition root (`ADR-019`).
 *
 * Must be constructed during [ComponentActivity.onCreate] before reaching `STARTED` so the
 * [ActivityResultLauncher] registration satisfies AndroidX Lifecycle invariants.
 */
class ActivityAuthHost(
  private val activity: ComponentActivity,
) : AuthActivityHost {

  private val resolutionMutex = Mutex()
  private val pendingLock = Any()
  private var activeResolution: CompletableDeferred<DriveResolutionResult>? = null

  private val driveResolutionLauncher: ActivityResultLauncher<IntentSenderRequest> =
    activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      val outcome =
        DriveResolutionResult(
          isOk = result.resultCode == Activity.RESULT_OK,
          isCanceled = result.resultCode == Activity.RESULT_CANCELED,
          data = result.data,
        )
      val deferred =
        synchronized(pendingLock) {
          activeResolution.also { activeResolution = null }
        }
      deferred?.complete(outcome)
    }

  override fun requireActivityContext(): Context {
    if (activity.isFinishing || activity.isDestroyed) {
      throw IllegalStateException("Foreground Activity is finishing or destroyed.")
    }
    return activity
  }

  override suspend fun launchDriveResolution(pendingIntent: PendingIntent): DriveResolutionResult =
    resolutionMutex.withLock {
      requireActivityContext()
      val deferred = CompletableDeferred<DriveResolutionResult>()
      synchronized(pendingLock) {
        activeResolution?.cancel()
        activeResolution = deferred
      }
      try {
        val request = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
        driveResolutionLauncher.launch(request)
        deferred.await()
      } finally {
        synchronized(pendingLock) {
          if (activeResolution === deferred) {
            activeResolution = null
          }
        }
      }
    }
}
