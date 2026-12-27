package com.example.hormestaskmanager

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * The phone's clock in its current time zone. [Clock.systemDefaultZone] keeps the zone it was
 * created with, so "today" would be wrong after travelling until the app restarts.
 */
object SystemClock : Clock() {
  override fun getZone(): ZoneId = ZoneId.systemDefault()

  override fun withZone(zone: ZoneId): Clock = system(zone)

  override fun instant(): Instant = Instant.now()
}
