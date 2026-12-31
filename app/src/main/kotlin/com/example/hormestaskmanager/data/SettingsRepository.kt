package com.example.hormestaskmanager.data

import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.data.db.SettingsEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The app's settings. They are not part of a backup file, so restoring one doesn't change them. */
class SettingsRepository(database: HormesDatabase) {

  private val dao = database.settingsDao()

  /** Whether the app asks for the phone's own lock. Off by default. */
  val appLock: Flow<Boolean> = dao.observe().map { it?.appLock ?: false }.distinctUntilChanged()

  suspend fun setAppLock(on: Boolean) = dao.save(SettingsEntity(appLock = on))
}
