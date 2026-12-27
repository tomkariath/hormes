package com.example.hormestaskmanager

import android.app.Application

class HormesApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}
