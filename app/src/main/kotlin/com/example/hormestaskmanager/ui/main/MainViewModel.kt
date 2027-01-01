package com.example.hormestaskmanager.ui.main

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hormestaskmanager.HormesApp
import com.example.hormestaskmanager.data.Backup
import com.example.hormestaskmanager.data.Backups
import com.example.hormestaskmanager.data.DeletedTask
import com.example.hormestaskmanager.data.EditedDay
import com.example.hormestaskmanager.data.SkippedTask
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.domain.isInToday
import com.example.hormestaskmanager.ui.search.SearchResults
import com.example.hormestaskmanager.ui.search.searchResults
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Something to tell the user once. */
sealed interface MainMessage {
  /** Can be undone with [MainViewModel.restore]. */
  data class Deleted(val task: DeletedTask) : MainMessage

  /** A repeating task was marked done, or its count went up. Undo with [MainViewModel.setDone]. */
  data class Completed(
    val id: Long,
    val title: String,
    val done: Int,
    val required: Int,
    /** The last step, if ticking that did it. Then undo with [MainViewModel.undoLastStep]. */
    val stepId: Long? = null,
  ) : MainMessage

  /** A past day was changed. Can be undone with [MainViewModel.restore]. */
  data class DayChanged(
    val edited: EditedDay,
    val title: String,
    val date: LocalDate,
    val done: Int,
    val required: Int,
  ) : MainMessage

  /** "Won't do" until [backOn]. Can be undone with [MainViewModel.restore]. */
  data class Skipped(val skipped: SkippedTask, val title: String, val backOn: LocalDate) :
    MainMessage

  /** A repeating task can't be marked done before [date]. */
  data class NotDueYet(val date: LocalDate) : MainMessage

  /** A saved routine that isn't in Today yet, so the user knows where it went. */
  data class NextDue(val date: LocalDate) : MainMessage

  /** A saved task that is on another page than the one the user is on. */
  data class SavedIn(val page: MainPage) : MainMessage

  data class BackedUp(val tasks: Int) : MainMessage

  data object BackupFailed : MainMessage

  data class Restored(val tasks: Int) : MainMessage

  /** The file isn't a backup that this version can read. The tasks are unchanged. */
  data object RestoreFailed : MainMessage
}

/** What to say after saving [saved] on [page], or null if the user can see it there. */
fun savedMessage(saved: TaskWithHistory, page: MainPage, today: LocalDate): MainMessage? {
  val task = saved.task
  val home =
    when (task.kind) {
      TaskKind.ROUTINE -> {
        val nextDue = saved.nextDue(today)
        if (nextDue != null && saved.occurrences.none { it.isInToday(today) }) {
          return MainMessage.NextDue(nextDue)
        }
        MainPage.TODAY
      }
      TaskKind.ONE_TIME -> {
        val alsoInToday = task.dueDate != null && task.dueDate <= today
        if (page == MainPage.TODAY && alsoInToday) MainPage.TODAY else MainPage.ONE_TIME
      }
      TaskKind.GOOD_TO_DO -> MainPage.GOOD_TO_DO
    }
  return if (home == page) null else MainMessage.SavedIn(home)
}

