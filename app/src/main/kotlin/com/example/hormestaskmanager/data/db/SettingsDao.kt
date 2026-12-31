package com.example.hormestaskmanager.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {

  /** Null if nothing was changed yet. */
  @Query("SELECT * FROM settings WHERE id = 1") fun observe(): Flow<SettingsEntity?>

  @Upsert suspend fun save(settings: SettingsEntity)
}
