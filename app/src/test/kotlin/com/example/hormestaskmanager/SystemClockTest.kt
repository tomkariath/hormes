package com.example.hormestaskmanager

import java.time.ZoneId
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemClockTest {

  private val original = TimeZone.getDefault()

  @After fun tearDown() = TimeZone.setDefault(original)

  @Test
  fun followsTheTimeZone_whenItChanges() {
    for (id in listOf("Asia/Kolkata", "America/New_York")) {
      TimeZone.setDefault(TimeZone.getTimeZone(id))
      assertEquals(ZoneId.of(id), SystemClock.zone)
    }
  }
}