class MainViewModel(
  private val repository: TaskRepository,
  private val backups: Backups,
  private val clock: Clock,
) : ViewModel() {

  private val today = MutableStateFlow(LocalDate.now(clock))

  /** Null until the first load, so the empty state doesn't flash. */
  val uiState: StateFlow<MainUiState?> =
    combine(repository.observeTasks(), today, ::mainUiState)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  private val _query = MutableStateFlow("")
  val query: StateFlow<String> = _query.asStateFlow()

  /** Null while the query is blank or the first results are loading. */
  @OptIn(ExperimentalCoroutinesApi::class)
  val searchResults: StateFlow<SearchResults?> =
    _query
      .map { it.trim() }
      .distinctUntilChanged()
      .flatMapLatest { text ->
        if (text.isEmpty()) flowOf(null)
        else combine(repository.search(text), today) { matches, date ->
          searchResults(text, matches, date)
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  private val messageChannel = Channel<MainMessage>(Channel.BUFFERED)

  val messages: Flow<MainMessage> = messageChannel.receiveAsFlow()

  private val allDoneChannel = Channel<Unit>(Channel.CONFLATED)

  /** Emits when marking a task done finishes everything in Today. */
  val allDone: Flow<Unit> = allDoneChannel.receiveAsFlow()

  fun search(text: String) {
    _query.value = text
  }

  /** Catches up on routines now and whenever a new day starts. Run it while the app is visible. */
  suspend fun followDate() =
    eachDay(clock) { date ->
      today.value = date
      viewModelScope.launch { repository.reconcileAll() }
    }

  private fun refreshToday() {
    today.value = LocalDate.now(clock)
  }

  /** Read from the database, because [uiState] may not have caught up with a change yet. */
  private suspend fun progress(): Double? =
    mainUiState(repository.observeTasks().first(), today.value).progress

  /** Signals [allDone] if a completion of a [kind] task took Today from [before] to 100%. */
  private suspend fun celebrate(kind: TaskKind, before: Double?) {
    // Good to Do items are never part of Today, whatever else changes at the same time.
    if (kind == TaskKind.GOOD_TO_DO) return
    if (before != null && before < 1.0 && progress() == 1.0) allDoneChannel.send(Unit)
  }

  /** For an X-times-a-day routine, this adds one to today's count or takes one off. */
  fun setDone(id: Long, done: Boolean) {
    refreshToday()
    viewModelScope.launch {
      if (!done) {
        repository.undoComplete(id)
        return@launch
      }
      val before = progress()
      val completed = repository.complete(id)
      val saved = repository.getTask(id) ?: return@launch
      if (completed) celebrate(saved.task.kind, before)
      if (saved.task.schedule == null) return@launch
      if (completed) {
        announceCompleted(saved)
      } else {
        saved.nextDue(today.value)?.let { messageChannel.send(MainMessage.NotDueYet(it)) }
      }
    }
  }

  private suspend fun announceCompleted(saved: TaskWithHistory, stepId: Long? = null) {
    val entry = saved.occurrences.last { it.isInToday(today.value) }
    messageChannel.send(
      MainMessage.Completed(
        saved.task.id,
        saved.task.title,
        entry.doneCount,
        entry.requiredCount,
        stepId,
      )
    )
  }

  /** Ticks or unticks a step. Ticking the last one also marks the task done. */
  fun setStepDone(id: Long, stepId: Long, done: Boolean) {
    refreshToday()
    viewModelScope.launch {
      val before = progress()
      if (!repository.setStepDone(id, stepId, done)) return@launch
      val saved = repository.getTask(id) ?: return@launch
      celebrate(saved.task.kind, before)
      if (saved.task.schedule != null) announceCompleted(saved, stepId)
    }
  }

  fun undoLastStep(id: Long, stepId: Long) {
    refreshToday()
    viewModelScope.launch { repository.undoLastStep(id, stepId) }
  }

  /**
   * Adds a task, or updates it if [id] is given. [startDate] is only for a new repeating task.
   * [page] is where the user is, or null in search, where every task can be found.
   */
  fun save(id: Long?, draft: TaskDraft, startDate: LocalDate, page: MainPage?) {
    refreshToday()
    viewModelScope.launch {
      val savedId =
        if (id == null) repository.create(draft, startDate)
        else {
          repository.update(id, draft)
          id
        }
      if (page == null) return@launch
      val saved = repository.getTask(savedId) ?: return@launch
      savedMessage(saved, page, today.value)?.let { messageChannel.send(it) }
    }
  }

  /** Stores the user's order of one-time tasks that share a due date, or have none. */
  fun reorder(ids: List<Long>) {
    viewModelScope.launch { repository.reorder(ids) }
  }

  fun delete(id: Long) {
    viewModelScope.launch { repository.delete(id)?.let { messageChannel.send(MainMessage.Deleted(it)) } }
  }

  /** Records whether [item] was done on a past day. */
  fun setDayDone(item: RoutineItem, date: LocalDate, done: Boolean) {
    refreshToday()
    viewModelScope.launch {
      repository.setDayDone(item.task.id, date, done)?.let {
        val count = if (done) 1 else 0
        messageChannel.send(MainMessage.DayChanged(it, item.task.title, date, count, required = 1))
      }
    }
  }

  /** Sets how often [item] was done today or on a past day. */
  fun setDayCount(item: RoutineItem, date: LocalDate, count: Int, required: Int) {
    refreshToday()
    viewModelScope.launch {
      val before = progress()
      repository.setDayCount(item.task.id, date, count)?.let {
        if (date == today.value) celebrate(item.task.kind, before)
        messageChannel.send(MainMessage.DayChanged(it, item.task.title, date, count, required))
      }
    }
  }

  /** "Won't do": takes a task out of Today for [days] days, of which today is the first. */
  fun skip(id: Long, days: Int) {
    refreshToday()
    viewModelScope.launch {
      val skipped = repository.skip(id, days) ?: return@launch
      val saved = repository.getTask(id) ?: return@launch
      val backOn = saved.nextDue(today.value) ?: saved.task.dueDate ?: return@launch
      messageChannel.send(MainMessage.Skipped(skipped, saved.task.title, backOn))
    }
  }

  fun bringBack(id: Long) {
    refreshToday()
    viewModelScope.launch { repository.bringBack(id) }
  }

  fun restore(task: SkippedTask) {
    viewModelScope.launch { repository.restore(task) }
  }

  fun restore(day: EditedDay) {
    viewModelScope.launch { repository.restore(day) }
  }

  fun restore(task: DeletedTask) {
    viewModelScope.launch { repository.restore(task) }
  }

  private val _pendingRestore = MutableStateFlow<Backup?>(null)

  /** A backup that was read and waits for the user to confirm it. */
  val pendingRestore: StateFlow<Backup?> = _pendingRestore.asStateFlow()

  fun backUp(uri: Uri) =
    launchOrReport(MainMessage.BackupFailed) {
      messageChannel.send(MainMessage.BackedUp(backups.save(uri)))
    }

  /** Reads a backup into [pendingRestore]. Changes nothing yet. */
  fun openBackup(uri: Uri) =
    launchOrReport(MainMessage.RestoreFailed) { _pendingRestore.value = backups.read(uri) }

  fun cancelRestore() {
    _pendingRestore.value = null
  }

  /** Replaces all tasks with those in [pendingRestore]. */
  fun confirmRestore() {
    val backup = _pendingRestore.value ?: return
    _pendingRestore.value = null
    refreshToday()
    launchOrReport(MainMessage.RestoreFailed) {
      repository.restore(backup)
      messageChannel.send(MainMessage.Restored(backup.taskCount))
    }
  }

  /** The file can be anything and can be anywhere, so any error is possible. */
  private fun launchOrReport(failure: MainMessage, block: suspend () -> Unit) {
    viewModelScope.launch {
      try {
        block()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w("Backup", failure.toString(), e)
        messageChannel.send(failure)
      }
    }
  }

  companion object {
    val Factory = viewModelFactory {
      initializer {
        val container = (this[APPLICATION_KEY] as HormesApp).container
        MainViewModel(container.taskRepository, container.backups, container.clock)
      }
    }
  }
}
