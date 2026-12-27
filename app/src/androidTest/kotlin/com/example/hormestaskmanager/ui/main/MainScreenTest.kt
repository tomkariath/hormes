package com.example.hormestaskmanager.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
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

  @Test
  fun addRoutine_countsUp_andUndoesOnLongPress() {
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Drink water")
    rule.onNodeWithText("Every day").performClick()
    rule.onNodeWithText("Several times a day").performClick()
    rule.onNodeWithText("Save").performClick()
    waitForText("New")

    rule.onNodeWithContentDescription("Drink water, done: 0 of 2").performClick()
    waitForText("50% done today")
    rule.onNodeWithContentDescription("Drink water, done: 1 of 2").performClick()
    waitForText("100% done today")
    rule.onNodeWithText("Done today").assertExists()
    rule.onNodeWithContentDescription("Drink water, done: 2 of 2").performTouchInput { longClick() }
    waitForText("50% done today")
  }

  @Test
  fun routineNotDueToday_saysWhenItIsNextDue() {
    val tomorrow = LocalDate.now(clock).plusDays(1).dayOfWeek
    val today = LocalDate.now(clock).dayOfWeek
    fun chip(day: DayOfWeek) =
      rule.onNodeWithText(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()))
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Bins")
    rule.onNodeWithText("Every day").performClick()
    rule.onNodeWithText("Every week").performClick()
    chip(today).performScrollTo().performClick()
    rule.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
    chip(tomorrow).performScrollTo().performClick()
    rule.onNodeWithText("Save").performScrollTo().performClick()
    rule.waitUntilAtLeastOneExists(hasText("Saved. Next due", substring = true), 5_000)
    rule.onNodeWithText("Nothing due today").assertExists()
  }

  @Test
  fun goodToDo_canGainASchedule_andStaysOutOfToday() {
    rule.onNodeWithText("Good to Do").performClick()
    waitForText("No Good to Do items yet")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Stretch")
    rule.onNodeWithText("Save").performClick()
    waitForText("Stretch")
    rule.onNodeWithContentDescription("Stretch").performClick()
    waitForText("Completed (1)")
    rule.onNodeWithText("Completed (1)").performClick()

    rule.onNodeWithText("Stretch").performClick()
    rule.onNodeWithText("Repeat on a schedule").performClick()
    rule.onNodeWithText("Save").performScrollTo().performClick()
    waitForText("New")
    rule.onNodeWithContentDescription("Stretch").performClick()
    waitForText("Next due: Tomorrow")

    rule.onNodeWithText("Today").performClick()
    waitForText("Nothing due today")
  }

  @Test
  fun search_findsARoutineNotDueToday_andOpensIt() {
    val start = LocalDate.now(clock).plusDays(3)
    runBlocking {
      repository.create(TaskDraft(TaskKind.ROUTINE, "Bins", rule = RepeatRule.Daily), start)
    }
    rule.onNodeWithText("One-time").performClick()
    rule.onNodeWithContentDescription("Search").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("zzz")
    waitForText("No matches for “zzz”")
    rule.onNodeWithContentDescription("Clear search").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("bin")
    waitForText("Bins")
    rule.onNodeWithContentDescription("Bins").assertIsNotEnabled()

    rule.onNodeWithText("Bins").performClick()
    rule.onNodeWithText("Delete").performScrollTo().performClick()
    waitForText("No matches for “bin”")
    rule.onNodeWithText("Undo").performClick()
    waitForText("Bins")

    // Closing search returns to the page it was opened from.
    rule.onNodeWithContentDescription("Close search").performClick()
    waitForText("No one-time tasks yet")
  }
}
