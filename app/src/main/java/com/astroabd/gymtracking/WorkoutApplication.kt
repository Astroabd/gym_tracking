package com.astroabd.gymtracking

import android.app.Application
import java.time.Clock

open class WorkoutApplication : Application() {
    open val clock: Clock get() = Clock.systemDefaultZone()
}
