package com.example.hormestaskmanager

import java.time.Clock

/**
 * Manual dependency container, created once in [HormesApp]. The database and repository are added
 * in M3. The [clock] is injected everywhere so tests can fix today's date.
 */
class AppContainer(val clock: Clock = Clock.systemDefaultZone())
