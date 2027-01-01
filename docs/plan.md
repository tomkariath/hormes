# Hormes v1: data model and milestones

## Context
Hormes is an offline Android app for daily routines and tasks. It runs in portrait only. Today the repo is a template: Compose, Navigation3 and a sample `DataRepository` / `MainScreen`, with `minSdk = 24`. There is no Room yet. This plan sets the v1 data model, including how repeat rules and completion history are stored. It then splits the work into small milestones that each build and run. The repeat logic and score logic are pure Kotlin with unit tests.

## Decisions from Q&A
- **Good to Do** items always repeat and get full score tracking, like routines. They never appear in Today. An idea without a schedule is a one-time task without a due date.
- **Day columns** (replaced the 7-day strip and the score on each row): name on the left, then a mark for today and each of the last 3 days, today first. ✓ done, ✗ missed, ○ due, · not due, or a count for X times a day. Days before a task was added show ✗. A completion counts on the day it was made. Tasks are still sorted by score.
- **Choosing the kind**: the editor offers Routine, One-time and Good to Do for a new task on every tab, starting with the tab's own kind (Routine on Today). A routine and a Good to Do item can turn into each other later and keep their history.
- **Correcting past days**: long-press a past day's mark to switch it between done and not done, or to set the count for X times a day (`DayEditor`). A completion on a day when nothing was due completes the previous missed or overdue entry late, or else is stored as an extra completion due that day. "Every X days" then counts from the corrected date.
- **Days and dates are optional** for every week, month, few months and year. With one, the task stays on the calendar. Without one (`AfterCompletion`), it is next due a week, month, X months or year after it was last done, like every X days. Stored with the same rule types and an empty day, so there is no schema change.
- **Theme**: light or dark, following the phone. The title bar is black in both.
- **Score fill**: the background of each repeating task is filled from the left as far as its score (last 7 entries). A new task has none.
- **Under a repeating task's name** there is only this week's count (X times a week), how many steps are done, or the next due date where that is shown. How often it repeats and its reminder time are visible when the task is opened.
- **Overdue tasks** have a red name in the lists, without a label. One-time tasks also show their due date in red. A screen reader still says "Overdue", and the info screen shows since when.
- **Task info screen**: a tap on a repeating task shows its details, a button to mark it done today, its stats and a month calendar. An Edit button opens the editor, which is also where Delete is. One-time tasks have no history, so a tap opens the editor, unless they have a checklist.
- **Stats** (`TaskStats`): score, current and best streak, times done and times missed. A streak counts due dates in a row. A late completion keeps it, and X times a day needs the full count. An entry that is overdue but still open doesn't end it yet. Times done counts every completion.
- **History calendar**: one month at a time, back to when the task was added. Days before that are blank unless they were filled in from the list, and can't be changed there. A long press on any later past day changes it.
- **Own order of one-time tasks**: on the One-time page, a drag handle moves an open task among those with the same due date, or among those without one. Due dates still come first, so an overdue task can't get buried. A touch on the handle, or a long press anywhere on the row, picks the task up: it tilts by 2°, shrinks a little and gets a shadow, and tasks it can't trade places with fade. When let go, it glides into its place. New tasks, and tasks whose date changes, go last in their group. Today doesn't use this order.
- **X times a week** (`TimesPerWeek`): done on X different days, at most once a day. A week runs from Sunday to Saturday and has one entry, due from its first day. The task is on Today every day until the target is reached, and in "Done today" on a day it was done. More days than needed can be added from search or the calendar. The row says "This week: 1 of 3".
  - A first week that starts late asks for no more days than it has left. A week that ends short scores as a fraction and ends the streak, which counts weeks. A week with nothing done is missed.
  - Its days are marked done or not due, never missed. Reminders come daily until the target is reached.
  - Changing a task to or from it keeps all finished entries. A week that is cut short this way counts as what was done.
- **X times a month** (`TimesPerMonth`): works like X times a week, over a calendar month. The two share their code (`TimesPerSpan`, `Span`). The row says "This month: 1 of 3", and streaks count months.
  - A month with fewer days than the target asks for all of them.
  - Changing between a week and a month ends the current entry, which counts as what was done. The new one starts from today, or tomorrow if today is done.
  - A week or month that ended early because the rule was changed doesn't take later corrections.
