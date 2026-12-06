package cn.lifeos.app

/** A process-local presentation token; background services do not consume it. */
class StartupGate {
    private var claimed = false
    @Synchronized fun claim(restoredActivity: Boolean, directNavigation: Boolean): Boolean {
        if (claimed) return false
        claimed = true
        return !restoredActivity && !directNavigation
    }
}

const val STARTUP_HOLD_MILLIS = 650L
