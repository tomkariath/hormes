package com.example.hormestaskmanager

import android.app.Application
import kotlinx.coroutines.launch

class HormesApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    container.scope.launch { container.reminders.keepUpToDate() }
  }
}