- **Slide to "Won't do"** (`Skip`, `SlideToSkip`): on Today, sliding an open task to the right asks for how many days, today included, and takes it out of Today for them. The dialog says when it is back, and a snackbar can undo it.
  - A repeating task keeps its schedule: due dates in those days are skipped, and the next normal one applies. Skipped due dates are left out of the score, streaks, times missed and Today's progress, and are marked – in the day columns and calendar.
  - X times a week or month stays off Today and doesn't remind on those days, but its target stays the same. A week or month that is skipped as a whole doesn't count.
  - A one-time task is due when the days are over. Its due date is changed, so nothing else is stored.
  - "Bring back today" on the info screen ends it early. So does changing how the task repeats.
  - Only Today has the slide, and only to the right, because there that doesn't turn the page. A slide to the left still does. A screen reader has it as an action.
- **Lowering today's count** (X times a day): a long press on today's count opens the same counter as for past days. The info screen has − and + buttons. A long press on the rest of the row still adds one.
- **Progress history** (`ProgressHistory`): a tap on the progress above Today opens a month calendar with each day's percentage at the end of that day, and the averages of the last 7 and 30 days. The averages leave out today and days with nothing due. Nothing is stored: it is worked out from the tasks as they are now, so correcting a past day changes it and deleted tasks don't count.
- **Manual backup** (`Backups`): the ⋮ menu in the title bar has "Back up now" and "Restore backup". Android doesn't let an app start its own Google backup, so this saves a file where the user picks, through the system file picker. No permission is needed.
  - The file is a Room database with the app's schema, so the usual migrations open backups of older versions. A file from a newer version, a damaged one or any other file is refused.
  - Restoring asks first, then replaces all tasks and history in one transaction and brings them up to date. If it fails, the current tasks stay.
- **App lock** (`AppLock`, `AppLockGate`, `PhoneLock`): off by default, in the ⋮ menu. The app then asks for the phone's own lock when it is opened, and after 5 minutes away. Turning it on or off asks too.
  - It uses Android's own prompts, so there is no new dependency: `BiometricPrompt` from Android 10, and the phone's PIN, pattern or password screen on Android 8 and 9.
  - If the phone's lock was removed, the app opens, turns the app lock off and says so.
  - While it is on, reminders have a version without the task's name for the phone's lock screen. Android only uses it if the phone is set to hide sensitive notifications there, and an app can't force that.
  - The picture in the list of recent apps is hidden. Before Android 13 that also blocks screenshots.
  - It only guards the screen: the database and backup files aren't encrypted. The setting isn't part of a backup file.
- **Checklist in a task** (`Step`, `Round`, `Checklist`): any task can have steps, added in the editor. The lists show only a count, "2 of 4 steps". They are ticked on the info screen, so a tap on a one-time task with steps opens one too, instead of the editor.
  - Ticking the last step marks the task done, and unticking one then takes that back. A task can also be marked done with steps left. Steps don't count in the progress or score.
  - A tick is stored with what it was for (`Round`): the due date, the day for X times a week or month, and also the count for X times a day. So a repeating task's ticks clear by themselves, an overdue task keeps them, and taking back a completion brings them back.
  - Steps can't be ticked before the task is due.
- **Section headings** are shaded bands, which separate the sections of a list.
- **Progress on Today** stays visible above the list while scrolling.
- **Sparkles** play once when marking a task done brings Today to 100%, on whichever page that happens. Not when the app is opened at 100%, not for single tasks, and not if animations are turned off on the phone.
- **Sections** collapse with a tap on their title, which then shows how many items are hidden. All start open except "Done today" on Today and "Completed" on One-time. The state lasts until the app is closed.
- **Good to Do sections**: "Not completed" and "Completed". A completed item stays there until it is due again. An item that isn't due yet and wasn't done last time is listed last under "Not completed", with its next due date.
- **Marking done**: long-press a repeating task (again to undo); a tap opens its info screen. One-time tasks keep a checkbox, with the due date on the right.
- **Today layout**: a one-time tasks section on top (overdue first, then by due date), then routines sorted by score. Completed items move to a "Done today" group until midnight.
- **Raise minSdk to 26** so we can use `java.time` without desugaring.
- **Every X days, never completed**: if the entry is still open X days after its due date, mark it missed and open a new entry due that day.
- **Reminders** come once per due date, for Good to Do items too, and not again while a task is overdue. AlarmManager, exact when the user allows it, otherwise a ~10-minute window. One reminder time per task, including X-times-a-day routines.
- **Editing a rule** keeps the history. The open entry is replaced by the next due date under the new rule, counting from today.
- **No routines screen**: a routine not due today is reachable only through search. New routines are created from the Today screen's add button.

