package com.example.hormestaskmanager.ui.search

import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.ui.main.RoutineItem
import com.example.hormestaskmanager.ui.main.toRoutineItem
import java.time.LocalDate

data class SearchItem(
  val task: Task,
  /** Null if the task has no schedule. */
  val scheduled: RoutineItem?,
)

data class SearchResults(
  val query: String,
  val today: LocalDate,
  /** The lists that have a match, in the order of [TaskKind]. */
  val groups: List<Pair<TaskKind, List<SearchItem>>>,
)

/** Groups [matches] by list and keeps their order. */
fun searchResults(query: String, matches: List<TaskWithHistory>, today: LocalDate): SearchResults {
  val byKind = matches.groupBy({ it.task.kind }) { SearchItem(it.task, it.toRoutineItem(today)) }
  return SearchResults(
    query = query,
    today = today,
    groups = TaskKind.entries.mapNotNull { kind -> byKind[kind]?.let { kind to it } },
  )
}
