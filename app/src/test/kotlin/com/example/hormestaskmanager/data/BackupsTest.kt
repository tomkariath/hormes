package com.example.hormestaskmanager.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.StepDraft
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupsTest {

  @get:Rule
  val helper =
    MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), HormesDatabase::class.java)

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val day0 = LocalDate.parse("2027-01-04")
  private val databases = mutableListOf<HormesDatabase>()
  private lateinit var repository: TaskRepository
  private lateinit var backups: Backups

  @Before
  fun setUp() {
    repository = repository(day0)
    backups = Backups(context, repository)
  }

  @After
  fun tearDown() {
    databases.forEach { it.close() }
    assertEquals(emptyList<String>(), context.cacheDir.list()!!.filter { it.startsWith("backup") })
  }

  /** A new, empty app on the given day. */
  private fun repository(today: LocalDate): TaskRepository {
    val database = Room.inMemoryDatabaseBuilder(context, HormesDatabase::class.java).build()
    databases += database
    return TaskRepository(
      database,
      Clock.fixed(today.atTime(9, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC),
    )
  }

  private suspend fun save(): ByteArray =
    ByteArrayOutputStream().also { output -> backups.write { output } }.toByteArray()

  private suspend fun addTasks() {
    val water = repository.create(TaskDraft(TaskKind.ROUTINE, "Water", rule = RepeatRule.TimesPerDay(3)))
    repository.complete(water)
    val gym = repository.create(TaskDraft(TaskKind.ROUTINE, "Gym", rule = RepeatRule.TimesPerWeek(2)))
    repository.complete(gym)
    val hike = repository.create(TaskDraft(TaskKind.ROUTINE, "Hike", rule = RepeatRule.TimesPerMonth(3)))
    repository.complete(hike)
    val run = repository.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily))
    repository.skip(run, 3)
    repository.create(TaskDraft(TaskKind.GOOD_TO_DO, "Read", "Any book", rule = RepeatRule.Daily, steps = STEPS))
      .let { id -> repository.setStepDone(id, repository.getTask(id)!!.task.steps.first().id, true) }
    val post = repository.create(TaskDraft(TaskKind.ONE_TIME, "Post", null, day0, reminderMinute = 540))
    repository.reorder(listOf(post))
    repository.complete(post)
  }

  @Test
  fun restore_bringsBackEverything_andRemovesTheRest() = runBlocking {
    addTasks()
    val before = repository.getAll()
    val file = save()

    repository.delete(before.first().task.id)
    repository.create(TaskDraft(TaskKind.ONE_TIME, "Added later"))
    val backup = backups.read(file.inputStream())
    assertEquals(6, backup.taskCount)
    assertEquals(1, before.sumOf { it.skips.size })
    assertEquals(2, before.sumOf { it.steps.size })
    assertEquals(1, before.sumOf { row -> row.steps.count { it.tickedDay != null } })
    repository.restore(backup)

    assertEquals(before, repository.getAll())
  }

  @Test
  fun restore_keepsTheAppLockSetting() = runBlocking {
    addTasks()
    val backup = backups.read(save().inputStream())
    val settings = SettingsRepository(databases.first())
    settings.setAppLock(true)
    repository.restore(backup)
    assertTrue(settings.appLock.first())
  }

  @Test
  fun restore_onAnotherPhone_daysLater_catchesUp() = runBlocking {
    repository.create(TaskDraft(TaskKind.ROUTINE, "Run", rule = RepeatRule.Daily))
    val backup = backups.read(save().inputStream())

    val other = repository(day0.plusDays(2))
    other.restore(backup)

    assertEquals(
      listOf(OccurrenceStatus.MISSED, OccurrenceStatus.MISSED, OccurrenceStatus.OPEN),
      other.getAll().single().occurrences.sortedBy { it.dueDate }.map { it.status },
    )
  }

  @Test
  fun backupOfVersion1_canBeRead() = runBlocking {
    helper.createDatabase(OLD, 1).use {
      it.execSQL("INSERT INTO tasks (id, kind, title, createdAt) VALUES (2, 'ONE_TIME', 'Post', 1000)")
    }
    // Closed in the default journal mode, everything is in the main file.
    val backup = context.getDatabasePath(OLD).inputStream().use { backups.read(it) }
    repository.restore(backup)
    assertEquals("Post", repository.getAll().single().task.title)
  }

  @Test
  fun otherFiles_areRefused() = runBlocking {
    addTasks()
    val good = save()
    val newer = editVersion(good, HormesDatabase.VERSION + 1)
    val unversioned = editVersion(good, 0)
    val damaged = good.copyOf().also { it.fill(0x55, 100, it.size) }
    val otherApp = otherDatabase()

    val files =
      mapOf(
        "empty" to ByteArray(0),
        "text" to "Not a database, but longer than its header".toByteArray(),
        "header only" to good.copyOf(16),
        "cut short" to good.copyOf(good.size / 2),
        "damaged" to damaged,
        "newer" to newer,
        "unversioned" to unversioned,
        "other app" to otherApp,
      )
    for ((name, bytes) in files) {
      val result = runCatching { backups.read(bytes.inputStream()) }
      assertTrue("$name must be refused", result.isFailure)
    }
  }

  @Test
  fun failedRestore_keepsTheCurrentTasks() = runBlocking {
    addTasks()
    val before = repository.getAll()
    val backup = backups.read(save().inputStream())
    // Two tasks with one id can't be stored.
    val broken = Backup(backup.rows + backup.rows.first())

    assertThrows(Exception::class.java) { runBlocking { repository.restore(broken) } }
    assertEquals(before, repository.getAll())
  }

  @Test
  fun failedSave_isReported() {
    assertThrows(IOException::class.java) {
      runBlocking { backups.write { throw IOException("full") } }
    }
  }

  private fun editVersion(bytes: ByteArray, version: Int): ByteArray =
    editDatabase(bytes) { it.version = version }

  private fun otherDatabase(): ByteArray =
    editDatabase(ByteArray(0)) {
      it.execSQL("CREATE TABLE songs (id INTEGER)")
      it.version = HormesDatabase.VERSION
    }

  private fun editDatabase(bytes: ByteArray, change: (SQLiteDatabase) -> Unit): ByteArray {
    val file = File.createTempFile("test", ".db", context.cacheDir)
    file.writeBytes(bytes)
    SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use(change)
    return file.readBytes().also { SQLiteDatabase.deleteDatabase(file) }
  }

  private companion object {
    const val OLD = "old-backup.db"
    val STEPS = listOf(StepDraft("Pick one"), StepDraft("Read a page"))
  }
}
