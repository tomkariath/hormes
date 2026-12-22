package com.example.hormestaskmanager.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    composeTestRule.setContent { MainScreen() }
  }

  @Test
  fun showsThreeTabs_andTodayFirst() {
    composeTestRule.onNodeWithText("Today").assertExists()
    composeTestRule.onNodeWithText("One-time").assertExists()
    composeTestRule.onNodeWithText("Good to Do").assertExists()
    composeTestRule.onNodeWithText("Nothing due today").assertExists()
  }

  @Test
  fun tappingTab_showsItsPage() {
    composeTestRule.onNodeWithText("Good to Do").performClick()
    composeTestRule.onNodeWithText("No Good to Do items yet").assertExists()
  }
}
