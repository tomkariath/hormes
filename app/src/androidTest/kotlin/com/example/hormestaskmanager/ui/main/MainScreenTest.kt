package com.example.hormestaskmanager.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [MainScreen], on an in-memory database. */
@OptIn(ExperimentalTestApi::class)
class MainScreenTest {

  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

  private val clock = Clock.systemDefaultZone()
  private lateinit var database: HormesDatabase
  private lateinit var repository: TaskRepository

  @Before
  fun setup() {
    database = Room.inMemoryDatabaseBuilder(rule.activity, HormesDatabase::class.java).build()
    repository = TaskRepository(database, clock)
    val viewModel = MainViewModel(repository, clock)
    rule.setContent { MainScreen(viewModel = viewModel) }
  }

  @After fun tearDown() = database.close()

  private fun waitForText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)

  @Test
  fun showsThreeTabs_andTodayFirst() {
    waitForText("Nothing due today")
    rule.onNodeWithText("Today").assertExists()
    rule.onNodeWithText("One-time").assertExists()
    rule.onNodeWithText("Good to Do").assertExists()
  }

  @Test
  fun tappingTab_showsItsPage() {
    rule.onNodeWithText("Good to Do").performClick()
    waitForText("No Good to Do items yet")
  }

  @Test
  fun addTask_thenDelete_thenUndo() {
    rule.onNodeWithText("One-time").performClick()
    waitForText("No one-time tasks yet")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Save").assertIsNotEnabled()
    rule.onNodeWithText("Title").performTextInput("Post letter")
    rule.onNodeWithText("Save").performClick()
    waitForText("Post letter")

    rule.onNodeWithText("Post letter").performClick()
    rule.onNodeWithText("Delete").performClick()
    waitForText("No one-time tasks yet")
    rule.onNodeWithText("Undo").performClick()
    waitForText("Post letter")
  }

  @Test
  fun taskDueToday_isInToday_andMovesToDoneWhenChecked() {
    runBlocking {
      repository.create(TaskDraft(TaskKind.ONE_TIME, "Pay rent", dueDate = LocalDate.now(clock)))
    }
    waitForText("One-time tasks")
    rule.onNodeWithContentDescription("Pay rent").performClick()
    waitForText("Done today")
    rule.onNodeWithContentDescription("Pay rent").performClick()
    waitForText("One-time tasks")
  }
}
