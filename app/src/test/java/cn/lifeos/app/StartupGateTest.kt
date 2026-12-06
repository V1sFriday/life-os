package cn.lifeos.app

import org.junit.Assert.*
import org.junit.Test

class StartupGateTest {
    @Test fun coldEntryOnlyOncePerProcess() {
        val gate=StartupGate()
        assertTrue(gate.claim(false,false))
        assertFalse(gate.claim(false,false)) // Activity restarted in the same process.
        assertFalse(gate.claim(true,false)) // Configuration restoration.
    }
    @Test fun restoredTaskDoesNotReplayAfterProcessDeath() {
        val gate=StartupGate()
        assertFalse(gate.claim(true,false))
        assertFalse(gate.claim(false,false))
    }
    @Test fun notificationNavigationDoesNotDelayTheDestination() {
        val gate=StartupGate()
        assertFalse(gate.claim(false,true))
        assertFalse(gate.claim(false,false))
    }
    @Test fun newProcessGetsItsOwnColdEntry() {
        assertTrue(StartupGate().claim(false,false))
        assertTrue(StartupGate().claim(false,false))
    }
}
