package com.example.hormestaskmanager.ui.main

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsMatcher.Companion.expectValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.room.Room
import com.example.hormestaskmanager.data.Backups
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.StepDraft
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import java.io.File
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
  private lateinit var viewModel: MainViewModel

  @Before
  fun setup() {
    database = Room.inMemoryDatabaseBuilder(rule.activity, HormesDatabase::class.java).build()
    repository = TaskRepository(database, clock)
    viewModel = MainViewModel(repository, Backups(rule.activity, repository), clock)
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
  fun restore_asksFirst_thenReplacesTasks() {
    val file = File(rule.activity.cacheDir, "test-backup.db")
    try {
      runBlocking { repository.create(TaskDraft(TaskKind.ONE_TIME, "Old", dueDate = LocalDate.now(clock))) }
      viewModel.backUp(Uri.fromFile(file))
      waitForText("Backed up 1 task")
      runBlocking { repository.create(TaskDraft(TaskKind.ONE_TIME, "New", dueDate = LocalDate.now(clock))) }
      waitForText("New")

      viewModel.openBackup(Uri.fromFile(file))
      waitForText("Replace all tasks?")
      rule.onNodeWithText("Cancel").performClick()
      rule.onNodeWithText("New").assertExists()

      viewModel.openBackup(Uri.fromFile(file))
      waitForText("Replace all tasks?")
      rule.onNodeWithText("Replace").performClick()
      waitForText("Restored 1 task")
      rule.waitUntilDoesNotExist(hasText("New"), 5_000)
      rule.onNodeWithText("Old").assertExists()
    } finally {
      file.delete()
    }
  }

  @Test
  fun slidingRight_skipsATask_andCanBeUndone() {
    runBlocking {
      repository.create(TaskDraft(TaskKind.ONE_TIME, "Pay rent", dueDate = LocalDate.now(clock)))
      repository.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily))
    }
    waitForText("Pay rent")
    waitForText("Run")
    for (name in listOf("Pay rent", "Run")) {
      rule.onNodeWithText(name).performTouchInput { swipeRight() }
      waitForText("Won’t do “$name”")
      rule.onNodeWithText("Back on Tomorrow").assertExists()
      rule.onNodeWithContentDescription("One day more").performClick()
      rule.onNodeWithText("For 2 days").assertExists()
      rule.onNodeWithText("Won’t do").performClick()
      rule.waitUntilAtLeastOneExists(hasText("$name: won’t do.", substring = true), 5_000)
      rule.waitUntilDoesNotExist(hasText(name), 5_000)
      rule.onNodeWithText("Undo").performClick()
      waitForText(name)
    }
  }

  @Test
  fun slidingLeftOnARow_turnsThePage_andAShortSlideDoesNothing() {
    runBlocking { repository.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily)) }
    waitForText("Run")
    rule.onNodeWithText("Run").performTouchInput {
      swipe(center, center + Offset(60.dp.toPx(), 0f), durationMillis = 300)
    }
    rule.waitForIdle()
    rule.onNodeWithText("Won’t do “Run”").assertDoesNotExist()
    rule.onNodeWithText("Run").performTouchInput { swipeLeft() }
    waitForText("No one-time tasks yet")
    rule.onNodeWithText("No one-time tasks yet").assertIsDisplayed()
  }

  @Test
  fun skippedRoutine_canBeBroughtBack() {
    runBlocking {
      val id = repository.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily))
      repository.skip(id, 5)
    }
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Search").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("run")
    waitForText("Run")
    rule.onNodeWithText("Run").performClick()
    waitForText("Bring back today")
    rule.onNodeWithText("Bring back today").performClick()
    rule.waitUntilDoesNotExist(hasText("Bring back today"), 5_000)
    rule.onNodeWithText("Mark done").assertIsEnabled()
  }

  @Test
  fun checklist_isAddedInTheEditor_andTheLastStepMarksTheTaskDone() {
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Morning")
    rule.onNodeWithText("Add step").performScrollTo().performClick()
    rule.onNodeWithText("Step 1").performTextInput("Make bed")
    // Enter adds the next one.
    rule.onNodeWithText("Step 1").performImeAction()
    waitForText("Step 2")
    rule.onNodeWithText("Step 2").performTextInput("Stretch")
    rule.onNodeWithText("Save").performScrollTo().performClick()
    waitForText("0 of 2 steps")

    rule.onNodeWithText("Morning").performClick()
    waitForText("Make bed")
    rule.onNodeWithText("Make bed").performClick()
    waitForText("1 of 2 steps")
    rule.onNodeWithText("Mark done").assertExists()
    rule.onNodeWithText("Stretch").performClick()
    waitForText("Morning: done")
    waitForText("Undo today")
    rule.onNodeWithText("Undo").performClick()
    waitForText("1 of 2 steps")
    rule.onNodeWithText("Mark done").assertExists()
  }

  @Test
  fun oneTimeTaskWithSteps_opensItsChecklist() {
    runBlocking {
      val steps = listOf(StepDraft("Buy stamp"), StepDraft("Post it"))
      repository.create(
        TaskDraft(TaskKind.ONE_TIME, "Letter", dueDate = LocalDate.now(clock), steps = steps)
      )
    }
    waitForText("0 of 2 steps")
    rule.onNodeWithText("Letter").performClick()
    waitForText("Buy stamp")
    rule.onNodeWithText("Buy stamp").performClick()
    waitForText("1 of 2 steps")
    rule.onNodeWithText("Post it").performClick()
    waitForText("Mark not done")
    rule.onNodeWithText("Post it").performClick()
    waitForText("Mark done")
    rule.onNodeWithText("Edit").performClick()
    rule.onNodeWithContentDescription("Remove step 1").performScrollTo().performClick()
    rule.onNodeWithText("Save").performScrollTo().performClick()
    waitForText("0 of 1 step")
    rule.onNodeWithText("Buy stamp").assertDoesNotExist()
    rule.onNodeWithContentDescription("Back").performClick()
    waitForText("0% done today")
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
    // What is done starts out of sight.
    waitForText("Done today (1)")
    rule.onNodeWithContentDescription("Pay rent").assertDoesNotExist()
    rule.onNodeWithText("Done today (1)").performClick()
    waitForText("Pay rent")
    rule.onNodeWithContentDescription("Pay rent").performClick()
    waitForText("One-time tasks")
  }

  @Test
  fun addRoutine_longPressCountsUp_andUndoes() {
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Drink water")
    rule.onNodeWithText("Every day").performClick()
    rule.onNodeWithText("Several times a day").performClick()
    rule.onNodeWithText("Save").performClick()
    waitForText("0% done today")

    fun longPress() = rule.onNodeWithText("Drink water").performTouchInput { longClick() }
    longPress()
    waitForText("50% done today")
    longPress()
    waitForText("100% done today")
    rule.onNodeWithText("Done today (1)").performClick()
    waitForText("Drink water")
    longPress()
    waitForText("50% done today")
    longPress()
    waitForText("Drink water, done: 2 of 2")
    rule.onNodeWithText("Undo").performClick()
    waitForText("50% done today")
  }

  @Test
  fun routineNotDueToday_saysWhenItIsNextDue() {
    val tomorrow = LocalDate.now(clock).plusDays(1).dayOfWeek
    fun chip(day: DayOfWeek) =
      rule.onNodeWithText(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()))
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Bins")
    rule.onNodeWithText("Every day").performClick()
    rule.onNodeWithText("Every week").performClick()
    // The day is optional.
    rule.onNodeWithText("Save").performScrollTo().assertIsEnabled()
    chip(tomorrow).performScrollTo().performClick()
    rule.onNodeWithText("Save").performScrollTo().performClick()
    rule.waitUntilAtLeastOneExists(hasText("Saved. Next due", substring = true), 5_000)
    rule.onNodeWithText("Nothing due today").assertExists()
  }

  @Test
  fun goodToDo_repeats_andStaysOutOfToday() {
    rule.onNodeWithText("Good to Do").performClick()
    waitForText("No Good to Do items yet")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Stretch")
    rule.onNodeWithText("Every day").assertExists()
    rule.onNodeWithText("Save").performScrollTo().performClick()
    waitForText("Stretch")
    rule.onNodeWithText("Stretch").performTouchInput { longClick() }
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
    rule.onNodeWithText("Bins").performTouchInput { longClick() }
    rule.waitUntilAtLeastOneExists(hasText("Not due until", substring = true), 5_000)

    rule.onNodeWithText("Bins").performClick()
    // Back returns to the results.
    rule.onNodeWithContentDescription("Back").performClick()
    waitForText("Bins")
    rule.onNodeWithText("Bins").performClick()
    rule.onNodeWithText("Edit").performClick()
    rule.onNodeWithText("Delete").performScrollTo().performClick()
    waitForText("No matches for “bin”")
    rule.onNodeWithText("Undo").performClick()
    waitForText("Bins")

    // Closing search returns to the page it was opened from.
    rule.onNodeWithContentDescription("Close search").performClick()
    waitForText("No one-time tasks yet")
  }

  @Test
  fun goodToDo_canBeAddedFromToday_andTurnedIntoARoutine() {
    fun kind(label: String) =
      rule.onNode(hasText(label) and expectValue(SemanticsProperties.Role, Role.RadioButton))
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Add task").performClick()
    kind("Good to Do").performClick()
    waitForText("Repeats, but never shows on Today")
    rule.onNodeWithText("Title").performTextInput("Stretch")
    rule.onNodeWithText("Save").performScrollTo().performClick()
    waitForText("Saved in Good to Do")
    rule.onNodeWithText("Nothing due today").assertExists()

    rule.onNodeWithText("Good to Do").performClick()
    waitForText("Stretch")
    rule.onNodeWithText("Stretch").performClick()
    rule.onNodeWithText("Edit").performClick()
    kind("One-time").assertDoesNotExist()
    kind("Routine").performClick()
    rule.onNodeWithText("Save").performScrollTo().performClick()
    waitForText("Saved in Today")
    rule.onNodeWithContentDescription("Back").performClick()
    rule.onNodeWithText("Today").performClick()
    waitForText("0% done today")
    rule.onNodeWithText("Stretch").assertExists()
  }

  @Test
  fun pastDay_longPressChangesIt_andUndoRestoresIt() {
    runBlocking { repository.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily)) }
    fun waitForDay(state: String) =
      rule.waitUntilAtLeastOneExists(hasContentDescription("Yesterday: $state"), 5_000)
    fun longPress() =
      rule.onNodeWithContentDescription("Yesterday", substring = true).performTouchInput { longClick() }
    waitForDay("missed")
    // A new task has no score yet.
    rule.onNode(hasText("Run") and SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
      .assertDoesNotExist()
    longPress()
    waitForDay("done")
    rule.waitUntilAtLeastOneExists(
      hasText("Run") and expectValue(SemanticsProperties.StateDescription, "Score: 100%"),
      5_000,
    )
    rule.onNodeWithText("Undo").performClick()
    waitForDay("missed")
    rule.onNodeWithText("0% done today").assertExists()

    // A tap still opens the task.
    rule.onNodeWithContentDescription("Yesterday: missed").performClick()
    waitForText("Current streak")
  }

  @Test
  fun pastDay_ofATimesPerDayTask_opensACounter() {
    runBlocking {
      repository.create(TaskDraft(TaskKind.ROUTINE, "Water", rule = RepeatRule.TimesPerDay(3)))
    }
    rule.waitUntilAtLeastOneExists(hasContentDescription("Yesterday: missed"), 5_000)
    rule.onNodeWithContentDescription("Yesterday: missed").performTouchInput { longClick() }
    repeat(2) { rule.onNodeWithContentDescription("One more").performClick() }
    rule.onNodeWithText("Save").performClick()
    rule.waitUntilAtLeastOneExists(hasContentDescription("Yesterday: 2 of 3"), 5_000)
  }

  @Test
  fun todaysCount_canBeLowered_inTheListAndOnTheInfoScreen() {
    runBlocking {
      val id =
        repository.create(TaskDraft(TaskKind.ROUTINE, "Water", rule = RepeatRule.TimesPerDay(4)))
      repeat(3) { repository.complete(id) }
    }
    fun waitForCount(count: Int) =
      rule.waitUntilAtLeastOneExists(hasContentDescription("Today: $count of 4"), 5_000)
    waitForCount(3)
    rule.onNodeWithContentDescription("Today: 3 of 4").performTouchInput { longClick() }
    rule.onNodeWithContentDescription("One less").performClick()
    rule.onNodeWithText("Save").performClick()
    waitForCount(2)
    waitForText("50% done today")

    rule.onNodeWithText("Water").performClick()
    waitForText("2/4")
    rule.onNodeWithContentDescription("One less").performClick()
    waitForText("1/4")
    rule.onNodeWithContentDescription("One less").performClick()
    waitForText("0/4")
    rule.onNodeWithContentDescription("One less").assertIsNotEnabled()
    rule.onNodeWithContentDescription("One more").performClick()
    waitForText("1/4")
  }

  @Test
  fun everyMonth_withoutADay_isNextDueAMonthAfterItIsDone() {
    runBlocking {
      val rule = RepeatRule.AfterCompletion(RepeatRule.Period.MONTH)
      repository.create(TaskDraft(TaskKind.ROUTINE, "Descale kettle", rule = rule))
    }
    waitForText("Descale kettle")
    rule.onNodeWithText("Descale kettle").performTouchInput { longClick() }
    waitForText("Done today (1)")
    val open = runBlocking { repository.search("kettle").first().single().open!! }
    assertEquals(LocalDate.now(clock).plusMonths(1), open.dueDate)
  }

  @Test
  fun sections_collapse_andStayCollapsedAfterSearch() {
    runBlocking {
      repository.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily))
      repository.create(TaskDraft(TaskKind.ONE_TIME, "Pay rent", dueDate = LocalDate.now(clock)))
    }
    waitForText("Run")
    rule.onNodeWithText("Routines").performClick()
    waitForText("Routines (1)")
    rule.onNodeWithText("Run").assertDoesNotExist()
    rule.onNodeWithText("Pay rent").assertExists()

    rule.onNodeWithContentDescription("Search").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("run")
    waitForText("Run")
    rule.onNodeWithContentDescription("Close search").performClick()
    waitForText("Routines (1)")
    rule.onNodeWithText("Routines (1)").performClick()
    waitForText("Run")
  }

  @Test
  fun allDone_isSentOnlyWhenMarkingATaskDoneFinishesToday() = runBlocking {
    // Not the screen's own view model, because each signal goes to one collector.
    val viewModel = MainViewModel(repository, Backups(rule.activity, repository), clock)
    suspend fun signal(wait: Long) = withTimeoutOrNull(wait) { viewModel.allDone.first() }
    val rent =
      repository.create(TaskDraft(TaskKind.ONE_TIME, "Pay rent", dueDate = LocalDate.now(clock)))
    val water =
      repository.create(TaskDraft(TaskKind.ROUTINE, "Water", rule = RepeatRule.TimesPerDay(2)))
    val stretch =
      repository.create(TaskDraft(TaskKind.GOOD_TO_DO, "Stretch", rule = RepeatRule.Daily))

    viewModel.setDone(rent, true)
    viewModel.setDone(water, true)
    assertNull(signal(1_000))
    viewModel.setDone(water, true)
    assertNotNull(signal(5_000))

    // Neither a Good to Do item nor deleting the last open task counts.
    viewModel.setDone(stretch, true)
    val extra = repository.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily))
    viewModel.delete(extra)
    assertNull(signal(1_000))
  }

  @Test
  fun repeatRule_isShownOnlyWhenTheTaskIsOpened() {
    runBlocking {
      repository.create(TaskDraft(TaskKind.ROUTINE, "Read", rule = RepeatRule.Daily))
    }
    waitForText("Read")
    rule.onNodeWithText("Every day", substring = true).assertDoesNotExist()
    rule.onNodeWithText("Read").performClick()
    waitForText("Every day")
  }

  @Test
  fun taskInfo_showsStats_andChangesDays() {
    // Added 10 days ago, and never done.
    val then = Clock.offset(clock, Duration.ofDays(-10))
    runBlocking {
      TaskRepository(database, then)
        .create(TaskDraft(TaskKind.ROUTINE, "Run", notes = "In the park", rule = RepeatRule.Daily))
      repository.reconcileAll()
    }
    fun waitForStat(label: String, value: String) =
      rule.waitUntilAtLeastOneExists(hasText(label) and hasText(value), 5_000)
    waitForText("Run")
    rule.onNodeWithText("Run").performClick()
    waitForText("In the park")
    waitForStat("Times missed", "10")
    waitForStat("Current streak", "0")

    rule.onNodeWithText("Mark done").performClick()
    waitForStat("Current streak", "1")
    rule.onNodeWithText("Undo today").assertExists()

    if (LocalDate.now(clock).dayOfMonth == 1) {
      rule.onNodeWithContentDescription("Previous month").performScrollTo().performClick()
    }
    rule.onNodeWithContentDescription("Yesterday: missed").performScrollTo()
      .performTouchInput { longClick() }
    rule.waitUntilAtLeastOneExists(hasContentDescription("Yesterday: done"), 5_000)
    waitForStat("Current streak", "2")
    waitForStat("Times missed", "9")

    rule.onNodeWithText("Undo today").performScrollTo().performClick()
    waitForStat("Current streak", "1")
    rule.onNodeWithContentDescription("Back").performClick()
    waitForText("0% done today")
  }

  @Test
  fun timesPerWeek_countsTheDaysOfThisWeek() {
    // Weeks end on Saturday, and a new one can't ask for more days than are left.
    val target = minOf(2, 7 - LocalDate.now(clock).dayOfWeek.value % 7)
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Gym")
    rule.onNodeWithText("Every day").performClick()
    rule.onNodeWithText("Several times a week").performClick()
    rule.onNodeWithText("Save").performScrollTo().performClick()
    waitForText("This week: 0 of $target")
    rule.onNodeWithText("Gym").performTouchInput { longClick() }
    waitForText("100% done today")
    waitForText("Done today (1)")
    rule.onNodeWithText("Done today (1)").performClick()
    waitForText("This week: 1 of $target")
    rule.onNodeWithText("Gym").performClick()
    waitForText("2 times a week")
    rule.onNodeWithText("Undo today").performClick()
    waitForText("This week: 0 of $target")
    rule.onNodeWithText("Mark done").assertIsEnabled()
  }

  @Test
  fun timesPerMonth_countsTheDaysOfThisMonth() {
    // A month that starts late can't ask for more days than are left.
    val today = LocalDate.now(clock)
    val target = minOf(2, today.lengthOfMonth() - today.dayOfMonth + 1)
    waitForText("Nothing due today")
    rule.onNodeWithContentDescription("Add task").performClick()
    rule.onNodeWithText("Title").performTextInput("Hike")
    rule.onNodeWithText("Every day").performClick()
    rule.onNodeWithText("Several times a month").performClick()
    rule.onNodeWithText("Save").performScrollTo().performClick()
    waitForText("This month: 0 of $target")
    rule.onNodeWithText("Hike").performTouchInput { longClick() }
    waitForText("Done today (1)")
    rule.onNodeWithText("Done today (1)").performClick()
    waitForText("This month: 1 of $target")
    rule.onNodeWithText("Hike").performClick()
    waitForText("2 times a month")
    rule.onNodeWithText("Undo today").performClick()
    waitForText("This month: 0 of $target")
  }

  @Test
  fun overdueTasks_haveNoSubtitle_butSayItToAScreenReader() {
    val today = LocalDate.now(clock)
    runBlocking {
      repository.create(TaskDraft(TaskKind.ONE_TIME, "Pay rent", dueDate = today.minusDays(2)))
      TaskRepository(database, Clock.offset(clock, Duration.ofDays(-2)))
        .create(
          TaskDraft(TaskKind.ROUTINE, "Clean filter", rule = RepeatRule.EveryNDays(10)),
          today.minusDays(2),
        )
    }
    // The overdue entry already counts in the score.
    val states = mapOf("Pay rent" to "Overdue", "Clean filter" to "Overdue, Score: 0%")
    for ((title, state) in states) {
      rule.waitUntilAtLeastOneExists(
        hasText(title) and expectValue(SemanticsProperties.StateDescription, state),
        5_000,
      )
    }
    rule.onNodeWithText("Overdue", substring = true).assertDoesNotExist()
    // The date is still there when the task is opened.
    rule.onNodeWithText("Clean filter").performClick()
    rule.waitUntilAtLeastOneExists(hasText("Overdue ·", substring = true), 5_000)
  }

  @Test
  fun tappingProgress_showsItsHistory() {
    val then = Clock.offset(clock, Duration.ofDays(-1))
    runBlocking {
      val past = TaskRepository(database, then)
      val run = past.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily))
      past.create(TaskDraft(TaskKind.ROUTINE, "Read", rule = RepeatRule.Daily))
      past.complete(run)
      repository.reconcileAll()
    }
    waitForText("0% done today")
    rule.onNodeWithText("0% done today").performClick()
    waitForText("Progress history")
    rule.onNode(hasText("Last 7 days") and hasText("50%")).assertExists()
    rule.onNodeWithContentDescription("Today: 0%").assertExists()
    if (LocalDate.now(clock).dayOfMonth == 1) {
      rule.onNodeWithContentDescription("Previous month").performClick()
    }
    rule.onNodeWithContentDescription("Yesterday: 50%").assertExists()
    rule.onNodeWithContentDescription("Back").performClick()
    waitForText("0% done today")
  }

  @Test
  fun progress_staysVisibleWhileScrolling() {
    runBlocking {
      repeat(30) { i ->
        repository.create(TaskDraft(TaskKind.ROUTINE, "Task ${i + 10}", rule = RepeatRule.Daily))
      }
    }
    waitForText("Task 10")
    rule
      .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
      .performScrollToNode(hasText("Task 39"))
    rule.onNodeWithText("Task 39").assertIsDisplayed()
    rule.onNodeWithText("Task 10").assertDoesNotExist()
    rule.onNodeWithText("0% done today").assertIsDisplayed()
  }

  @Test
  fun oneTimeTasks_canBeDragged_amongThoseWithTheSameDate() {
    val today = LocalDate.now(clock)
    val ids = runBlocking {
      repository.create(TaskDraft(TaskKind.ONE_TIME, "Dated", dueDate = today))
      listOf("A", "B", "C").map { repository.create(TaskDraft(TaskKind.ONE_TIME, "Idea $it")) }
    }
    fun top(title: String) = rule.onNodeWithText(title).fetchSemanticsNode().positionInRoot.y
    fun waitForOrder(vararg titles: String) =
      rule.waitUntil(5_000) { titles.map(::top).zipWithNext().all { (a, b) -> a < b } }
    fun drag(title: String, rows: Float) {
      val row = top("Idea B") - top("Idea A")
      rule.onNodeWithContentDescription("Move $title").performTouchInput {
        down(center)
        repeat(20) { moveBy(Offset(0f, kotlin.math.abs(row) * rows / 20)) }
        up()
      }
    }
    fun positions() = runBlocking { ids.map { repository.getTask(it)!!.task.position } }
    rule.onNodeWithText("One-time").performClick()
    waitForText("Idea C")
    waitForOrder("Dated", "Idea A", "Idea B", "Idea C")
    // It has its date to itself, so there is nowhere to move it.
    rule.onNodeWithContentDescription("Move Dated").assertDoesNotExist()

    drag("Idea A", 3f)
    waitForOrder("Dated", "Idea B", "Idea C", "Idea A")
    rule.waitUntil(5_000) { positions() == listOf(2, 0, 1) }

    // It can't leave the tasks without a date.
    drag("Idea A", -6f)
    waitForOrder("Dated", "Idea A", "Idea B", "Idea C")
    rule.waitUntil(5_000) { positions() == listOf(0, 1, 2) }

    // What a screen reader uses.
    val actions =
      rule.onNodeWithContentDescription("Move Idea A").fetchSemanticsNode()
        .config[SemanticsActions.CustomActions]
    assertEquals(listOf("Move down"), actions.map { it.label })
    rule.runOnUiThread { actions.single().action() }
    waitForOrder("Dated", "Idea B", "Idea A", "Idea C")
  }

  @Test
  fun oneTimeTask_longPressedAnywhere_canBeDragged_andATouchAloneChangesNothing() {
    val ids = runBlocking {
      listOf("A", "B", "C").map { repository.create(TaskDraft(TaskKind.ONE_TIME, "Idea $it")) }
    }
    fun top(title: String) = rule.onNodeWithText(title).fetchSemanticsNode().positionInRoot.y
    fun positions() = runBlocking { ids.map { repository.getTask(it)!!.task.position } }
    rule.onNodeWithText("One-time").performClick()
    waitForText("Idea C")
    val row = top("Idea B") - top("Idea A")

    rule.onNodeWithContentDescription("Move Idea A").performTouchInput { click() }
    rule.onNodeWithText("Idea A").performTouchInput { longClick() }
    // The checkbox isn't ticked by a long press either.
    rule.onNodeWithContentDescription("Idea A").performTouchInput { longClick() }
    rule.waitForIdle()
    rule.onNodeWithText("Edit task").assertDoesNotExist()
    rule.onNodeWithText("Completed (1)").assertDoesNotExist()
    assertEquals(listOf(null, null, null), positions())

    rule.onNodeWithText("Idea A").performTouchInput {
      down(center)
      advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
      repeat(20) { moveBy(Offset(0f, row * 3 / 20)) }
      up()
    }
    rule.waitUntil(5_000) { positions() == listOf(2, 0, 1) }
    rule.waitUntil(5_000) { top("Idea B") < top("Idea C") && top("Idea C") < top("Idea A") }
    rule.onNodeWithText("Edit task").assertDoesNotExist()

    // A tap still opens it.
    rule.onNodeWithText("Idea A").performClick()
    waitForText("Edit task")
  }

  @Test
  fun oneTimeTask_heldAtTheEdge_scrollsTheList() {
    val ids = runBlocking {
      (10..39).map { repository.create(TaskDraft(TaskKind.ONE_TIME, "Idea $it")) }
    }
    rule.onNodeWithText("One-time").performClick()
    waitForText("Idea 10")
    val handle = rule.onNodeWithContentDescription("Move Idea 10")
    val height = rule.onRoot().fetchSemanticsNode().size.height
    handle.performTouchInput {
      down(center)
      repeat(20) { moveBy(Offset(0f, height / 20f)) }
    }
    rule.waitUntil(10_000) { rule.onAllNodesWithText("Idea 39").fetchSemanticsNodes().isNotEmpty() }
    rule.waitForIdle()
    rule.onNodeWithContentDescription("Move Idea 10").performTouchInput { up() }
    // Waits for the reload too, which would fail if the test closed the database during it.
    rule.waitUntil(5_000) {
      viewModel.uiState.value?.openOneTime?.last()?.let { it.id to it.position } ==
        ids.first() to ids.lastIndex
    }
  }

  @Test
  fun completedOneTimeTasks_startCollapsed() {
    runBlocking { repository.complete(repository.create(TaskDraft(TaskKind.ONE_TIME, "Post letter"))) }
    rule.onNodeWithText("One-time").performClick()
    waitForText("Completed (1)")
    rule.onNodeWithText("Post letter").assertDoesNotExist()
    rule.onNodeWithText("Completed (1)").performClick()
    waitForText("Post letter")
  }
}
