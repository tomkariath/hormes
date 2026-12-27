package com.example.hormestaskmanager.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hormestaskmanager.HormesApp
import com.example.hormestaskmanager.data.DeletedTask
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.isInToday
import com.example.hormestaskmanager.ui.search.SearchResults
import com.example.hormestaskmanager.ui.search.searchResults
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
  data class Completed(val id: Long, val title: String, val done: Int, val required: Int) :
    MainMessage

  /** A repeating task can't be marked done before [date]. */
  data class NotDueYet(val date: LocalDate) : MainMessage

  /** A saved routine that isn't in Today yet, so the user knows where it went. */
  data class NextDue(val date: LocalDate) : MainMessage
}

class MainViewModel(private val repository: TaskRepository, private val clock: Clock) :
  ViewModel() {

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

  fun search(text: String) {
    _query.value = text
  }

  /** The date may have changed while the app was in the background, so catch up on routines. */
  fun onStart() {
    refreshToday()
    viewModelScope.launch { repository.reconcileAll() }
  }

  private fun refreshToday() {
    today.value = LocalDate.now(clock)
  }

  /** For an X-times-a-day routine, this adds one to today's count or takes one off. */
  fun setDone(id: Long, done: Boolean) {
    refreshToday()
    viewModelScope.launch {
      if (!done) {
        repository.undoComplete(id)
        return@launch
      }
      val completed = repository.complete(id)
      val saved = repository.getTask(id)?.takeIf { it.task.schedule != null } ?: return@launch
      if (completed) {
        val entry = saved.occurrences.last { it.isInToday(today.value) }
        messageChannel.send(
          MainMessage.Completed(id, saved.task.title, entry.doneCount, entry.requiredCount)
        )
      } else {
        saved.open?.let { messageChannel.send(MainMessage.NotDueYet(it.dueDate)) }
      }
    }
  }

  /** Adds a task, or updates it if [id] is given. [startDate] is only for a new routine. */
  fun save(id: Long?, draft: TaskDraft, startDate: LocalDate) {
    refreshToday()
    viewModelScope.launch {
      val savedId =
        if (id == null) repository.create(draft, startDate)
        else {
          repository.update(id, draft)
          id
        }
      if (draft.kind != TaskKind.ROUTINE) return@launch
      val routine = repository.getTask(savedId) ?: return@launch
      val nextDue = routine.open?.dueDate ?: return@launch
      if (routine.occurrences.none { it.isInToday(today.value) }) {
        messageChannel.send(MainMessage.NextDue(nextDue))
      }
    }
  }

  fun delete(id: Long) {
    viewModelScope.launch { repository.delete(id)?.let { messageChannel.send(MainMessage.Deleted(it)) } }
  }

  fun restore(task: DeletedTask) {
    viewModelScope.launch { repository.restore(task) }
  }

  companion object {
    val Factory = viewModelFactory {
      initializer {
        val container = (this[APPLICATION_KEY] as HormesApp).container
        MainViewModel(container.taskRepository, container.clock)
      }
    }
  }
}
