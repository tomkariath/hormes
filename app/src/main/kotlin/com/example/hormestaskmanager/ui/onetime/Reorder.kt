package com.example.hormestaskmanager.ui.onetime

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Task
import kotlin.math.abs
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
internal class ReorderState(private val listState: LazyListState, private val slop: Float) {

  /** The open tasks in their stored order. */
  var stored: List<Task> = emptyList()
  var onReorder: (List<Long>) -> Unit = {}

  /** The new order of the group that was changed last. Also shown until it has been stored. */
  private var moved by mutableStateOf(emptyList<Long>())

  /** The row that is picked up, from the first touch on. */
  var draggedId by mutableStateOf<Long?>(null)
    private set

  /** The row that was let go and glides into its place. */
  private var settlingId by mutableStateOf<Long?>(null)

  /** How much of the way to its place the settling row still has to go, from 1 to 0. */
  private var settling by mutableFloatStateOf(0f)

  /** Goes up each time a row is let go. */
  var drops by mutableIntStateOf(0)
    private set

  private var startTop = 0f

  /** Whether the finger went anywhere. A touch alone must not scroll the list. */
  private var hasMoved by mutableStateOf(false)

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

  /** Whether the row is away from its place in the list, or can be. */
  fun isLoose(id: Long): Boolean = id == draggedId || id == settlingId

  /** False for a row that the one picked up can't trade places with. */
  fun isInReach(id: Long): Boolean = draggedId == null || id in moved

  /** Picks up a row. False if that isn't possible, for example because another one is held. */
  fun lift(id: Long): Boolean {
    if (draggedId != null) return false
    val row = visible(id) ?: return false
    // It can be caught while it glides.
    top = row.offset + translation(id)
    startTop = top
    hasMoved = false
    settlingId = null
    moved = groupOf(id)
    draggedId = id
    return true
  }

  fun dragBy(distance: Float) {
    if (draggedId == null) return
    top += distance
    if (abs(top - startTop) > slop) hasMoved = true
    swap()
  }

  fun drop() {
    if (draggedId == null) return
    letGo()
    save()
  }

  /** Puts everything back if [id] is being dragged. */
  fun cancel(id: Long) {
    if (draggedId != id) return
    letGo()
    moved = emptyList()
  }

  private fun letGo() {
    settlingId = draggedId
    settling = 1f
    draggedId = null
    drops++
  }

