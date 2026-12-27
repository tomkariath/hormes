package com.example.hormestaskmanager.ui.main

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EachDayTest {

  /** Moves with the test's virtual time. */
  private class VirtualClock(
    private val scope: TestScope,
    private val start: Instant,
    var currentZone: ZoneId = ZoneOffset.UTC,
  ) : Clock() {
    override fun getZone(): ZoneId = currentZone

    override fun withZone(zone: ZoneId): Clock = VirtualClock(scope, start, zone)

    override fun instant(): Instant = start.plusMillis(scope.testScheduler.currentTime)
  }

  private val monday = LocalDate.parse("2027-01-04")

  @Test
  fun reportsToday_thenEachNewDayAtMidnight() = runTest {
    val clock = VirtualClock(this, Instant.parse("2027-01-04T23:58:30Z"))
    val days = mutableListOf<LocalDate>()
    backgroundScope.launch { eachDay(clock, days::add) }
    runCurrent()
    assertEquals(listOf(monday), days)

    advanceTimeBy(89_000)
    assertEquals(listOf(monday), days)

    advanceTimeBy(1_100)
    assertEquals(listOf(monday, monday.plusDays(1)), days)

    advanceTimeBy(24 * 60 * 60 * 1000L)
    assertEquals(List(3) { monday.plusDays(it.toLong()) }, days)
  }

  @Test
  fun timeZoneChange_isNoticedWithinAMinute() = runTest {
    val clock = VirtualClock(this, Instant.parse("2027-01-04T12:00:00Z"))
    val days = mutableListOf<LocalDate>()
    backgroundScope.launch { eachDay(clock, days::add) }
    runCurrent()

    clock.currentZone = ZoneOffset.ofHours(14)
    advanceTimeBy(61_000)
    assertEquals(listOf(monday, monday.plusDays(1)), days)
  }
}
