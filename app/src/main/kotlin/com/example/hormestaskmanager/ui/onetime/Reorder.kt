package com.example.hormestaskmanager.ui.onetime

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Task
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * These tasks with the ones in [ids] in that order, within the places they already have. Unchanged
 * if one of them is gone or they no longer share a due date.
 */
internal fun List<Task>.withOrder(ids: List<Long>): List<Task> {
  val places = indices.filter { this[it].id in ids }
  val byId = places.associate { this[it].id to this[it] }
  if (byId.size != ids.size || byId.values.distinctBy { it.dueDate }.size != 1) return this
  val result = toMutableList()
  places.zip(ids) { place, id -> result[place] = byId.getValue(id) }
  return result
}

/** Dragging tasks into another order, among those with the same due date or without one. */
@Stable
internal class ReorderState(private val listState: LazyListState) {

  /** The open tasks in their stored order. */
  var stored: List<Task> = emptyList()
  var onReorder: (List<Long>) -> Unit = {}

  /** The new order of the group that was changed last. Also shown until it has been stored. */
  private var moved by mutableStateOf(emptyList<Long>())

  var draggedId by mutableStateOf<Long?>(null)
    private set

  /** Where the finger has taken the top of the dragged row, in the list's coordinates. */
  private var top by mutableFloatStateOf(0f)

  fun shown(tasks: List<Task>): List<Task> = tasks.withOrder(moved)

  private fun groupOf(id: Long): List<Long> {
    val tasks = shown(stored)
    val dueDate = tasks.firstOrNull { it.id == id }?.dueDate
    return tasks.filter { it.dueDate == dueDate }.map { it.id }
  }

  private fun visible(id: Long): LazyListItemInfo? =
    listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }

  fun start(id: Long) {
    val row = visible(id) ?: return
    moved = groupOf(id)
    top = row.offset.toFloat()
    draggedId = id
  }

  fun dragBy(distance: Float) {
    if (draggedId == null) return
    top += distance
    swap()
  }

  fun drop() {
    if (draggedId == null) return
    draggedId = null
    save()
  }

  /** Puts everything back if [id] is being dragged. */
  fun cancel(id: Long) {
    if (draggedId != id) return
    draggedId = null
    moved = emptyList()
  }

  /** Whether [id] could move [by] places, for a screen reader. */
  fun canMove(id: Long, by: Int): Boolean {
    val group = groupOf(id)
    return group.indexOf(id) + by in group.indices
  }

  fun move(id: Long, by: Int): Boolean {
    if (draggedId != null || !canMove(id, by)) return false
    val group = groupOf(id)
    moved = group.moved(id, group.indexOf(id) + by)
    save()
    return true
  }

  private fun save() {
    if (moved != stored.filter { it.id in moved }.map { it.id }) onReorder(moved)
  }

  /** Moves the dragged row past every row whose middle its leading edge has passed. */
  private fun swap() {
    val id = draggedId ?: return
    val row = visible(id) ?: return
    val others = listState.layoutInfo.visibleItemsInfo.filter { it.key in moved && it.key != id }
    fun LazyListItemInfo.middle() = offset + size / 2f
    val target =
      others.lastOrNull { it.index > row.index && top + row.size > it.middle() }
        ?: others.firstOrNull { it.index < row.index && top < it.middle() }
        ?: return
    val from = moved.indexOf(id)
    val to = moved.indexOf(target.key)
    // The last move has not been laid out yet.
    if ((to > from) != (target.index > row.index)) return
    // Otherwise the list would scroll along with its first row.
    if (minOf(row.index, target.index) <= listState.firstVisibleItemIndex) {
      listState.requestScrollToItem(
        listState.firstVisibleItemIndex,
        listState.firstVisibleItemScrollOffset,
      )
    }
    moved = moved.moved(id, to)
  }

  /** How far to draw the dragged row from its place. It stays within its group. */
  fun translation(): Float {
    val row = draggedId?.let(::visible) ?: return 0f
    val group = listState.layoutInfo.visibleItemsInfo.filter { it.key in moved }
    val lowest = group.last().let { it.offset + it.size - row.size }
    return top.coerceIn(group.first().offset.toFloat(), lowest.toFloat()) - row.offset
  }

  /** -1 or 1 if the dragged row is held at an edge with more of its group beyond it, or else 0. */
  private fun scrollDirection(): Int {
    val id = draggedId ?: return 0
    val row = visible(id) ?: return 0
    val end = listState.layoutInfo.run { viewportEndOffset - afterContentPadding }
    return when {
      top < 0 && (moved.first() != id || row.offset < 0) -> -1
      top + row.size > end && (moved.last() != id || row.offset + row.size > end) -> 1
      else -> 0
    }
  }

  suspend fun scrollAtEdges(step: Float) {
    snapshotFlow { scrollDirection() }
      .distinctUntilChanged()
      .collectLatest { direction ->
        while (direction != 0) {
          withFrameNanos {}
          if (listState.scrollBy(direction * step) == 0f) break
          swap()
        }
      }
  }

  private fun List<Long>.moved(id: Long, to: Int): List<Long> =
    (this - id).toMutableList().apply { add(to, id) }
}

@Composable
internal fun rememberReorderState(
  listState: LazyListState,
  tasks: List<Task>,
  onReorder: (List<Long>) -> Unit,
): ReorderState {
  val state = remember(listState) { ReorderState(listState) }
  SideEffect {
    state.stored = tasks
    state.onReorder = onReorder
  }
  val step = with(LocalDensity.current) { 8.dp.toPx() }
  LaunchedEffect(state, step) { state.scrollAtEdges(step) }
  return state
}

/** Drags [task] up or down. A screen reader gets actions for it instead. */
@Composable
internal fun DragHandle(task: Task, state: ReorderState, modifier: Modifier = Modifier) {
  val haptics = LocalHapticFeedback.current
  val description = stringResource(R.string.move_task, task.title)
  val up = stringResource(R.string.move_up)
  val down = stringResource(R.string.move_down)
  DisposableEffect(state, task.id) { onDispose { state.cancel(task.id) } }
  Box(
    modifier =
      modifier
        .size(48.dp)
        .semantics(mergeDescendants = true) {
          contentDescription = description
          customActions = buildList {
            if (state.canMove(task.id, -1)) {
              add(CustomAccessibilityAction(up) { state.move(task.id, -1) })
            }
            if (state.canMove(task.id, 1)) {
              add(CustomAccessibilityAction(down) { state.move(task.id, 1) })
            }
          }
        }
        .pointerInput(state, task.id) {
          detectVerticalDragGestures(
            onDragStart = {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              state.start(task.id)
            },
            onDragEnd = state::drop,
            onDragCancel = { state.cancel(task.id) },
            onVerticalDrag = { change, distance ->
              change.consume()
              state.dragBy(distance)
            },
          )
        },
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_drag_handle),
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
