package dev.aldoborrero.peke.services

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the app's pages are on screen, between the activity's `onStart` and `onStop`. While they are, the pages
 * decide who is current, and work in the background must not switch user under them.
 */
@Singleton
class AppVisibility
    @Inject
    constructor() {
        @Volatile
        var started: Boolean = false
            set(value) {
                if (value) hasStarted = true
                field = value
            }

        // A null current after the picker or logout is not a cold worker process.
        @Volatile
        var hasStarted: Boolean = false
            private set
    }
