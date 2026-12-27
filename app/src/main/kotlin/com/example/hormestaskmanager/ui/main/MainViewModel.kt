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
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val repository: TaskRepository, private val clock: Clock) :
  ViewModel() {

  private val today = MutableStateFlow(LocalDate.now(clock))

  /** Null until the first load, so the empty state doesn't flash. */
  val uiState: StateFlow<MainUiState?> =
    combine(repository.observeTasks(), today, ::mainUiState)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  private val deletedTasks = Channel<DeletedTask>(Channel.BUFFERED)

  /** Each deleted task once, so the screen can offer to undo it. */
  val deleted: Flow<DeletedTask> = deletedTasks.receiveAsFlow()

  /** The date may have changed while the app was in the background. */
  fun refreshToday() {
    today.value = LocalDate.now(clock)
  }

  fun setDone(id: Long, done: Boolean) {
    viewModelScope.launch {
      if (done) repository.complete(id) else repository.undoComplete(id)
    }
  }

  /** Adds a task, or updates it if [id] is given. */
  fun save(id: Long?, draft: TaskDraft) {
    viewModelScope.launch {
      if (id == null) repository.create(draft) else repository.update(id, draft)
    }
  }

  fun delete(id: Long) {
    viewModelScope.launch { repository.delete(id)?.let { deletedTasks.send(it) } }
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
