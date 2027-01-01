package com.example.hormestaskmanager.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.data.db.TaskWithOccurrences
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every task with its history, as read from a backup file. */
class Backup internal constructor(internal val rows: List<TaskWithOccurrences>) {
  val taskCount: Int
    get() = rows.size
}

/**
 * Saves all tasks to a file that the user picks, and reads such a file. The file is a database of
 * its own with the app's schema, so the usual migrations also open backups of older versions.
 */
class Backups(private val context: Context, private val repository: TaskRepository) {

  /** Throws if the file can't be written. Returns the number of tasks in it. */
  suspend fun save(uri: Uri): Int =
    withContext(Dispatchers.IO) {
      // "wt" also shortens a longer file that is being replaced.
      write { context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("no stream") }
    }

  /** Throws if the file can't be read, isn't a backup, or comes from a newer version of the app. */
  suspend fun read(uri: Uri): Backup =
    withContext(Dispatchers.IO) {
      val input = context.contentResolver.openInputStream(uri) ?: throw IOException("no stream")
      input.use { read(it) }
    }

  /** Calls [open] only once the backup is complete, so an earlier failure leaves the file alone. */
  internal suspend fun write(open: () -> OutputStream): Int = withTempFile { file ->
    val rows = repository.getAll()
    useDatabase(file) { database ->
      database.withTransaction {
        database.taskDao().insertTasks(rows.map { it.task })
        database.taskDao().insert(rows.flatMap { it.occurrences })
        database.taskDao().insertSkips(rows.flatMap { it.skips })
        database.taskDao().insertSteps(rows.flatMap { it.steps })
      }
    }
    open().use { output -> file.inputStream().use { it.copyTo(output) } }
    rows.size
  }

  internal suspend fun read(input: InputStream): Backup = withTempFile { file ->
    file.outputStream().use { output ->
      // Checked first, so that a large file picked by mistake isn't copied.
      val header = ByteArray(SQLITE_HEADER.size)
      var length = 0
      while (length < header.size) {
        val count = input.read(header, length, header.size - length)
        if (count < 0) break
        length += count
      }
      if (!header.contentEquals(SQLITE_HEADER)) throw IOException("not a database")
      output.write(header)
      input.copyTo(output)
    }
    check(file)
    useDatabase(file) { Backup(it.taskDao().getAll()) }
  }

  /**
   * Room replaces a damaged or empty database with a new one, which would look like a backup
   * without tasks. So such a file has to be refused before Room opens it.
   */
  private fun check(file: File) {
    SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE) { /* Keep it. */ }
      .use { db ->
        if (db.version !in 1..HormesDatabase.VERSION) throw IOException("version ${db.version}")
        if (!db.isDatabaseIntegrityOk) throw IOException("damaged")
      }
  }

  private suspend fun <T> useDatabase(file: File, block: suspend (HormesDatabase) -> T): T {
    val database =
      Room.databaseBuilder(context, HormesDatabase::class.java, file.path)
        .addMigrations(*HormesDatabase.MIGRATIONS)
        // Keeps everything in the one file.
        .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
        .build()
    return try {
      block(database)
    } finally {
      database.close()
    }
  }

  private suspend fun <T> withTempFile(block: suspend (File) -> T): T {
    val file = File.createTempFile("backup", ".db", context.cacheDir)
    return try {
      block(file)
    } finally {
      SQLiteDatabase.deleteDatabase(file)
    }
  }

  private companion object {
    val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray()
  }
}