  /** Lets the row that was let go glide into its place. */
  suspend fun settle() {
    if (settlingId == null) return
    animate(1f, 0f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { value, _ ->
      settling = value
    }
    settlingId = null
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

  /** How far to draw a loose row from its place. It stays within its group. */
  fun translation(id: Long): Float {
    if (!isLoose(id)) return 0f
    val row = visible(id) ?: return 0f
    val group = listState.layoutInfo.visibleItemsInfo.filter { it.key in moved }
    val held =
      if (group.isEmpty()) top
      else {
        val lowest = group.last().let { it.offset + it.size - row.size }
        top.coerceIn(group.first().offset.toFloat(), lowest.toFloat())
      }
    return (held - row.offset) * (if (id == draggedId) 1f else settling)
  }

  /** -1 or 1 if the dragged row is held at an edge with more of its group beyond it, or else 0. */
  private fun scrollDirection(): Int {
    val id = draggedId?.takeIf { hasMoved } ?: return 0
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
  val slop = LocalViewConfiguration.current.touchSlop
  val state = remember(listState, slop) { ReorderState(listState, slop) }
  SideEffect {
    state.stored = tasks
    state.onReorder = onReorder
  }
  val step = with(LocalDensity.current) { 8.dp.toPx() }
  LaunchedEffect(state, step) { state.scrollAtEdges(step) }
  LaunchedEffect(state, state.drops) { state.settle() }
  return state
}

private const val TILT_DEGREES = 2f
private const val LIFTED_SCALE = 0.96f

/** From the end of a row to the middle of its drag handle. */
private val HANDLE_INSET = 40.dp

/**
 * Draws the row of [id] like a card in the hand while it is picked up: a little smaller, so that its
 * corners show, and tilted around the handle. Rows that it can't trade places with fade.
 */
@Composable
internal fun Modifier.liftLook(id: Long, state: ReorderState): Modifier {
  val lift by
    animateFloatAsState(
      targetValue = if (state.draggedId == id) 1f else 0f,
      animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
      label = "lift",
    )
  val fade by animateFloatAsState(if (state.isInReach(id)) 1f else 0.4f, label = "fade")
  val color = MaterialTheme.colorScheme.surfaceContainerHighest
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  return zIndex(if (state.isLoose(id)) 1f else 0f)
    .graphicsLayer {
      // The spring swings past its ends, which only suits the tilt.
      val amount = lift.coerceIn(0f, 1f)
      val inset = HANDLE_INSET.toPx()
      val side = if (rtl) -1f else 1f
      val shrink = (1f - LIFTED_SCALE) * amount
      alpha = fade
      translationY = state.translation(id)
      // Shrinking towards the handle would leave all of the gap on the other side.
      translationX = side * shrink * (inset - size.width / 2)
      scaleX = 1f - shrink
      scaleY = 1f - shrink
      rotationZ = side * TILT_DEGREES * lift
      if (size.width > 0f) {
        transformOrigin =
          TransformOrigin((if (rtl) inset else size.width - inset) / size.width, 0.5f)
      }
      shadowElevation = 8.dp.toPx() * amount
      shape = RoundedCornerShape(12.dp * amount)
      clip = amount > 0f
    }
    .drawBehind { drawRect(color, alpha = lift.coerceIn(0f, 1f)) }
}

/** Picks up the row of [id] with a long press anywhere on it, and drags it. */
@Composable
internal fun Modifier.liftOnLongPress(id: Long, state: ReorderState): Modifier {
  val haptics = LocalHapticFeedback.current
  return pointerInput(state, id) {
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
      // The handle may already hold it.
      if (!state.lift(id)) return@awaitEachGesture
      haptics.performHapticFeedback(HapticFeedbackType.LongPress)
      var released = false
      try {
        while (!released) {
          // Before the row and its checkbox get it, so that letting go is not a tap.
          val event = awaitPointerEvent(PointerEventPass.Initial)
          val change = event.changes.firstOrNull { it.id == press.id } ?: break
          state.dragBy(change.positionChange().y)
          released = change.changedToUp()
          event.changes.forEach { it.consume() }
        }
      } finally {
        if (released) state.drop() else state.cancel(id)
      }
    }
  }
}

/** Picks up [task] on touch and drags it. A screen reader gets actions for it instead. */
@Composable
internal fun DragHandle(task: Task, state: ReorderState, modifier: Modifier = Modifier) {
  val haptics = LocalHapticFeedback.current
  val description = stringResource(R.string.move_task, task.title)
  val up = stringResource(R.string.move_up)
  val down = stringResource(R.string.move_down)
  var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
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
        .onPlaced { coordinates = it }
        .pointerInput(state, task.id) {
          awaitEachGesture {
            val down = awaitFirstDown()
            // A touch on the handle doesn't open the task.
            down.consume()
            if (!state.lift(task.id)) return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            var released = false
            try {
              released =
                drag(down.id) { change ->
                  // The handle is tilted and smaller, so its own distances are slightly off.
                  coordinates?.takeIf { it.isAttached }?.let {
                    val from = it.localToRoot(change.previousPosition)
                    state.dragBy(it.localToRoot(change.position).y - from.y)
                  }
                  change.consume()
                }
            } finally {
              if (released) state.drop() else state.cancel(task.id)
            }
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_drag_handle),
      contentDescription = null,
      tint =
        if (state.draggedId == task.id) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