## Assumptions (call out if wrong)
- A day starts at local midnight. Dates are stored as local `LocalDate` epoch days, so DST does not matter.
- **On time** = completed on or before the due date. **Late** = completed after it. A daily routine therefore can't be late: it becomes missed the next day.
- A routine entry can be completed only once its due date has arrived (no early completion).
- Anchors: "every week" uses the weekdays you pick, if any. "Monthly" / "every X months" use a day of the month, with the 31st clamped to the month's last day. "Yearly" uses a month and day, with Feb 29 becoming Feb 28 in non-leap years. Clamping is always done from the original anchor, so dates don't drift (31 → 30 → 30).
- "X times a day" is always daily.
- Undo of a routine reverts only its most recent completion. For X times a day, undo takes one off today's count. Delete is a hard delete with an "Undo" snackbar that re-inserts the row.
- Dependency injection is a manual `AppContainer` in an `Application` subclass. No Hilt.

## Dependencies to approve (CLAUDE.md: ask first)
- `androidx.room` runtime + ktx + compiler, and the **KSP** Gradle plugin
- `androidx.room:room-testing` (test), for migration tests
- **Robolectric** (test only), so the DAO and migration tests run in `testDebugUnitTest`

Not added: WorkManager, Hilt, desugaring, any networking. The pager (`HorizontalPager`) is already part of Compose foundation.

## Data model (Room, schema v8, `exportSchema = true` → `app/schemas/`)

### `tasks`
| column | type | notes |
|---|---|---|
| id | Long PK autoinc | |
| kind | TEXT enum | `ROUTINE`, `ONE_TIME`, `GOOD_TO_DO` |
| title, notes | TEXT | `notes` nullable |
| createdAt | Long (epoch ms) | |
| dueDate | Long? (epochDay) | ONE_TIME only |
| completedAt / completedOn | Long? ms / Long? epochDay | ONE_TIME only |
| reminderMinute | Int? | minute of the day, 0–1439 |
| position | Int? | ONE_TIME only: the user's order within a due date; null = not moved |
| **rule_type** | TEXT? enum | `DAILY`, `TIMES_PER_DAY`, `WEEKDAYS`, `EVERY_N_DAYS`, `MONTHLY`, `EVERY_N_MONTHS`, `YEARLY`, `TIMES_PER_WEEK`, `TIMES_PER_MONTH`; null = no repeat (ONE_TIME only) |
| rule_interval | Int | the "X" for times per day, times per week, times per month, every X days and every X months; otherwise 1 |
| rule_weekdays | Int | bitmask, Mon = bit 0 … Sun = bit 6 (WEEKDAYS; a once-a-week rule has one bit) |
| rule_dayOfMonth | Int? | 1–31 (MONTHLY, EVERY_N_MONTHS, YEARLY) |
| rule_month | Int? | 1–12 (YEARLY) |
| rule_anchorDate | Long (epochDay) | start date, reset to today when the rule is edited; the month count for EVERY_N_MONTHS runs from here |

The rule columns are stored through `@Embedded(prefix = "rule_") RepeatRuleEntity` and map to a sealed `RepeatRule` domain type. Validation happens in the domain layer: every rule type requires its own fields.

