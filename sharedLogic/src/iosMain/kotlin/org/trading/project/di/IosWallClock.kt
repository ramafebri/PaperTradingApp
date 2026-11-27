package org.trading.project.di

import kotlin.time.Clock
import org.trading.project.domain.port.WallClock

object IosWallClock : WallClock {
    override fun now() = Clock.System.now()
}
