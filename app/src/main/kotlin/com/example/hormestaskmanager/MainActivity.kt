package com.example.hormestaskmanager

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.example.hormestaskmanager.lock.AndroidPhoneLock
import com.example.hormestaskmanager.lock.AppLockGate
import com.example.hormestaskmanager.ui.theme.HormesTaskManagerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val appLock by lazy { (application as HormesApp).container.appLock }
  private val phoneLock = AndroidPhoneLock(this)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // The title bar is black in both themes, so the status bar icons are always light.
    enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
    setContent {
      HormesTaskManagerTheme { Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        AppLockGate(appLock, phoneLock) { isOn, onToggle -> MainNavigation(isOn, onToggle) }
      } }
    }
    lifecycleScope.launch { appLock.isOn.collect { hideFromRecents(it != false) } }
  }

  override fun onStart() {
    appLock.onReturn()
    super.onStart()
  }

  override fun onStop() {
    super.onStop()
    appLock.onLeave()
  }

  /** The list of recent apps shows a picture of the app, also while it is locked. */
  private fun hideFromRecents(hide: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      setRecentsScreenshotEnabled(!hide)
    } else if (hide) {
      // The only way before Android 13. It also blocks screenshots.
      window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
  }
}
