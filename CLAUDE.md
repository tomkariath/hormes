# Offline Task Manager (Android)
- Kotlin, Jetpack Compose, Material 3. Single activity, MVVM.
- Room is the only source of truth. Expose data as Flow.
- Fully offline: never add the INTERNET permission, analytics or a backend.
- WorkManager or AlarmManager for reminders; explain which and why.
- Keep one module. Ask before adding a dependency.
- Every Room schema change needs a migration and a test.

## Done means
1. `./gradlew assembleDebug testDebugUnitTest lintDebug` passes
2. For UI changes: run on the emulator and check a screenshot