### `occurrences`: completion history and the open entry
| column | type | notes |
|---|---|---|
| id | Long PK | |
| taskId | Long FK → tasks, CASCADE | indexed |
| dueDate | Long (epochDay) | unique (taskId, dueDate) |
| status | TEXT enum | `OPEN`, `ON_TIME`, `LATE`, `MISSED`, `CLOSED`, `SKIPPED` (CLOSED is for an ended X-times-a-day day, SKIPPED for "Won't do") |
| doneCount | Int | 0/1, or the count for X times a day |
| requiredCount | Int | 1, or a copy of X at creation (so editing X doesn't rewrite history) |
| completedAt / completedOn | Long? | when the entry was completed |
| doneWeekdays | Int? | X times a week only: the days done, as a bitmask like `rule_weekdays`; null for every other entry |
| doneMonthDays | Int? | X times a month only: the days done, as a bitmask with the 1st as bit 0; null for every other entry |

### `skips`: the days of "Won't do", for repeating tasks
| column | type | notes |
|---|---|---|
| id | Long PK | |
| taskId | Long FK → tasks, CASCADE | indexed |
| firstDay, lastDay | Long (epochDay) | both included |

### `steps`: the checklists
| column | type | notes |
|---|---|---|
| id | Long PK autoinc | |
| taskId | Long FK → tasks, cascade | indexed |
| position | Int | |
| text | TEXT | |
| tickedDay / tickedCount | Long? epochDay / Int? | the round it was last ticked for; both null = never |

### `settings`: one row, or none while everything has its default
| column | type | notes |
|---|---|---|
| id | Int PK | always 1 |
| appLock | Boolean | |

**Invariant:** at most one `OPEN` row per task. The repository checks it, and the tests assert it.
History, the score and the 7-day strip are all derived from `occurrences` and `skips`. Nothing derived is stored.

### Pure domain (no Android), `domain/`
- `RepeatRule.nextDueAfter(date)` / `firstDueOnOrAfter(date)`: the fixed-calendar math with clamping.
- `Reconciler.reconcile(task, occurrences, today): List<Change>`: a pure function. It closes past entries (MISSED / CLOSED), backfills a MISSED row for every due date skipped while the app was closed (capped at 366), and makes sure the correct OPEN entry exists. EVERY_N_DAYS follows its own rule: next due = completion date + X, and an entry still open at due + X becomes missed with a new entry due that day.
- `ScoreCalculator.score(occurrences, today): Double?`: null means "New".
- `RecentDays.cells(occurrences, today)`: 4 cells (3 days and today), each `NotDue`, `Done`, `Missed`, `Partial(x/n)` or `Pending`.
- `TodayProgress` = Σ (done fraction) / (number of items due today).
- `Clock` is injected everywhere, so tests can fix today's date.

`Reconciler` runs on app start, on the lifecycle `ON_START` event, on a midnight tick while the app is open, after any edit, and in the reminder receiver. Its output is deterministic from the dates, so no background job is needed.

## Milestones (each one: `./gradlew assembleDebug testDebugUnitTest lintDebug` passes; UI ones also get an emulator screenshot)

**M0 Scaffold.** Set minSdk to 26, lock portrait, and add the approved dependencies. Add `HormesApp` + `AppContainer`, replace the sample `MainScreen` / `DataRepository` with a 3-page `HorizontalPager` (Today / One-time / Good to Do, with a tab row), and update or remove the template tests.
*Accept:* the app launches and you can swipe between 3 empty pages. The manifest has no INTERNET permission.

**M1 Repeat rules (pure).** Add `RepeatRule` + the due-date math.
*Tests:* daily; Mon/Wed/Fri from Sat → Mon; weekly anchor; monthly on the 31st → Jan 31, Feb 28, Feb 29 (2028), Mar 31, Apr 30 with no drift; every 2 months from Dec 31 → Feb 28/29; yearly Feb 29 → Feb 28 in 2027 and Feb 29 in 2028; every-X validation (X ≥ 1).

**M2 Reconciler + score + strip (pure).**
*Reconciler tests:* daily routine left undone → missed the next day and a new open entry; app closed 10 days → 9 MISSED + 1 OPEN; weekly due Mon, done Wed → LATE, next due the following Mon (not Wed + 7); every 3 days done on time on day 0 → due day 3; done late on day 5 → due day 8; never done → missed on day 6 and a new entry due day 6; 3 times a day with 2/3 yesterday → CLOSED 2/3, today 0/3; editing a rule replaces the open entry and keeps history; a one-OPEN-per-task property test over random rules and dates.
*Score tests:* no history → null ("New"); [1, 1, 1] → 1.0; on time, late, missed → 0.5; only the last 7 count; today's open entry is excluded, today's completed entry is included; an overdue open entry counts 0; X/day 2/3 → 0.667 and 4/3 capped at 1; today's partial X/day excluded until the count reaches X or the day ends. Sorting: New first, then score ascending, then title.
*Strip / progress tests:* a weekly routine shows 6 NotDue + 1 cell; progress counts X/day partials.

**M3 Persistence.** Add entities, DAOs (Flow queries), `HormesDatabase` v1 with an exported schema, and `TaskRepository` (create, update, delete, complete, undo; applies Reconciler changes in one transaction).
*Tests (Robolectric, in-memory):* CRUD; the cascade delete; the OPEN invariant; complete then undo round-trips; the open-schema test with `MigrationTestHelper` (sets up the harness for future migrations).

**M4 One-time tasks screen.** List (open first, sorted by due date; completed ones collapsed), editor sheet (title, notes, optional due date, optional reminder time), complete/undo checkbox, swipe or menu delete with an undo snackbar.
*Accept:* a task due today or overdue also appears in Today's top section. Screenshot.

**M5 Routines in Today.** Routine editor with a repeat-rule picker for all 7 types. Today screen: progress header, one-time section, routines sorted by score (the "New" badge and 7-day strip were later replaced by day columns), X/day counter, overdue label, "Done today" group, add button (routine or one-time).
*Accept:* screenshot with mixed states. Changing the device date (or using a debug clock override) rolls the entries over correctly.

**M6 Good to Do screen.** Items repeat like routines, show the day columns and the next due date, and are confirmed to never show in Today.

**M7 Search.** A search bar on the pager's top bar that queries the titles and notes of all task kinds (`LIKE` over Room, Flow), groups results by list, and opens the editor on tap. This is the only way to reach routines not due today.

**M8 Reminders (AlarmManager).** *Why AlarmManager:* reminders must fire at a specific minute, and WorkManager is built for deferrable work that may run 15+ minutes late. AlarmManager is also part of the framework, so no new dependency.
One alarm per task, set for the next time it is due and still undone. Use `setExactAndAllowWhileIdle` when `canScheduleExactAlarms()`, otherwise `setWindow` with a 10-minute window. Permissions: `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`. The receiver reconciles first, skips the notification if the task is done, posts it, then schedules the next one. Everything is rescheduled on boot, on time or time-zone change, and on app start (Auto Backup restores don't carry alarms).
*Tests:* a pure `nextReminderAt(task, open, now)` (one-time without a due date → null; routine done today → next due date; X/day done < X → today). Manual check: post a notification on the emulator.
*In the editor:* the app asks to show notifications when the first reminder time is picked. A hint under the reminder says if notifications are off or exact alarms aren't allowed (the default since Android 14), and opens the setting.

**M9 Backup + hardening.** Configure `backup_rules.xml` / `data_extraction_rules.xml` to include the Room database and nothing else. They include the whole database folder, because recent changes can be in the `-wal` file. Midnight tick while the app is open (`eachDay`, which also notices a changed date or time zone within a minute). Empty states. Final lint pass.
*Accept:* `adb shell bmgr backupnow` then restore brings tasks back (manual).

## Backlog (not scheduled)
- **Today widget.** A home screen widget that shows what is on Today. It has to update when a task changes, at midnight and after a restart, also while the app is closed.
  *To decide:* whether tasks can be marked done from the widget or a tap only opens the app (widgets have no long press of their own); what it shows (suggested: the open tasks and the progress, without the day columns); which sizes; and whether to add the Jetpack Glance library, which needs approval, or use Android's built-in RemoteViews.
- **Weekly auto-backup.** Save a backup file every week without being asked, in the same format as "Back up now".
  *To decide:* where the files go (suggested: a folder the user picks once), how many old ones to keep, and how a failed backup is shown. The exact time doesn't matter, so WorkManager suits this better than AlarmManager, but it is a new dependency and needs approval.
- **Smaller, faster release.** Turn on R8 code and resource shrinking for the release build, where `isMinifyEnabled` is `false` today. Compare the APK size and start time before and after, and test the release build itself, including reminders, backup and restore.
- **Automated checks on each push.** A GitHub Actions workflow that runs `./gradlew assembleDebug testDebugUnitTest lintDebug`. The repo has no workflows yet. It doesn't need the release key.

## Critical files
- `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/{backup_rules,data_extraction_rules}.xml`
- Replace: `data/DataRepository.kt`, `ui/main/MainScreen*.kt`, `Navigation.kt` (keep Navigation3 for editor/search destinations)
- New: `domain/` (RepeatRule, Reconciler, ScoreCalculator, WeekStrip), `data/db/` (entities, DAOs, HormesDatabase), `data/TaskRepository.kt`, `reminders/`, `ui/{today,onetime,goodtodo,search,editor}/`

## Verification
- Each milestone: `./gradlew assembleDebug testDebugUnitTest lintDebug`.
- UI milestones: install on the emulator and check a screenshot (android CLI skill).
- Date-dependent behaviour: covered by pure tests with a fixed `Clock`; on the emulator, change the time zone to move to another day.
