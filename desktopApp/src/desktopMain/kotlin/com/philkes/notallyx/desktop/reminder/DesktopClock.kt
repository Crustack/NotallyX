package com.philkes.notallyx.desktop.reminder

/** Injectable wall-clock time source for deterministic reminder scheduling and tests. */
fun interface DesktopClock {
    fun nowMillis(): Long
}
