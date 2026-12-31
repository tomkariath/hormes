package com.example.hormestaskmanager

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.hormestaskmanager.ui.main.MainScreen

@Composable
fun MainNavigation(appLockOn: Boolean, onAppLockClick: () -> Unit) {
  val backStack = rememberNavBackStack(Main)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider = entryProvider { 
      entry<Main> { MainScreen(appLockOn = appLockOn, onAppLockClick = onAppLockClick) }
     },
  )
}
