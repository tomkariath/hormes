package com.example.hormestaskmanager.lock

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import com.example.hormestaskmanager.R

/** The phone's own lock. */
interface PhoneLock {
  /** Whether the phone has a PIN, pattern or password. */
  val isSet: Boolean

  /** Asks the user to unlock. Calls [onSuccess] only if they did. */
  fun ask(onSuccess: () -> Unit)
}

/** Uses Android's own prompts, which differ by version. Create it before [activity] has started. */
class AndroidPhoneLock(private val activity: ComponentActivity) : PhoneLock {

  private val keyguard by lazy { activity.getSystemService(KeyguardManager::class.java) }

  private var onConfirmed: (() -> Unit)? = null

  private val confirm =
    activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      if (it.resultCode == Activity.RESULT_OK) onConfirmed?.invoke()
      onConfirmed = null
    }

  override val isSet: Boolean
    get() = keyguard.isDeviceSecure

  override fun ask(onSuccess: () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) showPrompt(onSuccess)
    else showPhoneScreen(onSuccess)
  }

  /** Android 10 and newer: biometrics, or else the PIN, pattern or password. */
  @RequiresApi(Build.VERSION_CODES.Q)
  private fun showPrompt(onSuccess: () -> Unit) {
    val builder =
      BiometricPrompt.Builder(activity).setTitle(activity.getString(R.string.unlock_title))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      builder.setAllowedAuthenticators(
        Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL
      )
    } else {
      @Suppress("DEPRECATION") builder.setDeviceCredentialAllowed(true)
    }
    builder
      .build()
      .authenticate(
        CancellationSignal(),
        activity.mainExecutor,
        // Errors, such as going back, are shown by the prompt and leave the app locked.
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
            onSuccess()
        },
      )
  }

  /** Android 8 and 9: the phone's screen for its PIN, pattern or password. */
  private fun showPhoneScreen(onSuccess: () -> Unit) {
    @Suppress("DEPRECATION")
    val intent =
      keyguard.createConfirmDeviceCredentialIntent(activity.getString(R.string.unlock_title), null)
    // Null if the phone has no lock.
    if (intent != null) {
      onConfirmed = onSuccess
      confirm.launch(intent)
    }
  }
}
